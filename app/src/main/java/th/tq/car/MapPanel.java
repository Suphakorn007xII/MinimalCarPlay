package th.tq.car;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.BitmapDrawable;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.speech.tts.TextToSpeech;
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
import org.osmdroid.events.MapEventsReceiver;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.CustomZoomButtonsController;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.MapEventsOverlay;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polyline;
import org.osmdroid.views.overlay.TilesOverlay;

final class MapPanel implements LocationListener {
    final FrameLayout view;
    private final HomeActivity a;
    private final LocationManager locations;
    private final MapView map;
    private final TextView locate,guide,navigate;
    private final LinearLayout bar;
    private Marker marker, destination;
    private Location fix;
    private DrivingRoute route;
    private final Polyline path;
    private int searchId,routeId,spoken=-1;
    private long lastRequest;
    private boolean active, follow=true, waiting,loading,ttsReady,googleBanner;
    private TextToSpeech speech;

    MapPanel(HomeActivity host) {
        a = host;
        locations = a.getSystemService(LocationManager.class);
        IConfigurationProvider config = Configuration.getInstance();
        config.setUserAgentValue("MinimalCarPlay/0.5 (Android; th.tq.car)");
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
        map.setOnTouchListener((v,event)->{
            if(event.getActionMasked()==android.view.MotionEvent.ACTION_MOVE) follow=false;
            return false;
        });
        map.getOverlays().add(new MapEventsOverlay(new MapEventsReceiver() {
            public boolean singleTapConfirmedHelper(GeoPoint point) { return false; }
            public boolean longPressHelper(GeoPoint point) {
                new AlertDialog.Builder(a).setTitle("นำทางไปจุดที่ปักบนแผนที่?")
                    .setPositiveButton("นำทาง",(d,i)->select(point,"จุดหมาย",true))
                    .setNegativeButton("ยกเลิก",null).show();
                return true;
            }
        }));
        path=new Polyline(map);
        path.setWidth(a.p(12));path.setColor(0xff47aaff);path.setInfoWindow(null);
        path.setOnClickListener((line,m,p)->false);
        path.setEnabled(false);
        map.getOverlays().add(path);
        view.addView(map);
        bar=a.row();
        a.add(bar,a.text("ค้นหา",20,v->searchDialog(false)),102,60);
        a.add(bar,a.text("Google Maps ▾",18,v->a.widgets.choose("Maps")),162,60);
        put(bar,264,60,Gravity.TOP | Gravity.LEFT,16);
        guide=a.text("",22,v->{
            if(googleBanner) a.widgets.choose("Maps");else routeOptions();
        });
        guide.setSingleLine(false);guide.setMaxLines(2);
        guide.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
        guide.setPadding(a.p(16),0,a.p(10),0);
        put(guide,364,96,Gravity.TOP|Gravity.LEFT,14);
        guide.setBackground(a.bg(0xff096449));guide.setVisibility(View.GONE);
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
        navigate=a.text("นำทาง",18,v->navigate());
        put(navigate,150,54,Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM,54);
        put(a.text("© OpenStreetMap • OSRM / FOSSGIS • แจ้งแก้ไข",14,v->
                a.choose("ข้อมูลแผนที่",new String[]{"© OpenStreetMap contributors • ODbL","OSRM • FOSSGIS","แจ้งแก้ไขแผนที่"},
                        i->a.url(new String[]{"https://www.openstreetmap.org/copyright","https://routing.openstreetmap.de/about.html",
                                "https://www.openstreetmap.org/fixthemap"}[i]))),
                355,36,Gravity.LEFT | Gravity.BOTTOM,8);
    }

    private void searchDialog(boolean start) {
        EditText input=new EditText(a);
        input.setSingleLine();
        input.setHint("ชื่อสถานที่หรือที่อยู่");
        new AlertDialog.Builder(a).setTitle("ค้นหาบนแผนที่").setView(input)
                .setPositiveButton("ค้นหา",(d,i)->search(input.getText().toString().trim(),start))
                .setNegativeButton("ยกเลิก",null).show();
    }

