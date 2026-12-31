package th.tq.car;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.GoogleApiAvailability;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.GoogleMapOptions;
import com.google.android.gms.maps.LocationSource;
import com.google.android.gms.maps.MapView;
import com.google.android.gms.maps.model.CameraPosition;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.LatLngBounds;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.gms.maps.model.Polyline;
import com.google.android.gms.maps.model.PolylineOptions;
import java.util.Locale;

final class MapPanel extends MapBase implements LocationListener {
    static final boolean LIVE=true;
    private final LocationManager locations;
    private final TextView status,follow,traffic,banner;
    private MapView surface;
    private GoogleMap map;
    private LocationSource.OnLocationChangedListener indicator;
    private Location fix;
    private boolean active,tracking,loaded,following=true,centered,asked;
    private long loadingSince;
    private String failure;
    private final TextView cameraButton,routeButton,summary,credit;
    private final LinearLayout preview;
    private final TextView begin;
    private final SpeedCameras cameras=new SpeedCameras();
    private GoogleRoute route;
    private Polyline line,outline;
    private Marker destination;
    private int generation;
    private boolean pending,redraw;
    private String routeError;

    MapPanel(HomeActivity host) {
        super(host);
        locations=a.getSystemService(LocationManager.class);
        view.setBackground(a.bg(0xff102434));
        view.setClipToOutline(true);
        LinearLayout bar=a.row();
        a.flex(bar,a.text("Google Maps  ▾",21,v->a.widgets.choose("Maps")),1);
        traffic=a.text("",18,v->{
            a.prefs.edit().putBoolean("liveTraffic",!trafficEnabled()).apply();
            updateTraffic();
        });
        a.add(bar,traffic,116,60);
        cameraButton=a.text("",18,v->cameraMenu());
        a.add(bar,cameraButton,88,54);
        routeButton=a.button("นำทาง",v->search());
        a.add(bar,routeButton,126,54);
        a.add(bar,a.image(R.drawable.expand,"ขยายแผนที่",v->a.expand("Maps")),64,60);
        a.add(view,bar,-1,64);
        banner=a.text("",22,v->resumeTrip());
        banner.setBackground(a.bg(0xff00634f));
        banner.setSingleLine(false);
        banner.setMaxLines(3);
        banner.setVisibility(android.view.View.GONE);
        a.add(view,banner,-1,94);
        preview=a.row();
        preview.setBackground(a.bg(0xff144c99));
        summary=a.text("",19,v->search());
        summary.setSingleLine(false);
        summary.setMaxLines(2);
        a.flex(preview,summary,1);
        begin=a.button("เริ่มขับ ↗",v->{
            if(route!=null && !pending) confirmTrip();
        });
        begin.setBackground(a.bg(0xff00634f));
        a.add(preview,begin,146,58);
        preview.setVisibility(View.GONE);
        a.add(view,preview,-1,68);
        LinearLayout bottom=a.row();
        status=a.text("",18,v->recenter());
        status.setSingleLine(false);
        status.setMaxLines(2);
        a.flex(bottom,status,1);
        follow=a.button("ตำแหน่งรถ",v->recenter());
        follow.setOnLongClickListener(v->{
            boolean rotate=!a.prefs.getBoolean("headingUp",false);
            a.prefs.edit().putBoolean("headingUp",rotate).apply();
            a.message(rotate?"หันตามรถเมื่อ GPS ระบุทิศทางได้":"ทิศเหนืออยู่ด้านบน");
            following=true;
            if(!rotate && map!=null) map.moveCamera(CameraUpdateFactory.newCameraPosition(
                    CameraPosition.builder(map.getCameraPosition()).bearing(0).build()));
            move();return true;
        });
        a.add(bottom,follow,158,56);
        a.add(view,bottom,-1,64);
        credit=a.text("© OpenStreetMap contributors • ตำแหน่งกล้อง (ODbL)",15,
                v->a.url("https://www.openstreetmap.org/copyright"));
        a.add(view,credit,-1,28);
        updateCameras();
        updateTraffic();
    }

    private boolean camerasOn() { return a.prefs.getBoolean("speedCameras",true); }

    private void updateCameras() {
        boolean on=camerasOn();
        cameras.show(on);
        cameraButton.setText(on?"กล้อง ●":"กล้อง");
        cameraButton.setTextColor(on?0xffffc254:0xffccdae5);
        credit.setVisibility(on?View.VISIBLE:View.GONE);
    }

