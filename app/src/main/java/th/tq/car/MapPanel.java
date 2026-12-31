package th.tq.car;

import android.Manifest;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.io.File;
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
    private Marker marker;
    private boolean active, follow = true;

    MapPanel(HomeActivity host) {
        a = host;
        locations = a.getSystemService(LocationManager.class);
        IConfigurationProvider config = Configuration.getInstance();
        config.setUserAgentValue("MinimalCarPlay/0.2 (Android; th.tq.car)");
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
        put(a.button("Google Maps  ↗", v -> a.open("Google Maps")), 200, 60, Gravity.TOP | Gravity.LEFT, 16);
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
        put(locate, 188, 54, Gravity.LEFT | Gravity.BOTTOM, 54);
        put(a.text("© OpenStreetMap contributors", 15, v -> a.url("https://www.openstreetmap.org/copyright")),
                266, 36, Gravity.LEFT | Gravity.BOTTOM, 8);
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
