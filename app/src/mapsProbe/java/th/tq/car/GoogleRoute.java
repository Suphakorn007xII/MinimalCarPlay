package th.tq.car;

import android.content.Context;
import android.content.pm.PackageManager;
import android.content.SharedPreferences;
import com.google.android.gms.maps.model.LatLng;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONArray;
import org.json.JSONObject;

final class GoogleRoute {
    static final class Problem extends IOException {
        Problem(String text) { super(text); }
    }

    final String destination;
    final String navigationTarget;
    final List<LatLng> points=new ArrayList<>();
    final String summary;

    private GoogleRoute(String destination,JSONObject route) throws Exception {
        this.destination=destination;
        JSONArray coords=route.getJSONObject("polyline").getJSONObject("geoJsonLinestring").getJSONArray("coordinates");
        for(int i=0;i<coords.length();i++) {
            JSONArray pair=coords.getJSONArray(i);
            points.add(new LatLng(pair.getDouble(1),pair.getDouble(0)));
        }
        if(points.size()<2) throw new Problem("ไม่พบเส้นทางขับรถ ลองเลือกจุดอื่น");
        // A pinned destination may differ from the final point snapped to a drivable road.
        TripTarget target=new TripTarget(destination);
        LatLng end=points.get(points.size()-1);
        navigationTarget=target.coordinates?target.label:String.format(Locale.US,"%.6f,%.6f",end.latitude,end.longitude);
        int meters=route.getInt("distanceMeters");
        long minutes=Math.max(1,Math.round(Double.parseDouble(route.getString("duration").replace("s",""))/60));
        summary=(meters<1000?meters+" ม.":String.format(Locale.US,"%.1f กม.",meters/1000.0))
                +" • "+(minutes>=60?minutes/60+" ชม. ":"")+minutes%60+" นาที";
    }

    private static JSONObject point(double lat,double lng) throws Exception {
        JSONObject coords=new JSONObject().put("latitude",lat).put("longitude",lng);
        return new JSONObject().put("location",new JSONObject().put("latLng",coords));
    }

    private static JSONObject target(String input) throws Exception {
        TripTarget target=new TripTarget(input);
        if(!target.coordinates) return new JSONObject().put("address",target.label);
        String[] pair=target.label.split(",");
        return point(Double.parseDouble(pair[0]),Double.parseDouble(pair[1]));
    }

    private static int period() {
        YearMonth now=YearMonth.now(ZoneId.of("America/Los_Angeles"));
        return now.getYear()*100+now.getMonthValue();
    }

    static int used(SharedPreferences prefs) {
        return period()>prefs.getInt("routes.month",0)?0:prefs.getInt("routes.count",0);
    }

    // Count attempts before sending. This device cannot see other billing-account traffic.
    private static synchronized void reserve(SharedPreferences prefs) throws Problem {
        int month=period();
        int n=month>prefs.getInt("routes.month",0)?0:prefs.getInt("routes.count",0);
        if(n>=NavigationQuota.STOP) throw new Problem("ถึงขีดจำกัด 950 คำขอเดือนนี้บนเครื่องแล้ว");
        if(!prefs.edit().putInt("routes.month",Math.max(month,prefs.getInt("routes.month",0)))
                .putInt("routes.count",n+1).commit()) throw new Problem("บันทึกจำนวนคำขอไม่ได้");
    }

    static GoogleRoute fetch(Context context,SharedPreferences prefs,LatLng from,String destination) throws Exception {
        String pkg=context.getPackageName();
        PackageManager pm=context.getPackageManager();
        String key=pm.getApplicationInfo(pkg,PackageManager.GET_META_DATA).metaData.getString("com.google.android.geo.API_KEY");
        byte[] signature=pm.getPackageInfo(pkg,PackageManager.GET_SIGNATURES).signatures[0].toByteArray();
        StringBuilder fingerprint=new StringBuilder();
        for(byte b:MessageDigest.getInstance("SHA-1").digest(signature))
            fingerprint.append(String.format(Locale.US,"%02X",b&255));
        JSONObject body=new JSONObject().put("origin",point(from.latitude,from.longitude))
                .put("destination",target(destination)).put("regionCode","TH").put("languageCode","th")
                .put("travelMode","DRIVE").put("routingPreference","TRAFFIC_UNAWARE")
                .put("polylineEncoding","GEO_JSON_LINESTRING").put("polylineQuality","HIGH_QUALITY");
        byte[] request=body.toString().getBytes(StandardCharsets.UTF_8);
        HttpsURLConnection http=(HttpsURLConnection)new URL("https://routes.googleapis.com/directions/v2:computeRoutes").openConnection();
        try {
            http.setInstanceFollowRedirects(false);
            http.setConnectTimeout(10000);
            http.setReadTimeout(18000);
            http.setRequestMethod("POST");
            http.setDoOutput(true);
            http.setFixedLengthStreamingMode(request.length);
            http.setRequestProperty("Content-Type","application/json; charset=UTF-8");
            http.setRequestProperty("X-Goog-Api-Key",key);
            http.setRequestProperty("X-Android-Package",pkg);
            http.setRequestProperty("X-Android-Cert",fingerprint.toString());
            http.setRequestProperty("X-Goog-FieldMask","routes.distanceMeters,routes.duration,routes.polyline.geoJsonLinestring");
            reserve(prefs);
            try(OutputStream out=http.getOutputStream()) { out.write(request); }
            int code=http.getResponseCode();
            if(code==403) throw new Problem("403 • ตรวจว่าเปิด Routes API และอนุญาตคีย์ Android ในโปรเจกต์เดียวกับแผนที่ รวมทั้ง Billing");
            if(code==429) throw new Problem("429 • ถึงขีดจำกัดคำขอของ Google แล้ว");
            if(code==400 || code==404) throw new Problem(code+" • ตรวจจุดหมายหรือลองกดค้างบนถนนเพื่อเลือกพิกัด");
            if(code!=200) throw new Problem("Google Routes ตอบกลับ "+code);
            ByteArrayOutputStream data=new ByteArrayOutputStream();
            try(InputStream in=http.getInputStream()) {
                byte[] buf=new byte[8192];
                for(int n;(n=in.read(buf))!=-1;) {
                    if(data.size()+n>4*1024*1024) throw new Problem("เส้นทางยาวเกินไป ลองแบ่งจุดหมาย");
                    data.write(buf,0,n);
                }
            }
            JSONArray routes=new JSONObject(data.toString("UTF-8")).optJSONArray("routes");
            if(routes==null || routes.length()==0) throw new Problem("ไม่พบเส้นทางรถยนต์ไปยังจุดหมายนี้");
            return new GoogleRoute(destination,routes.getJSONObject(0));
        } finally { http.disconnect(); }
    }
}