    private void cameraMenu() {
        new AlertDialog.Builder(a).setTitle("กล้องจับความเร็วในไทย")
            .setMessage("ข้อมูลชุมชน OpenStreetMap 28 จุด ณ 31 ธ.ค. 2026 ไม่ครบทุกถนน ระยะใกล้เคียงเป็นเส้นตรง ไม่ระบุฝั่งหรือทิศทาง ให้ยึดป้ายจริงเสมอ")
            .setPositiveButton(camerasOn()?"ซ่อนกล้อง":"แสดงกล้อง",(d,i)->{
                a.prefs.edit().putBoolean("speedCameras",!camerasOn()).apply();
                updateCameras();tick();
            }).setNegativeButton("ปิด",null).show();
    }

    @Override void search() {
        if(pending) {
            new AlertDialog.Builder(a).setTitle("กำลังคำนวณเส้นทาง")
                .setMessage("ยกเลิกการแสดงผลได้ แต่คำขอที่ส่งแล้วอาจยังถูกนับ")
                .setPositiveButton("ยกเลิกคำขอ",(d,i)->{ generation++;pending=false;refreshRoute(); })
                .setNegativeButton("รอ",null).show();
        } else if(route==null && SessionAccess.navigating()) {
            a.choose("กำลังนำทางด้วย Google Maps",new String[]{"กลับไปดูเส้นทางสด ↗","เลือกจุดหมายใหม่"},i->{
                if(i==0) resumeTrip();else prompt("");
            });
        } else if(route==null) prompt("");
        else a.choose(route.destination+" • "+route.summary,
                new String[]{"ดูทั้งเส้นทาง","ติดตามรถ","คำนวณใหม่จากตำแหน่งรถ","เปลี่ยนจุดหมาย","นำทางด้วย Google Maps ↗","ล้างเส้นทาง"},i->{
            if(route==null) return;
            switch(i) {
                case 0: overview();break;
                case 1: recenter();break;
                case 2: prompt(endpoint());break;
                case 3: prompt("");break;
                case 4: confirmTrip();break;
                case 5: clearRoute();break;
            }
        });
    }

    private static String coordinates(LatLng point) {
        return String.format(Locale.US,"%.6f,%.6f",point.latitude,point.longitude);
    }

    private String endpoint() { return route.navigationTarget; }
    private void confirmTrip() {
        String point=endpoint();
        new AlertDialog.Builder(a).setTitle("เริ่มขับด้วย Google Maps")
            .setMessage(route.destination+"\n"+point+"\n\nตรวจหมุดปลายทางก่อนออกเดินทาง Google Maps จะคำนวณเส้นสดจากตำแหน่งปัจจุบัน บอกเลี้ยวและหาเส้นทางใหม่ เส้นตัวอย่างจะถูกล้าง")
            .setPositiveButton("เริ่มนำทาง ↗",(d,i)->navigate(point))
            .setNegativeButton("กลับไปดูหมุด",null).show();
    }

    @Override void start(String value) {
        if(view.getParent()==null) { super.start(value);return; }
        prompt(value);
    }

    private void prompt(String value) {
        if(pending) { a.message("กำลังคำนวณเส้นทาง");return; }
        EditText input=new EditText(a);
        input.setSingleLine();
        input.setHint("ชื่อสถานที่ ที่อยู่ หรือ ละติจูด,ลองจิจูด");
        input.setText(value);
        int used=GoogleRoute.used(a.prefs);
        String warning=used>=NavigationQuota.SECOND?"ใกล้หยุดรับคำขอ • ":used>=NavigationQuota.FIRST?"ใกล้ถึงขีดจำกัด • ":"";
        boolean live=SessionAccess.navigating();
        AlertDialog.Builder dialog=new AlertDialog.Builder(a).setTitle("ไปที่ไหน • ขับรถ")
            .setMessage("นำทาง ↗ ใช้ Google Maps บอกเลี้ยวและหาเส้นทางใหม่ ตรวจปลายทางแล้วกดเริ่มใน Maps\n"
                    +(live?"หยุดทริปเดิมก่อนดูเส้นตัวอย่าง": "ดูตัวอย่างส่งพิกัดและจุดหมายไป Routes API อาจมีค่าใช้จ่าย\n"
                    +warning+"เดือนนี้บนเครื่อง "+used+" / "+NavigationQuota.STOP+" คำขอ"))
            .setView(input).setPositiveButton("นำทาง ↗",(d,i)->navigate(input.getText().toString()))
            .setNegativeButton("ยกเลิก",null);
        if(!live) dialog.setNeutralButton("ดูตัวอย่าง",(d,i)->request(input.getText().toString().trim()));
        dialog.show();
    }

