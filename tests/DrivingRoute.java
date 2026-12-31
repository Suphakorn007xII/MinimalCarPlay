package th.tq.car;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Per-step OSRM geometry lets the display and the instructions use the same distances. */
final class DrivingRoute {
    static final class Point {
        final double lat,lon,at;
        Point(double lat,double lon,Point last) {
            this.lat=lat;this.lon=lon;
            at=last==null?0:last.at+Math.hypot((lat-last.lat)*111195,
                    (lon-last.lon)*111195*Math.cos(Math.toRadians(lat)));
        }
    }
    static final class Turn {
        final double at;
        final String action,road;
        Turn(double at,JSONObject step) throws JSONException {
            this.at=at;
            JSONObject m=step.getJSONObject("maneuver");
            String type=m.optString("type"),direction=m.optString("modifier");
            String name=step.optString("name");
            road=name.isEmpty()?step.optString("ref"):name;
            if(type.equals("arrive")) action="ถึงจุดหมาย";
            else if(type.equals("roundabout")||type.equals("rotary"))
                action=m.has("exit")?"วงเวียน ทางออกที่ "+m.optInt("exit"):"เข้าวงเวียน";
            else if(type.startsWith("exit ")) action="ออกจากวงเวียน";
            else if(direction.equals("uturn")) action="กลับรถ";
            else if(direction.endsWith("left")) action=direction.startsWith("slight")?"ชิดซ้าย":"เลี้ยวซ้าย";
            else if(direction.endsWith("right")) action=direction.startsWith("slight")?"ชิดขวา":"เลี้ยวขวา";
            else action="ตรงไป";
        }
    }
    final List<Point> line=new ArrayList<>();
    final List<Turn> turns=new ArrayList<>();
    final double length,seconds;
    double progress;
    int next;
    private int segment;

    static DrivingRoute load(double lat,double lon,double destLat,double destLon) throws Exception {
        String path=String.format(Locale.US,"%.6f,%.6f;%.6f,%.6f",lon,lat,destLon,destLat);
        URL url=new URL("https://routing.openstreetmap.de/routed-car/route/v1/driving/"+path+
                "?steps=true&overview=false&geometries=geojson&alternatives=false&radiuses=100;500");
        HttpsURLConnection http=(HttpsURLConnection)url.openConnection();
        http.setRequestProperty("User-Agent","MinimalCarPlay/0.5 (https://github.com/Suphakorn007xII/MinimalCarPlay)");
        http.setConnectTimeout(8000);http.setReadTimeout(16000);
        http.setUseCaches(false);http.setInstanceFollowRedirects(false);
        try(InputStream in=http.getInputStream()) {
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            byte[] buffer=new byte[16384];
            int size;
            while((size=in.read(buffer))!=-1) {
                if(out.size()+size>4*1024*1024 || Thread.currentThread().isInterrupted()) throw new IOException();
                out.write(buffer,0,size);
            }
            return new DrivingRoute(new JSONObject(out.toString("UTF-8")));
        } finally { http.disconnect(); }
    }

    DrivingRoute(JSONObject data) throws JSONException {
        JSONObject route=data.getJSONArray("routes").getJSONObject(0);
        seconds=route.getDouble("duration");
        JSONArray steps=route.getJSONArray("legs").getJSONObject(0).getJSONArray("steps");
        Point last=null;
        for(int i=0;i<steps.length();i++) {
            JSONObject step=steps.getJSONObject(i);
            if(last!=null) turns.add(new Turn(last.at,step));
            JSONArray coords=step.getJSONObject("geometry").getJSONArray("coordinates");
            for(int j=0;j<coords.length();j++) {
                JSONArray pair=coords.getJSONArray(j);
                Point point=new Point(pair.getDouble(1),pair.getDouble(0),last);
                if(last==null || point.at-last.at>0.05) {
                    line.add(point);last=point;
                }
            }
        }
        if(line.size()<2 || turns.isEmpty()) throw new JSONException("No driving geometry");
        length=last.at;
    }

    // Prefer the nearby stretch on loops. A second pass allows resuming after GPS loss.
    boolean match(double lat,double lon) {
        double dx=111195*Math.cos(Math.toRadians(lat)),best=Double.MAX_VALUE,at=progress;
        int match=segment;
        for(int pass=0;pass<2 && best>55;pass++) {
            int start=pass==0?Math.max(0,segment-8):0;
            for(int i=start;i<line.size()-1;i++) {
                Point p=line.get(i),q=line.get(i+1);
                if(pass==0 && p.at>progress+350) break;
                if(q.at<progress-35) continue;
                double x=(p.lon-lon)*dx,y=(p.lat-lat)*111195;
                double u=(q.lon-p.lon)*dx,v=(q.lat-p.lat)*111195;
                double t=Math.min(1,Math.max(0,-(x*u+y*v)/(u*u+v*v)));
                double distance=Math.hypot(x+t*u,y+t*v);
                double candidate=p.at+t*(q.at-p.at);
                if(candidate>=progress-35 && distance<best) {
                    best=distance;at=candidate;match=i;
                }
            }
        }
        if(best>55) return false;
        progress=Math.max(progress,at);segment=match;
        while(next+1<turns.size() && turns.get(next).at+4<progress) next++;
        return true;
    }

    double remaining() { return length-progress; }
    double untilTurn() { return Math.max(0,turns.get(next).at-progress); }
    static String distance(double metres) {
        if(metres>=1000) return String.format(Locale.US,"%.1f กม.",metres/1000);
        return Math.round(metres/5)*5+" ม.";
    }
}
