package th.tq.car;

import android.Manifest;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.osmdroid.config.Configuration;
import org.osmdroid.config.IConfigurationProvider;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.CustomZoomButtonsController;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.TilesOverlay;

final class MapPanel implements LocationListener {
    final FrameLayout view;
    private final HomeActivity a;
    private final LocationManager locations;
    private final MapView map;
    private final TextView locate;
    private Marker marker, destination;
    private int searchId;
    private boolean active, follow = true;

    MapPanel(HomeActivity host) {
        a = host;
        locations = a.getSystemService(LocationManager.class);
        IConfigurationProvider config = Configuration.getInstance();
        config.setUserAgentValue("MinimalCarPlay/0.4 (Android; th.tq.car)");
        config.setOsmdroidBasePath(a.getCacheDir());
        config.setOsmdroidTileCache(new File(a.getCacheDir(), "tiles"));
        config.setTileFileSystemCacheMaxBytes(64L << 20);
        config.setTileFileSystemCacheTrimBytes(48L << 20);
        view = new FrameLayout(a);
        view.setBackground(a.bg(0xff232e3b));
        view.setClipToOutline(true);
        map = new MapView(a);
        map.setDestroyMode(false);
        map.setTileSource(TileSourceFactory.MAPNIK);
        map.setMultiTouchControls(true);
        map.getZoomController().setVisibility(CustomZoomButtonsController.Visibility.NEVER);
        map.getOverlayManager().getTilesOverlay().setColorFilter(TilesOverlay.INVERT_COLORS);
        map.getController().setZoom(15.0);
        map.setExpectedCenter(new GeoPoint(13.73, 100.54));
        map.setOnTouchListener((v, event) -> { follow = false; return false; });
        view.addView(map);
        LinearLayout bar=a.row();
        a.add(bar,a.text("ค้นหา",20,v->searchDialog()),102,60);
        a.add(bar,a.text("Google Maps ▾",18,v->a.widgets.choose("Maps")),162,60);
        put(bar,264,60,Gravity.TOP | Gravity.LEFT,16);
        put(a.image(R.drawable.expand, "ขยายแผนที่", v -> a.expand("Maps")), 60, 60, Gravity.TOP | Gravity.RIGHT, 16);
        put(a.button("+", v -> map.getController().zoomIn()), 62, 62, Gravity.RIGHT | Gravity.BOTTOM, 94);
        put(a.button("−", v -> map.getController().zoomOut()), 62, 62, Gravity.RIGHT | Gravity.BOTTOM, 22);
        locate = a.button("ตำแหน่งรถ", v -> {
            follow = true;
            if (!permitted()) {
                a.requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION}, 8);
            } else {
                if (marker != null) map.getController().setCenter(marker.getPosition());
                startLocation();
            }
        });
        put(locate, 150, 54, Gravity.LEFT | Gravity.BOTTOM, 54);
        put(a.text("นำทาง ↗",18,v->navigate()),122,54,Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM,54);
        put(a.text("© OpenStreetMap contributors", 15, v -> a.url("https://www.openstreetmap.org/copyright")),
                266, 36, Gravity.LEFT | Gravity.BOTTOM, 8);
    }

    private void searchDialog() {
        EditText input=new EditText(a);
        input.setSingleLine();
        input.setHint("ชื่อสถานที่หรือที่อยู่");
        new AlertDialog.Builder(a).setTitle("ค้นหาบนแผนที่").setView(input)
                .setPositiveButton("ค้นหา",(d,i)->search(input.getText().toString().trim()))
                .setNegativeButton("ยกเลิก",null).show();
    }

    private void navigate() {
        if(destination==null) { a.open("Google Maps");return; }
        GeoPoint point=destination.getPosition();
        a.url("https://www.google.com/maps/dir/?api=1&destination="+point.getLatitude()+","+point.getLongitude());
    }

    private void noResults(String query) {
        a.choose("ไม่พบผลในเครื่องหรือไม่มีบริการค้นหา",new String[]{"ลองอีกครั้ง","ค้นหาใน Google Maps ↗"},i->{
            if(i==0) searchDialog();
            else a.url("https://www.google.com/maps/search/?api=1&query="+android.net.Uri.encode(query));
        });
    }

    private void search(String query) {
        if(query.isEmpty()) return;
        if(!Geocoder.isPresent()) { noResults(query);return; }
        int request=++searchId;
        a.message("กำลังค้นหา "+query);
        new Thread(()->{
            List<Address> matches=new ArrayList<>();
            try {
                Geocoder service=new Geocoder(a.getApplicationContext(),new Locale("th","TH"));
                List<Address> results=service.getFromLocationName(query,5);
                if(results!=null) for(Address address:results) {
                    if(address.hasLatitude() && address.hasLongitude()) matches.add(address);
                }
            } catch(java.io.IOException | RuntimeException unavailable) { /* Offer an external search below. */ }
            a.runOnUiThread(()->{
                if(a.isDestroyed() || !active || request!=searchId) return;
                if(matches.isEmpty()) { noResults(query);return; }
                String[] names=new String[matches.size()];
                for(int i=0;i<names.length;i++) {
                    String line=matches.get(i).getAddressLine(0);
                    names[i]=line==null?query:line;
                }
                a.choose("ผลการค้นหา",names,i->{
                    Address address=matches.get(i);
                    GeoPoint point=new GeoPoint(address.getLatitude(),address.getLongitude());
                    follow=false;
                    if(destination==null) {
                        destination=new Marker(map);
                        map.getOverlays().add(destination);
                    }
                    destination.setPosition(point);
                    destination.setTitle(names[i]);
                    map.getController().setCenter(point);
                    map.invalidate();
                });
            });
        },"location-search").start();
    }

    private void put(View child, int w, int h, int gravity, int offset) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(a.p(w), a.p(h), gravity);
        lp.setMargins(a.p(14), a.p(offset), a.p(14), a.p(offset));
        child.setBackground(a.bg(0xf017202c));
        view.addView(child, lp);
    }

    private boolean permitted() {
        return a.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    void visible(boolean show) {
        if (active == show) return;
        active = show;
        if (show) {
            map.onResume();
            startLocation();
        } else {
            searchId++;
            locations.removeUpdates(this);
            map.onPause();
        }
    }

    void startLocation() {
        if (!active || !permitted()) return;
        boolean requested = false;
        for (String provider : new String[]{"gps", "network"}) {
            try {
                if (locations.isProviderEnabled(provider)) {
                    locations.requestLocationUpdates(provider, 2500, 5, this);
                    requested = true;
                }
            } catch (SecurityException | IllegalArgumentException ignored) {}
        }
        locate.setText(!requested ? "โปรดเปิด GPS" : marker == null ? "รอตำแหน่ง…" : "ตำแหน่งรถ");
    }

    @Override public void onLocationChanged(Location location) {
        if (!active) return;
        GeoPoint point = new GeoPoint(location);
        if (marker == null) {
            marker = new Marker(map);
            marker.setTitle("ตำแหน่งรถ");
            map.getOverlays().add(marker);
        }
        marker.setPosition(point);
        locate.setText("ตำแหน่งรถ");
        if (follow) map.getController().setCenter(point);
        map.invalidate();
    }
    @Override public void onProviderEnabled(String name) {}
    @Override public void onProviderDisabled(String name) {}
    @Override public void onStatusChanged(String name, int status, Bundle extras) {}
    void destroy() { visible(false); map.onDetach(); }
}