    private void navigate() {
        if(loading || waiting || route!=null) { routeOptions();return; }
        if(destination==null) { searchDialog(true);return; }
        if(!a.prefs.getBoolean("routeConsent",false)) {
            new AlertDialog.Builder(a).setTitle("นำทางใน Launcher • รุ่นทดสอบ")
                .setMessage("ส่งพิกัดรถและจุดหมายให้ routing.openstreetmap.de (OSRM) เมื่อขอเส้นทาง ไม่รวมจราจรสด ใช้เฉพาะขณะเปิดแผนที่ โปรดยึดป้ายจราจรเป็นหลัก")
                .setPositiveButton("อนุญาตและเริ่ม",(d,i)->{
                    a.prefs.edit().putBoolean("routeConsent",true).apply();begin();
                }).setNeutralButton("Google Maps ↗",(d,i)->external())
                .setNegativeButton("ยกเลิก",null).show();
        } else begin();
    }

    private void external() {
        if(destination==null) { a.open("Google Maps");return; }
        GeoPoint point=destination.getPosition();
        stop();
        String coords=point.getLatitude()+","+point.getLongitude();
        if(!a.launch(new Intent(Intent.ACTION_VIEW,Uri.parse("google.navigation:q="+coords))
                .setPackage(a.packageFor("Google Maps"))))
            a.url("https://www.google.com/maps/dir/?api=1&destination="+coords+"&dir_action=navigate");
    }

    private void select(GeoPoint point,String name,boolean start) {
        stop();follow=false;
        if(destination==null) {
            destination=new Marker(map);map.getOverlays().add(destination);
        }
        destination.setPosition(point);destination.setTitle(name);
        map.getController().setCenter(point);map.invalidate();
        if(start) navigate();
    }

    private void banner(String text) {
        googleBanner=false;
        bar.setVisibility(View.GONE);guide.setVisibility(View.VISIBLE);guide.setText(text);
        navigate.setText("เส้นทาง ▾");
    }

    private void routeOptions() {
        boolean voice=a.prefs.getBoolean("spokenTurns",true);
        a.choose("นำทาง • OSRM",new String[]{"คำนวณเส้นทางใหม่",voice?"ปิดเสียงนำทาง":"เปิดเสียงนำทาง",
                "เปลี่ยนปลายทาง","ใช้ Google Maps ↗","จบการนำทาง"},i->{
            if(i==0) { if(!loading) begin(); }
            if(i==1) {
                a.prefs.edit().putBoolean("spokenTurns",!voice).apply();
                if(voice && speech!=null) speech.stop();
                if(!voice) initSpeech();
            }
            if(i==2) searchDialog(true);
            if(i==3) external();
            if(i==4) stop();
        });
    }

    void stop() {
        routeId++;waiting=false;loading=false;route=null;spoken=-1;
        if(speech!=null) speech.stop();
        googleBanner=false;path.setEnabled(false);path.setPoints(new ArrayList<>());
        map.setMapOrientation(0);map.setMapCenterOffset(0,0);
        guide.setVisibility(View.GONE);bar.setVisibility(View.VISIBLE);navigate.setText("นำทาง");
        map.invalidate();
    }