    private void request(String value) {
        if(pending) return;
        try { new TripTarget(value); }
        catch(IllegalArgumentException invalid) { a.message("ตรวจชื่อหรือพิกัดจุดหมาย");return; }
        if(!active || map==null || !allowed() || !fresh() || fix.getAccuracy()>50) {
            problem(value,"รอแผนที่และ GPS ที่แม่นยำภายใน 50 ม. หรือใช้ Google Maps โดยตรง");return;
        }
        LatLng from=new LatLng(fix.getLatitude(),fix.getLongitude());
        int id=++generation;
        pending=true;
        routeError=null;
        refreshRoute();
        new Thread(()->{
            try {
                GoogleRoute result=GoogleRoute.fetch(a.getApplicationContext(),a.prefs,from,value);
                a.runOnUiThread(()->{
                    if(id!=generation || a.isDestroyed()) return;
                    pending=false;
                    route=result;
                    refreshRoute();
                    if(active) { drawRoute();overview(); }
                    else redraw=true;
                });
            } catch(Exception ex) {
                String reason=ex instanceof GoogleRoute.Problem?ex.getMessage():
                        ex instanceof java.io.IOException?"เชื่อมต่อ Routes API ไม่ได้ ตรวจอินเทอร์เน็ต":"อ่านเส้นทางจาก Google ไม่ได้";
                a.runOnUiThread(()->{
                    if(id!=generation || a.isDestroyed()) return;
                    pending=false;
                    refreshRoute();
                    if(active) problem(value,reason);
                    else routeError=reason;
                });
            }
        },"google-route").start();
    }

    private void problem(String value,String reason) {
        new AlertDialog.Builder(a).setTitle("ยังไม่ได้เส้นทาง").setMessage(reason)
            .setPositiveButton("แก้จุดหมาย",(d,i)->prompt(value))
            .setNeutralButton("นำทาง ↗",(d,i)->navigate(value))
            .setNegativeButton("ปิด",null).show();
    }

    private void refreshRoute() {
        routeButton.setText(pending?"ยกเลิก":route==null?"นำทาง":"จัดการ");
        preview.setVisibility(pending || route!=null?View.VISIBLE:View.GONE);
        begin.setVisibility(pending?View.GONE:View.VISIBLE);
        summary.setText(pending?"กำลังคำนวณ…":route==null?"":"ตัวอย่าง • "+route.summary+"\n"+route.destination);
    }

    private void removeLine() {
        if(line!=null) line.remove();
        if(outline!=null) outline.remove();
        if(destination!=null) destination.remove();
        line=outline=null;destination=null;
    }

    @Override boolean clearRoute() {
        if(route==null && !pending) return false;
        generation++;pending=false;route=null;redraw=false;
        removeLine();refreshRoute();
        following=true;centered=false;move();
        return true;
    }

    private void drawRoute() {
        if(map==null || route==null) return;
        redraw=false;
        removeLine();
        outline=map.addPolyline(new PolylineOptions().addAll(route.points).color(0xff103b94).width(a.p(13)).zIndex(2));
        line=map.addPolyline(new PolylineOptions().addAll(route.points).color(0xff2685ff).width(a.p(8)).zIndex(3));
        destination=map.addMarker(new MarkerOptions().position(route.points.get(route.points.size()-1))
                .title(route.destination).zIndex(5));
    }

