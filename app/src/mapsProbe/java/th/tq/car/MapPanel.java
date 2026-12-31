package th.tq.car;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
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
        a.add(bar,a.button("นำทาง ↗",v->search()),126,54);
        a.add(bar,a.image(R.drawable.expand,"ขยายแผนที่",v->a.expand("Maps")),64,60);
        a.add(view,bar,-1,64);
        banner=a.text("",22,v->a.open("Maps"));
        banner.setBackground(a.bg(0xff00634f));
        banner.setSingleLine(false);
        banner.setMaxLines(2);
        banner.setVisibility(android.view.View.GONE);
        a.add(view,banner,-1,74);
        LinearLayout bottom=a.row();
        status=a.text("",18,v->recenter());
        status.setSingleLine(false);
        status.setMaxLines(2);
        a.flex(bottom,status,1);
        follow=a.button("ตำแหน่งรถ",v->recenter());
        a.add(bottom,follow,158,56);
        a.add(view,bottom,-1,64);
        updateTraffic();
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
        view.addView(candidate,2,new LinearLayout.LayoutParams(-1,0,1));
        candidate.onCreate(null);
        candidate.getMapAsync(google->{
            if(surface!=candidate) return;
            map=google;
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
        if(!centered) {
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(point,FixPolicy.initialZoom(fix.getAccuracy())));
            centered=true;
        } else map.animateCamera(CameraUpdateFactory.newLatLng(point),650,null);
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
        banner.setVisibility(line==null?android.view.View.GONE:android.view.View.VISIBLE);
        if(line!=null) banner.setText(line);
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
        else label=(following?"ติดตามรถ":"เลื่อนแผนที่เอง")+"  •  ±"+Math.round(fix.getAccuracy())+" ม.";
        status.setText(label);
        follow.setText(action);
    }

    @Override void lowMemory() { if(surface!=null) surface.onLowMemory(); }
    @Override void destroy() {
        visible(false);
        if(surface!=null) {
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
