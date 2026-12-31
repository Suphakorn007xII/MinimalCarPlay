package th.tq.car;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.location.Location;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.model.BitmapDescriptor;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

final class SpeedCameras {
    private final List<LatLng> sites=new ArrayList<>();
    private final List<Marker> markers=new ArrayList<>();

    void attach(HomeActivity a,GoogleMap map,boolean enabled) {
        clear();
        Bitmap image=Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(image);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xff152431);c.drawCircle(32,32,31,p);
        p.setColor(0xffffb634);c.drawCircle(32,32,28,p);
        p.setColor(0xff152431);c.drawRoundRect(12,21,52,46,5,5,p);
        c.drawRect(22,16,37,23,p);
        p.setColor(0xffffb634);c.drawCircle(32,33,9,p);
        p.setColor(0xff152431);c.drawCircle(32,33,5,p);
        int size=Math.max(24,a.p(38));
        BitmapDescriptor icon=BitmapDescriptorFactory.fromBitmap(Bitmap.createScaledBitmap(image,size,size,true));
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(
                a.getResources().openRawResource(R.raw.th_speed_cameras)))) {
            reader.readLine();
            for(String row;(row=reader.readLine())!=null;) {
                String[] fields=row.split(",",-1);
                LatLng site=new LatLng(Double.parseDouble(fields[1]),Double.parseDouble(fields[2]));
                sites.add(site);
                String limit=fields[3].isEmpty()?"ไม่ระบุความเร็ว":fields[3]+" กม./ชม.";
                markers.add(map.addMarker(new MarkerOptions().position(site).anchor(.5f,.5f).icon(icon)
                        .visible(enabled).title("กล้องจับความเร็ว • "+limit).snippet("© OpenStreetMap contributors • ยึดป้ายจริง")));
            }
        } catch(IOException error) { a.message("อ่านข้อมูลกล้องไม่ได้"); }
    }

    void show(boolean enabled) {
        for(Marker marker:markers) marker.setVisible(enabled);
    }

    void clear() { sites.clear();markers.clear(); }

    String nearby(Location fix) {
        if(fix==null || fix.getAccuracy()>100) return "";
        float nearest=Float.MAX_VALUE;
        float[] distance=new float[1];
        for(LatLng point:sites) {
            Location.distanceBetween(fix.getLatitude(),fix.getLongitude(),point.latitude,point.longitude,distance);
            nearest=Math.min(nearest,distance[0]);
        }
        return nearest<=1000?"กล้องใกล้เคียง ~"+Math.round(nearest)+" ม.":"";
    }
}