    private void overview() {
        if(map==null || route==null || surface==null) return;
        following=false;
        map.stopAnimation();
        LatLngBounds.Builder bounds=new LatLngBounds.Builder();
        for(LatLng point:route.points) bounds.include(point);
        if(fresh()) bounds.include(new LatLng(fix.getLatitude(),fix.getLongitude()));
        int w=surface.getWidth(),h=surface.getHeight()-a.p(68);
        if(w>0 && h>0) map.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds.build(),w,h,
                Math.min(a.p(60),Math.min(w,h)/4)));
        tick();
    }

    private boolean trafficEnabled() { return a.prefs.getBoolean("liveTraffic",true); }

    private void updateTraffic() {
        traffic.setText(trafficEnabled()?"จราจร • เปิด":"จราจร • ปิด");
        traffic.setTextColor(trafficEnabled()?0xff6ae3c5:0xffccdae5);
        if(map!=null) map.setTrafficEnabled(trafficEnabled());
    }

    private void create() {
        GoogleApiAvailability api=GoogleApiAvailability.getInstance();
        int code=api.isGooglePlayServicesAvailable(a);
        if(code!=ConnectionResult.SUCCESS) {
            failure="Google Play services: "+api.getErrorString(code);
            return;
        }
        failure=null;
        loadingSince=SystemClock.elapsedRealtime();
        // Country overview only until the car supplies a fresh fix.
        MapView candidate=new MapView(a,new GoogleMapOptions()
                .camera(CameraPosition.fromLatLngZoom(new LatLng(13.5,101),5)).zoomControlsEnabled(true));
        surface=candidate;
        view.addView(candidate,3,new LinearLayout.LayoutParams(-1,0,1));
        candidate.onCreate(null);
        candidate.getMapAsync(google->{
            if(surface!=candidate) return;
            map=google;
            cameras.attach(a,map,camerasOn());
            map.setOnMapLongClickListener(point->prompt(coordinates(point)));
            drawRoute();
            if(!following && route!=null) overview();
            // Use the same accepted TQ9 fix for the blue dot and the camera.
            map.setLocationSource(new LocationSource() {
                @Override public void activate(OnLocationChangedListener listener) {
                    indicator=listener;
                    if(active && allowed() && fresh()) listener.onLocationChanged(fix);
                }
                @Override public void deactivate() { indicator=null; }
            });
            updateTraffic();
            map.getUiSettings().setMapToolbarEnabled(false);
            map.getUiSettings().setMyLocationButtonEnabled(false);
            map.setOnCameraMoveStartedListener(reason->{
                if(reason==GoogleMap.OnCameraMoveStartedListener.REASON_GESTURE) {
                    following=false;
                    tick();
                }
            });
            map.setOnMapLoadedCallback(()->{
                if(surface==candidate) { loaded=true;tick(); }
            });
            if(active) {
                locationLayer(true);
                move();
            }
        });
    }

    @Override void visible(boolean shown) {
        if(shown==active) return;
        active=shown;
        if(!shown) {
            if(tracking) locations.removeUpdates(this);
            tracking=false;
            indicator=null;
            locationLayer(false);
            if(surface!=null) { surface.onPause();surface.onStop(); }
            return;
        }
        if(surface==null) create();
        if(surface!=null) {
            surface.onStart();
            surface.onResume();
            if(route!=null && (redraw || line==null) && map!=null) { drawRoute();overview(); }
            if(routeError!=null) { a.message(routeError);routeError=null; }
            if(!allowed() && !asked) view.post(()->{
                if(active && !allowed() && !asked) requestLocation();
            });
            listen();
        }
        tick();
    }

    private boolean fine() {
        return a.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED;
    }
    private boolean allowed() {
        return fine() || a.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED;
    }
    private void requestLocation() {
        asked=true;
        a.requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION},LOCATION_REQUEST);
    }
    @Override void permissionResult() {
        if(active) { listen();tick(); }
    }

    private void locationLayer(boolean show) {
        if(map==null) return;
        try { map.setMyLocationEnabled(show && allowed()); }
        catch(SecurityException denied) { a.message("โปรดอนุญาตตำแหน่งให้ Minimal CarPlay"); }
    }

    private void listen() {
        if(!allowed()) { fix=null;centered=false;return; }
        locationLayer(true);
        if(locations==null || tracking) return;
        for(String source:new String[]{LocationManager.GPS_PROVIDER,LocationManager.NETWORK_PROVIDER}) {
            if(source.equals(LocationManager.GPS_PROVIDER) && !fine()) continue;
            try {
                locations.requestLocationUpdates(source,1000,0,this);
                tracking=true;
                Location recent=locations.getLastKnownLocation(source);
                if(recent!=null) onLocationChanged(recent);
            } catch(IllegalArgumentException | SecurityException unavailable) {
                // Some head units provide GPS only; try the other provider independently.
            }
        }
    }

    private static long time(Location value) {
        return value==null?-1:value.getElapsedRealtimeNanos()/1000000;
    }

    @Override public void onLocationChanged(Location next) {
        if(!active || !allowed() || !FixPolicy.accept(SystemClock.elapsedRealtime(),time(next),next.getAccuracy(),
                time(fix),fix==null?0:fix.getAccuracy())) return;
        if(fix!=null && fix.getAccuracy()>250 && next.getAccuracy()<=50) centered=false;
        fix=new Location(next);
        if(indicator!=null) indicator.onLocationChanged(fix);
        else locationLayer(true);
        move();
        tick();
    }
    @Override public void onProviderEnabled(String provider) { tick(); }
    @Override public void onProviderDisabled(String provider) { tick(); }
    @Override public void onStatusChanged(String provider,int status,Bundle extras) {}

    private boolean fresh() {
        return fix!=null && SystemClock.elapsedRealtime()-time(fix)<=FixPolicy.FRESH_MS;
    }

    private void move() {
        if(!active || !following || map==null || !fresh()) return;
        LatLng point=new LatLng(fix.getLatitude(),fix.getLongitude());
        CameraPosition current=map.getCameraPosition();
        CameraPosition.Builder camera=CameraPosition.builder(current).target(point);
        if(a.prefs.getBoolean("headingUp",false) && fix.hasBearing() && fix.hasSpeed()
                && fix.getSpeed()>=3 && fix.getAccuracy()<=30
                && (!fix.hasBearingAccuracy() || fix.getBearingAccuracyDegrees()<=30))
            camera.bearing(fix.getBearing());
        if(!centered) {
            camera.zoom(FixPolicy.initialZoom(fix.getAccuracy()));
            map.moveCamera(CameraUpdateFactory.newCameraPosition(camera.build()));
            centered=true;
        } else map.animateCamera(CameraUpdateFactory.newCameraPosition(camera.build()),650,null);
    }

    private boolean timedOut() {
        return !loaded && SystemClock.elapsedRealtime()-loadingSince>30000;
    }

    private void recenter() {
        if(failure!=null || timedOut()) {
            destroy();
            visible(true);
        } else if(!allowed()) {
            if(!asked || a.shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)) requestLocation();
            else a.launch(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+a.getPackageName())));
        } else if(!fine() && (!tracking || !providerEnabled())) {
            a.launch(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+a.getPackageName())));
        } else if(!tracking || !providerEnabled()) {
            a.system(Settings.ACTION_LOCATION_SOURCE_SETTINGS);
        } else {
            following=true;
            centered=false;
            move();
            tick();
        }
    }

    private boolean providerEnabled() {
        if(locations==null) return false;
        return (fine() && locations.isProviderEnabled(LocationManager.GPS_PROVIDER))
                || locations.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
    }

    @Override void tick() {
        if(!active) return;
        if(fix!=null && !fresh()) {
            fix=null;
            locationLayer(false);
        }
        String line=a.prefs.getBoolean("mapsBanner",false)?SessionAccess.instruction:null;
        // The external navigator may have rerouted. Never pair its next turn with our old preview.
        if(line!=null && (pending || route!=null)) clearRoute();
        banner.setVisibility(line==null?android.view.View.GONE:android.view.View.VISIBLE);
        if(line!=null) banner.setText("Maps ↗  "+line);
        String label,action="ตำแหน่งรถ";
        if(failure!=null || timedOut()) {
            label=failure!=null?failure:"แผนที่ยังไม่โหลด • ตรวจเน็ต คีย์ Maps SDK และ Billing";
            action="ลองอีกครั้ง";
        } else if(!allowed()) {
            label="อนุญาตตำแหน่งให้ Minimal CarPlay";
            action="เปิดสิทธิ์";
        } else if(!tracking || !providerEnabled()) {
            label=fine()?"ไม่พบแหล่งตำแหน่ง • ตรวจ GPS":"ต้องใช้ตำแหน่งแม่นยำสำหรับ GPS";
            action=fine()?"ตั้งค่า GPS":"เปิดสิทธิ์";
        } else if(!fresh()) label="รอสัญญาณตำแหน่งรถ…";
        else if(!loaded) label="ได้รับตำแหน่งแล้ว • กำลังโหลดแผนที่…";
        else label=(fix.hasSpeed() && fix.getAccuracy()<=30?Math.round(fix.getSpeed()*3.6)+" กม./ชม. • ":"")
                +(following?"ตามรถ":"เลื่อนเอง")+" • ±"+Math.round(fix.getAccuracy())+" ม.";
        String nearby=camerasOn()?cameras.nearby(fix):"";
        status.setText(nearby.isEmpty()?label:label+"\n"+nearby);
        follow.setText(action);
    }

    @Override void lowMemory() { if(surface!=null) surface.onLowMemory(); }
    @Override void destroy() {
        generation++;pending=false;refreshRoute();
        visible(false);
        if(surface!=null) {
            removeLine();
            cameras.clear();
            MapView old=surface;
            surface=null;
            map=null;
            view.removeView(old);
            old.onDestroy();
        }
        loaded=false;
        centered=false;
        following=true;
    }
}