    private void begin() {
        if(loading) return;
        if(lastRequest>0 && SystemClock.elapsedRealtime()-lastRequest<6500) {
            a.message("โปรดรอสักครู่ก่อนขอเส้นทางใหม่");return;
        }
        stop();waiting=true;follow=true;
        banner("รอพิกัด GPS ที่แม่นยำ…");
        if(a.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED) {
            a.requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION},8);
            return;
        }
        startLocation();
        if(usable(fix)) calculate();
    }

    void locationPermission() {
        if(waiting && a.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED) {
            stop();a.message("ต้องอนุญาตตำแหน่งแบบแม่นยำเพื่อนำทาง");
        }
        startLocation();
    }

    private boolean usable(Location loc) {
        return loc!=null && loc.hasAccuracy() && loc.getAccuracy()<=50 &&
                SystemClock.elapsedRealtimeNanos()-loc.getElapsedRealtimeNanos()<15000000000L;
    }

    private void calculate() {
        if(!active || !waiting || !usable(fix) || destination==null) return;
        waiting=false;loading=true;lastRequest=SystemClock.elapsedRealtime();
        int request=++routeId;
        Location origin=fix;
        GeoPoint end=destination.getPosition();
        banner("กำลังหาเส้นทาง…");
        new Thread(()->{
            try {
                DrivingRoute result=DrivingRoute.load(origin.getLatitude(),origin.getLongitude(),
                        end.getLatitude(),end.getLongitude());
                List<GeoPoint> points=new ArrayList<>(result.line.size());
                for(DrivingRoute.Point p:result.line) points.add(new GeoPoint(p.lat,p.lon));
                a.runOnUiThread(()->{
                    if(request!=routeId || a.isDestroyed()) return;
                    loading=false;route=result;path.setPoints(points);path.setEnabled(true);
                    map.getController().setZoom(17.0);
                    banner("รอ GPS…");
                    if(active) { initSpeech();guide(); }
                });
            } catch(Exception failed) {
                a.runOnUiThread(()->{
                    if(request!=routeId || a.isDestroyed()) return;
                    stop();a.message("หาเส้นทางไม่ได้ ตรวจอินเทอร์เน็ตหรือเลือกจุดใกล้ถนน");
                });
            }
        },"driving-directions").start();
    }

    private void initSpeech() {
        if(speech!=null || !a.prefs.getBoolean("spokenTurns",true)) return;
        speech=new TextToSpeech(a,status->a.runOnUiThread(()->{
            if(speech==null) return;
            ttsReady=status==TextToSpeech.SUCCESS && speech.setLanguage(new Locale("th","TH"))>=0;
            if(!ttsReady) a.message("ไม่พบเสียงอ่านภาษาไทย ใช้คำแนะนำบนแผนที่");
            else if(active && route!=null) guide();
        }));
    }

    private void guide() {
        if(route==null) return;
        if(!usable(fix)) { banner("รอสัญญาณ GPS…");return; }
        if(follow) {
            map.setMapCenterOffset(0,map.getHeight()/6);
            map.getController().setCenter(new GeoPoint(fix));
            if(fix.hasBearing() && fix.getSpeed()>2) map.setMapOrientation(-fix.getBearing());
        }
        if(!route.match(fix.getLatitude(),fix.getLongitude())) {
            banner("ออกนอกเส้นทาง\nแตะเพื่อคำนวณใหม่");return;
        }
        if(route.remaining()<25 && fix.distanceTo(endLocation())<60) {
            stop();a.message("ถึงจุดหมายแล้ว");say("ถึงจุดหมายแล้ว");return;
        }
        DrivingRoute.Turn turn=route.turns.get(route.next);
        double distance=route.untilTurn();
        long minutes=Math.max(1,Math.round(route.seconds*route.remaining()/route.length/60));
        banner(DrivingRoute.distance(distance)+" • "+turn.action+"\n"+turn.road);
        navigate.setText(DrivingRoute.distance(route.remaining())+" • "+minutes+" นาที");
        int cue=route.next*3+(distance<65?2:distance<400?1:0);
        if(cue>spoken && ttsReady && a.prefs.getBoolean("spokenTurns",true)) {
            spoken=cue;
            say((distance<25?"":"อีก "+DrivingRoute.distance(distance).replace("กม.","กิโลเมตร").replace("ม.","เมตร")+" ")+turn.action+" "+turn.road);
        }
    }

    private Location endLocation() {
        DrivingRoute.Point last=route.line.get(route.line.size()-1);
        Location result=new Location("route");result.setLatitude(last.lat);result.setLongitude(last.lon);
        return result;
    }

    private void say(String text) {
        if(ttsReady && a.prefs.getBoolean("spokenTurns",true))
            speech.speak(text,TextToSpeech.QUEUE_FLUSH,null,"turn");
    }

    void tick() {
        if(!active) return;
        if(route!=null && !usable(fix)) banner("รอสัญญาณ GPS…");
        if(route!=null || waiting || loading) return;
        String turn=SessionAccess.instruction;
        if(turn!=null) {
            googleBanner=true;bar.setVisibility(View.GONE);guide.setVisibility(View.VISIBLE);
            guide.setText("Maps • "+turn);
        } else if(googleBanner) {
            googleBanner=false;bar.setVisibility(View.VISIBLE);guide.setVisibility(View.GONE);
        }
    }

    private void noResults(String query) {
        a.choose("ไม่พบผล • กดค้างบนแผนที่เพื่อปักหมุดได้",new String[]{"ลองอีกครั้ง","ค้นหาใน Google Maps ↗"},i->{
            if(i==0) searchDialog(true);
            else a.url("https://www.google.com/maps/search/?api=1&query="+android.net.Uri.encode(query));
        });
    }

    void search(String query,boolean start) {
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
                if(start && matches.size()==1) {
                    Address found=matches.get(0);
                    select(new GeoPoint(found.getLatitude(),found.getLongitude()),names[0],true);
                    return;
                }
                a.choose(start?"เลือกจุดหมายเพื่อนำทาง":"ผลการค้นหา",names,i->{
                    Address address=matches.get(i);
                    select(new GeoPoint(address.getLatitude(),address.getLongitude()),names[i],start);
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
            if(route!=null) { initSpeech();guide(); }
        } else {
            searchId++;
            if(speech!=null) speech.stop();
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
                    locations.requestLocationUpdates(provider, 1000, 0, this);
                    requested = true;
                }
            } catch (SecurityException | IllegalArgumentException ignored) {}
        }
        locate.setText(!requested ? "โปรดเปิด GPS" : marker == null ? "รอตำแหน่ง…" : "ตำแหน่งรถ");
        if(!requested && waiting) banner("โปรดเปิด GPS ในการตั้งค่ารถ");
    }

    @Override public void onLocationChanged(Location location) {
        if (!active) return;
        if(usable(fix) && !usable(location)) return;
        fix=location;
        GeoPoint point = new GeoPoint(location);
        if (marker == null) {
            marker = new Marker(map);
            int size=a.p(58);
            Bitmap icon=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);
            Canvas canvas=new Canvas(icon);canvas.scale(size/60f,size/60f);
            Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);paint.setColor(0xffffffff);
            canvas.drawCircle(30,30,30,paint);paint.setColor(0xff1979ef);
            canvas.drawCircle(30,30,27,paint);paint.setColor(0xffffffff);
            Path arrow=new Path();arrow.moveTo(30,10);arrow.lineTo(47,46);
            arrow.lineTo(30,38);arrow.lineTo(13,46);arrow.close();canvas.drawPath(arrow,paint);
            marker.setIcon(new BitmapDrawable(a.getResources(),icon));
            marker.setAnchor(.5f,.5f);marker.setFlat(true);
            marker.setTitle("ตำแหน่งรถ");
            map.getOverlays().add(marker);
        }
        marker.setPosition(point);
        if(location.hasBearing() && location.getSpeed()>2) marker.setRotation(-location.getBearing());
        locate.setText("ตำแหน่งรถ");
        if (follow && route==null) map.getController().setCenter(point);
        if(waiting) calculate();
        if(route!=null) guide();
        map.invalidate();
    }
    @Override public void onProviderEnabled(String name) {}
    @Override public void onProviderDisabled(String name) {}
    @Override public void onStatusChanged(String name, int status, Bundle extras) {}
    void destroy() {
        routeId++;visible(false);
        if(speech!=null) { speech.shutdown();speech=null; }
        map.onDetach();
    }
}
