package th.tq.car;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.role.RoleManager;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

public class HomeActivity extends Activity {
    private static final String[] DOCK = {"Android Auto","Home","Apps","กล้อง 360°"};
    private static final int[] ICONS = {R.drawable.auto,R.drawable.home,R.drawable.grid,R.drawable.camera};
    Dashboard dashboard;
    Maintenance maintenance;
    private static final String[] TABS = {"หน้าจอหลัก","เมนูลัด","เสียงและแสง","ผู้ช่วยเสียง","ระบบรถ","อัปเดต","ทดลองโควตา"};
    private final QuotaTrial quotaTrial=new QuotaTrial(this);
    private final Handler handler = new Handler();
    private static final int BT_PERMISSION=809;
    private static final String AUTO_BT="autoBtMusic";
    private static final String SINK="android.bluetooth.a2dp-sink.profile.action.CONNECTION_STATE_CHANGED";
    private boolean listeningBt,connectedBt;
    private final Runnable resumeBt=this::tryResumeMusic;
    private void tryResumeMusic() {
        if(resumed && btAllowed() && prefs.getBoolean(AUTO_BT,false)) media.resumeBluetooth();
    }
    private final BroadcastReceiver bluetoothAudio=new BroadcastReceiver() {
        @Override public void onReceive(Context context,Intent intent) {
            int state=intent.getIntExtra(BluetoothProfile.EXTRA_STATE,-1);
            if(state==BluetoothProfile.STATE_DISCONNECTED || state==BluetoothProfile.STATE_DISCONNECTING) {
                connectedBt=false;cancelAutoPlay();
            } else if(state==BluetoothProfile.STATE_CONNECTED && !connectedBt) {
                connectedBt=true;
                if(resumed) scheduleAutoPlay();
            }
        }
    };

    void cancelAutoPlay() { handler.removeCallbacks(resumeBt); }
    private void scheduleAutoPlay() {
        cancelAutoPlay();
        handler.postDelayed(resumeBt,1800);
    }
    private boolean btAllowed() {
        return Build.VERSION.SDK_INT<31 || checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED;
    }
    private void configureBt(boolean enabled) {
        cancelAutoPlay();
        if(listeningBt) { unregisterReceiver(bluetoothAudio);listeningBt=false; }
        connectedBt=false;
        if(!enabled || !btAllowed()) return;
        IntentFilter filter=new IntentFilter(SINK);
        if(Build.VERSION.SDK_INT>=33) registerReceiver(bluetoothAudio,filter,"android.permission.BLUETOOTH_PRIVILEGED",handler,Context.RECEIVER_EXPORTED);
        else registerReceiver(bluetoothAudio,filter,"android.permission.BLUETOOTH_PRIVILEGED",handler);
        listeningBt=true;
    }

    private void autoMusic(boolean enabled) {
        if(enabled && !btAllowed()) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT},BT_PERMISSION);
            return;
        }
        prefs.edit().putBoolean(AUTO_BT,enabled).apply();
        configureBt(enabled);
        settings(4);
        if(enabled && !SessionAccess.connected()) notificationAccess();
        else if(enabled) scheduleAutoPlay();
    }
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (media.view.isShown() || dashboard.view.isShown()) media.poll();
            map.tick();
            maintenance.checkDay();
            levels();
            handler.postDelayed(this, 1000);
        }
    };
    private float scale;
    private LinearLayout content, dock;
    private TextView volume, light, wakeLabel;
    private SeekBar volumeSlider, lightSlider;
    private TextView volumeTitle, lightTitle, lightAccess;
    private boolean lightPrompt;
    private AudioManager audio;
    private MapPanel map;
    private WebView browser;
    private boolean advancedVoice;
    PanelWidgets widgets;
    MediaPanel media;
    SharedPreferences prefs;
    private Voice voice;
    Updates updates;
    private boolean resumed;
    private String full = "", page = "";
    private Toast toast;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("launcher", MODE_PRIVATE);
        audio = getSystemService(AudioManager.class);
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        widgets = new PanelWidgets(this,state);
        updates = new Updates(this);
        migrateDock();
        scale = Math.min(dm.widthPixels / 1280f, dm.heightPixels / 800f);
        getWindow().setStatusBarColor(0xff060d15);
        getWindow().setNavigationBarColor(0xff060d15);
        immersive();
        LinearLayout root = column();
        root.setBackgroundColor(0xff060d15);

        LinearLayout bar = row();
        bar.setPadding(p(22),0,p(12),0);
        TextClock clock = new TextClock(this);
        clock.setFormat12Hour("HH:mm");clock.setFormat24Hour("HH:mm");
        clock.setTextSize(TypedValue.COMPLEX_UNIT_PX, p(25));
        clock.setGravity(Gravity.CENTER_VERTICAL);
        add(bar,clock,115,-1);
        voice = new Voice(this);
        LinearLayout right = row();
        right.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        add(right, centered("Wi-Fi",19,v -> connections(true)),104,60);
        add(right, centered("Bluetooth",19,v -> connections(false)),132,60);
        add(right, centered("⚙  ตั้งค่า",22,v -> settings(0)),140,60);
        flex(bar,right,1);
        flex(root,bar,5);
        content = row();
        flex(root,content,80);
        dock = row();
        dock.setPadding(p(20),0,p(20),0);
        flex(root,dock,15);
        maintenance=new Maintenance(this);
        dashboard=new Dashboard(this);
        media = new MediaPanel(this);
        configureBt(prefs.getBoolean(AUTO_BT,false));
        if(state==null && listeningBt) scheduleAutoPlay();
        map = new MapPanel(this);
        if(MapPanel.LIVE && !prefs.getBoolean("liveMapDefault",false)) {
            prefs.edit().putBoolean("native."+packageFor("Maps"),true).putBoolean("liveMapDefault",true).apply();
        }
        setContentView(root);
        drawDock();
        // Old releases stored a window-only override. Never apply it to the whole device.
        if (prefs.contains("light")) prefs.edit().remove("light").apply();
        page="home";
        if(MaintenanceJob.ACTION.equals(getIntent().getAction())) openMaintenance();
        if(SessionAccess.navigating() && prefs.getBoolean("mapsBanner",false)) full="split";
    }

    private void immersive() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN |
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }
    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if(resumed && voice!=null) {
            if(focus) voice.speech.resume();
            else voice.speech.pause();
        }
        if (focus) {
            immersive();
            if (resumed && map!=null) levels();
        }
    }
    @Override protected void onStart() {
        super.onStart();
        media.start();
        handler.post(tick);
        widgets.start();
        if(page.equals("home")) drawPanels();
    }
    @Override protected void onStop() {
        handler.removeCallbacks(tick);
        media.stop();
        widgets.stop();
        super.onStop();
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        widgets.save(state);
        super.onSaveInstanceState(state);
    }
    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        if(browser!=null) browser.onResume();
        maintenance.refresh();
        SessionAccess.refresh();
        if(map.consumeReturn() && (!page.equals("home") || !full.equals("split"))) fullPanel("split");
        map.visible(map.view.getParent()!=null);
        voice.speech.resume();
    }
    @Override protected void onPause() {
        if(browser!=null) browser.onPause();
        cancelAutoPlay();
        quotaTrial.close();
        resumed = false;
        map.visible(false);
        voice.speech.pause();
        super.onPause();
    }
    @Override public void onLowMemory() {
        super.onLowMemory();
        if(map!=null) map.lowMemory();
    }
    @Override protected void onDestroy() {
        closeBrowser();
        configureBt(false);
        map.destroy();
        updates.close();

        super.onDestroy();
    }
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if(MaintenanceJob.ACTION.equals(intent.getAction())) { map.consumeReturn();maintenance.openList(); }
        else if(map.consumeReturn() || (SessionAccess.navigating() && prefs.getBoolean("mapsBanner",false)))
            fullPanel("split");
        else home();
    }
    @Override public void onBackPressed() {
        if(browser!=null && browser.canGoBack()) { browser.goBack();return; }
        if (!page.equals("home") || !full.isEmpty()) home();
        else if (!isTaskRoot() || !getIntent().hasCategory(Intent.CATEGORY_HOME)) moveTaskToBack(true);
    }
    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request,permissions,results);

        if(request==BT_PERMISSION) {
            if(btAllowed()) autoMusic(true);
            else message("ยังไม่ได้อนุญาต Bluetooth • ปุ่มเพลงยังใช้ได้");
        } else if(request==Maintenance.PERMISSION) maintenance.permissionResult();
        else if(request==MapBase.LOCATION_REQUEST) map.permissionResult();
        else voice.speech.result(request);
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request==SpdAudio.SAVE) {
            if(result==RESULT_OK && data!=null && data.getData()!=null) media.spd.save(data.getData());
            return;
        }
        if(request==Dashboard.PICK_IMAGE) {
            if(result==RESULT_OK && data!=null && data.getData()!=null) dashboard.load(data.getData());
            return;
        }
        widgets.result(request,result);
        if (request == Updates.PERMISSION) updates.permissionResult();
        if (request == Updates.MAPS_PERMISSION && getPackageManager().canRequestPackageInstalls())
            updates.unlockMaps();
        if (request == Updates.UNLOCK && result == RESULT_OK && data != null && data.getData()!=null)
            updates.unlockFile(data.getData());
        if (request == Voice.IMPORT && result == RESULT_OK && data != null && data.getData()!=null)
            voice.importKey(data.getData(), () -> settings(3));
    }

    int p(int n) { return n <= 0 ? n : Math.round(n * scale); }
    GradientDrawable bg(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color); d.setCornerRadius(p(18)); d.setStroke(1,0x24ffffff);
        return d;
    }
    LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setGravity(Gravity.CENTER); return l;
    }
    LinearLayout column() {
        LinearLayout l = row(); l.setOrientation(LinearLayout.VERTICAL); return l;
    }
    void add(LinearLayout parent, View child, int w, int h) { parent.addView(child,p(w),p(h)); }
    void flex(LinearLayout parent, View child, float weight) {
        boolean horizontal = parent.getOrientation() == LinearLayout.HORIZONTAL;
        parent.addView(child,new LinearLayout.LayoutParams(horizontal ? 0 : -1, horizontal ? -1 : 0, weight));
    }
    TextView text(String label, int size, View.OnClickListener click) {
        TextView t = new TextView(this);
        t.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);t.setTextColor(0xfff3f7ff);
        t.setPadding(p(8),0,p(4),0);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX,p(size));
        t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);t.setText(label);
        if (click != null) t.setOnClickListener(click);
        return t;
    }
    TextView centered(String label,int size,View.OnClickListener click) {
        TextView t=text(label,size,click);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0,0,0,0);
        return t;
    }
    TextView button(String label, View.OnClickListener click) {
        TextView t = text(label,21,click);
        t.setBackground(bg(0xff283341));return t;
    }
    ImageView image(int resource,String desc,View.OnClickListener click) {
        ImageView icon = new ImageView(this);
        icon.setContentDescription(desc);
        icon.setImageResource(resource);
        icon.setPadding(p(12),p(12),p(12),p(12));
        if (click != null) icon.setOnClickListener(click);
        return icon;
    }
    void message(String label) {
        if (toast != null) toast.cancel();
        toast = Toast.makeText(this,label,Toast.LENGTH_SHORT);toast.show();
    }
    boolean launch(Intent intent) {
        if(Intent.ACTION_MAIN.equals(intent.getAction()) && intent.getComponent()!=null) {
            String pkg=intent.getComponent().getPackageName();
            if(pkg.equals(SpdAudio.MUSIC)) { media.spd.open();return true; }
            if(pkg.equals(packageFor("Maps"))) { fullPanel("Maps");return true; }
            for(String name:new String[]{"YouTube Music","YouTube","Spotify"}) {
                if(pkg.equals(packageFor(name))) { musicPage(name,"");return true; }
            }
            if(PlaybackPriority.bluetooth(pkg)) {
                choose("เสียง Bluetooth",new String[]{"เปิดแอปของรถ ↗","แผงควบคุมเพลง"},i->{
                    if(i==1) fullPanel("เพลง");
                    else if(!external(intent)) message("เปิดแอปไม่ได้");
                });
                return true;
            }
            if(pkg.equals("com.tencent.ibg.joox")) {
                fullPanel("เพลง");
                message("แผงควบคุมเพลง • กดค้างที่ไอคอนใน Apps เพื่อเปิดแอปจริง");
                return true;
            }
            if(intent.getComponent().equals(shortcut(3))) return external(intent);
            new AlertDialog.Builder(this).setTitle("แอปนี้ไม่มีแผงใน Launcher")
                .setMessage("เลือกวิดเจ็ตของแอปถ้ามี หรือเปิดแอปจริงเต็มจอภายนอก")
                .setPositiveButton("เลือกวิดเจ็ต",(d,i)->widgets.chooseFull())
                .setNeutralButton("เปิดภายนอก ↗",(d,i)->{if(!external(intent)) message("เปิดแอปไม่ได้");})
                .setNegativeButton("ยกเลิก",null).show();
            return true;
        }
        return external(intent);
    }
    private boolean external(Intent intent) {
        try { startActivity(intent);return true; }
        catch (android.content.ActivityNotFoundException | SecurityException ex) { return false; }
    }
    private void closeBrowser() {
        if(browser==null) return;
        if(browser.getParent()!=null) ((ViewGroup)browser.getParent()).removeView(browser);
        browser.stopLoading();browser.destroy();browser=null;
    }

    void musicPage(String name,String query) {
        String host=name.equals("YouTube Music")?"music.youtube.com":name.equals("Spotify")?"open.spotify.com":"m.youtube.com";
        String path=host.equals("open.spotify.com")?"/search/":host.equals("music.youtube.com")?"/search?q=":"/results?search_query=";
        clear("musicWeb");
        LinearLayout body=column(),bar=row();
        flex(content,body,1);
        flex(bar,button("กลับ",v->onBackPressed()),1);
        flex(bar,text(name+" • เว็บในรถ",19,null),3);
        flex(bar,button("แผงเพลง",v->fullPanel("เพลง")),2);
        flex(bar,button("เปิดแอปจริง ↗",v->open(name)),2);
        add(body,bar,-1,62);
        try {
            browser=new WebView(this);
            browser.getSettings().setAllowFileAccess(false);
            browser.getSettings().setAllowContentAccess(false);
            browser.getSettings().setDomStorageEnabled(true);
            browser.getSettings().setJavaScriptEnabled(true);
            browser.setWebViewClient(new WebViewClient(){
                @Override public void onReceivedError(WebView view,WebResourceRequest request,android.webkit.WebResourceError error) {
                    if(request.isForMainFrame() && browser==view) message("โหลดเว็บไม่ได้ • ตรวจอินเทอร์เน็ตหรือเลือกแผงเพลง");
                }
                @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request) {
                    Uri uri=request.getUrl();
                    if("https".equals(uri.getScheme()) && host.equals(uri.getHost())) return false;
                    if(request.isForMainFrame()) message("ลิงก์นี้ต้องเปิดผ่านแอปจริง ↗");
                    return true;
                }
            });
            flex(body,browser,1);
            browser.loadUrl("https://"+host+(query.isEmpty()?"/":path+Uri.encode(query)));
        } catch(RuntimeException missing) {
            closeBrowser();
            flex(body,text("ไม่พบ Android System WebView • เลือกแผงเพลงหรือเปิดแอปจริง",20,null),1);
        }
    }
    void notificationAccess() {
        new AlertDialog.Builder(this).setTitle("สิทธิ์อ่านการแจ้งเตือน")
            .setMessage("ใช้แสดงชื่อเพลง ปก และคำเลี้ยวเมื่อเปิดใช้ Android ให้สิทธิ์อ่านการแจ้งเตือนทั้งเครื่อง หากขึ้นการตั้งค่าที่จำกัด ให้ตรวจข้อมูลแอป → ⋮ → อนุญาตการตั้งค่าที่จำกัด เฉพาะเมื่อเชื่อถือ APK นี้ หากไม่มีเมนู เครื่องอาจไม่รองรับ")
            .setPositiveButton("เปิดสิทธิ์",(d,i)->system(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            .setNeutralButton("ข้อมูลแอป",(d,i)->launch(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName()))))
            .setNegativeButton("ยกเลิก",null).show();
    }
    void system(String action) {
        if (!launch(new Intent(action))) message("เครื่องนี้ไม่รองรับเมนูนี้");
    }
    private void connections(boolean wifi) {
        if(wifi && Build.VERSION.SDK_INT>=29 && launch(new Intent(Settings.Panel.ACTION_WIFI))) return;
        if(!launch(new Intent(wifi?Settings.ACTION_WIFI_SETTINGS:Settings.ACTION_BLUETOOTH_SETTINGS)))
            system(Settings.ACTION_SETTINGS);
    }
    void url(String url) {
        if (!launch(new Intent(Intent.ACTION_VIEW,Uri.parse(url)))) message("ไม่พบแอปที่รองรับ");
    }
    private void clear(String name) {
        closeBrowser();
        quotaTrial.close();
        map.visible(false);
        page = name;content.removeAllViews();widgets.clear();
        int inset=name.equals("home") && full.isEmpty()?0:p(14);
        content.setPadding(inset,0,inset,0);
        volumeSlider=lightSlider=null;
        wakeLabel=null;
        volumeTitle=lightTitle=lightAccess=null;
    }
    void home() { full = ""; drawPanels(); }
    void openMaintenance() {
        clear("maintenance");
        maintenance.show(content);
    }
    void fullPanel(String name) { full = name;drawPanels(); }
    void expand(String name) { fullPanel(full.equals(name)?"split":name); }
    void mapResumeTrip() { map.resumeTrip(); }
    void voiceDirections(String query) {
        if(query.trim().isEmpty()) { fullPanel("Maps");return; }
        fullPanel("Maps");
        map.preview(query);
    }
    void endDirections() {
        if(map.clearRoute()) { message("ล้างเส้นในคู่จอแล้ว • การนำทางภายนอกหยุดใน Google Maps");return; }
        message("กดหยุดนำทางใน Google Maps");map.resumeTrip();
    }
    String musicName() {
        if (prefs.contains("musicProvider")) return prefs.getString("musicProvider","Spotify");
        return getPackageManager().getLaunchIntentForPackage(packageFor("Spotify"))==null &&
                getPackageManager().getLaunchIntentForPackage(packageFor("YouTube Music"))!=null?"YouTube Music":"Spotify";
    }
    View embeddedPanel(String name) { return null; }
    private void drawPanels() {
        clear("home");
        View embedded=embeddedPanel(full);
        if(embedded!=null) {
            content.setPadding(0,0,0,0);
            flex(content,embedded,1);
        } else if(full.isEmpty()) {
            dashboard.shortcuts();
            flex(content,dashboard.view,1);
        } else if(full.equals("split")) {
            flex(content,panel("เพลง"),1);
            add(content,new View(this),16,-1);
            flex(content,panel("Maps"),prefs.getBoolean("equalPanels",false)?1:2);
        } else {
            View widget=full.equals("เพลง")?widgets.fullView():null;
            flex(content,widget==null?panel(full):widget,1);
        }
        map.visible(resumed && map.view.getParent()!=null);
        map.tick();
    }
    private View panel(String name) {
        if(name.equals("Maps") && SessionAccess.navigating() && prefs.getBoolean("mapsBanner",false))
            return map.view;
        if(name.equals("Maps") || name.equals("เพลง")) {
            View widget=widgets.view(name);
            if(widget!=null) return widget;
        }
        if (name.equals("Maps")) return map.view;
        if (name.equals("เพลง")) return media.view;
        LinearLayout video = column();video.setBackground(bg(0xff1b202a));
        add(video,image(R.drawable.yt,"เปิด YouTube",v -> open("YouTube")),170,150);
        add(video,text("เปิด YouTube เมื่อจอดรถ",22,v -> open("YouTube")),-1,64);
        return video;
    }
    private void migrateDock() {
        if (prefs.getBoolean("dockV2",false)) return;
        String[] old={"Android Auto","CarPlay","Maps","VCM","กล้อง 360°","Spotify","YouTube"};
        SharedPreferences.Editor edit=prefs.edit();
        for (int i:new int[]{0,3}) {
            int previous=i==0?0:4;
            int id=prefs.getInt("dock"+previous,previous);
            if(id<0 || id>=old.length || id==1) continue;
            String component=prefs.getString("app."+old[id],"");
            if(component.isEmpty() && packageFor(old[id])!=null) {
                Intent app=getPackageManager().getLaunchIntentForPackage(packageFor(old[id]));
                if(app!=null && app.getComponent()!=null) component=app.getComponent().flattenToString();
            }
            if(!component.isEmpty()) edit.putString("shortcut"+i,component);
        }
        edit.putBoolean("dockV2",true).apply();
    }
    ComponentName shortcut(int i) {
        return ComponentName.unflattenFromString(prefs.getString("shortcut"+i,""));
    }
    String shortcutLabel(int i,ImageView icon) {
        ComponentName chosen=shortcut(i);
        if(chosen==null) return i<4?DOCK[i]:"เลือกแอป";
        try {
            PackageManager pm=getPackageManager();
            if(icon!=null) icon.setImageDrawable(pm.getActivityIcon(chosen));
            return pm.getActivityInfo(chosen,0).loadLabel(pm).toString();
        } catch(PackageManager.NameNotFoundException missing) { return "เลือกแอปใหม่"; }
    }
    private void drawDock() {
        dock.removeAllViews();
        add(dock,meter(false),230,102);
        for (int i=0;i<DOCK.length;i++) {
            if(i==3) {
                LinearLayout mic=column();
                ImageView symbol=image(R.drawable.voice,"พูดคำสั่ง",null);
                symbol.setBackground(bg(0xff14586a));
                add(mic,symbol,68,68);
                TextView status=voice.speech.label;
                if(status.getParent()!=null) ((ViewGroup)status.getParent()).removeView(status);
                add(mic,status,-1,30);
                mic.setOnClickListener(v->voice.listen());
                mic.setOnLongClickListener(v->{voice.type();return true;});
                flex(dock,mic,1);
            }
            int id=i;
            LinearLayout pair = column();
            ImageView icon=image(ICONS[id],DOCK[id],null);
            String label=shortcutLabel(id,icon);
            icon.setContentDescription(label);
            add(pair,icon,70,70);
            add(pair,centered(label,17,null),-1,28);
            pair.setOnClickListener(v -> {
                ComponentName chosen=shortcut(id);
                if(chosen!=null) {
                    if(!launch(Intent.makeMainActivity(chosen))) mapShortcut(id,false);
                } else if(id==1) home();
                else if(id==2) drawer();
                else mapShortcut(id,false);
            });
            pair.setOnLongClickListener(v -> { mapShortcut(id,false);return true; });
            flex(dock,pair,1);
        }
        add(dock,meter(true),230,102);levels();
    }
    private LinearLayout meter(boolean sound) {
        LinearLayout group = row();group.setBackground(bg(0xff202832));
        LinearLayout center = column();
        TextView label = centered("",18,null);
        if (sound) volume=label;else light=label;
        add(center,image(sound?R.drawable.sound:R.drawable.sun,sound?"เสียง":"แสง",null),52,52);
        add(center,label,-1,32);
        for (int step : new int[]{-1,1}) {
            TextView key = centered(step<0?"−":"+",36,v -> change(sound,step*(sound?1:10),true));
            key.setContentDescription((step<0?"ลด":"เพิ่ม")+(sound?"เสียง":"ความสว่าง"));
            flex(group,key,1);
            if (step<0) add(group,center,68,-1);
        }
        return group;
    }
    private int brightness() {
        int raw=Settings.System.getInt(getContentResolver(),Settings.System.SCREEN_BRIGHTNESS,-1);
        return raw<0 || raw>255 ? -1 : Math.round(raw*100f/255);
    }
    private boolean automaticLight() {
        return Settings.System.getInt(getContentResolver(),Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)==Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC;
    }
    private void requestLightAccess() {
        Intent permission=new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,Uri.parse("package:"+getPackageName()));
        if(!launch(permission) && !launch(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS)))
            system(Settings.ACTION_DISPLAY_SETTINGS);
    }
    private boolean writeDisplaySetting(String setting,int value) {
        try {
            if(Settings.System.canWrite(this) && Settings.System.putInt(getContentResolver(),setting,value))
                return true;
        } catch(SecurityException | IllegalArgumentException denied) {
            // Some head units reserve backlight control for their own Settings app.
        }
        message("ระบบไม่อนุญาตให้ปรับแสง • ลองใช้เมนูจอภาพของรถ");
        return false;
    }
    private void lightOptions() {
        if(lightPrompt) return;
        boolean allowed=Settings.System.canWrite(this);
        if(allowed && (brightness()<0 || !automaticLight())) {
            system(Settings.ACTION_DISPLAY_SETTINGS);
            return;
        }
        lightPrompt=true;
        new AlertDialog.Builder(this)
            .setTitle(allowed?"เปิดความสว่างอัตโนมัติอยู่":"สิทธิ์ปรับความสว่างระบบ")
            .setMessage(allowed?"เปลี่ยนเป็นปรับแสงเองทั้งเครื่องหรือไม่? เปิดอัตโนมัติกลับได้ที่เมนูจอภาพ":
                    "อนุญาตให้ Minimal CarPlay แก้ไขการตั้งค่าระบบ แล้วกลับมาปรับแสงอีกครั้ง ค่าจะมีผลกับแอปอื่นด้วย")
            .setPositiveButton(allowed?"ปรับเอง":"เปิดหน้าสิทธิ์",(d,i)->{
                if(allowed) {
                    writeDisplaySetting(Settings.System.SCREEN_BRIGHTNESS_MODE,Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
                    levels();
                } else requestLightAccess();
            })
            .setNeutralButton("จอภาพระบบ",(d,i)->system(Settings.ACTION_DISPLAY_SETTINGS))
            .setNegativeButton("ยกเลิก",null)
            .setOnDismissListener(d->lightPrompt=false).show();
    }
    private void setBrightness(int value,boolean relative) {
        int current=brightness();
        if(!Settings.System.canWrite(this) || automaticLight() || current<0) {
            lightOptions();
            return;
        }
        int target=Math.min(100,Math.max(5,relative?current+value:value));
        if(relative && value<0 && target>=current) return;
        writeDisplaySetting(Settings.System.SCREEN_BRIGHTNESS,Math.round(target*255f/100));
    }
    private void levels() {
        int sound=audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        int percent=brightness();
        String level=percent<0?"—":percent+"%";
        volume.setText(String.valueOf(sound));
        light.setText(level);
        if(volumeSlider==null) return;
        int max=audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        boolean fixed=audio.isVolumeFixed(),allowed=Settings.System.canWrite(this),auto=automaticLight();
        volumeTitle.setText("เสียงสื่อ Android   "+sound+" / "+max+(fixed?"  •  รถควบคุมระดับเสียง":""));
        lightTitle.setText("ความสว่างระบบ   "+level+(auto?"  •  อัตโนมัติ":""));
        volumeSlider.setEnabled(!fixed);
        lightSlider.setEnabled(allowed && !auto && percent>=0);
        if(!volumeSlider.isPressed()) {
            volumeSlider.setMax(max);
            if(Build.VERSION.SDK_INT>=28) volumeSlider.setMin(audio.getStreamMinVolume(AudioManager.STREAM_MUSIC));
            volumeSlider.setProgress(sound);
        }
        if(!lightSlider.isPressed()) lightSlider.setProgress(Math.max(0,percent));
        lightAccess.setText(!allowed?"อนุญาตให้ปรับแสงระบบ":percent<0?"เปิดการตั้งค่าจอภาพของรถ":
                auto?"เปลี่ยนเป็นปรับแสงเอง":"ซิงก์แสงระบบแล้ว  •  ตั้งค่าจอภาพ ↗");
    }
    void change(boolean sound,int value,boolean relative) {
        int stream = AudioManager.STREAM_MUSIC;
        if (sound) {
            int target = value + (relative ? audio.getStreamVolume(stream) : 0);
            try {
                audio.setStreamVolume(stream,Math.max(0,Math.min(audio.getStreamMaxVolume(stream),target)),0);
                if (audio.isVolumeFixed()) message("เครื่องใช้ตัวควบคุมเสียงของรถ");
            } catch (SecurityException denied) { message("ระบบไม่อนุญาตให้ปรับเสียง"); }
        } else setBrightness(value,relative);
        levels();
    }

    private List<ResolveInfo> installed() {
        Intent query = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> list = new ArrayList<>(getPackageManager().queryIntentActivities(query,0));
        list.removeIf(info -> info.activityInfo.packageName.equals(getPackageName()));
        Collections.sort(list,new ResolveInfo.DisplayNameComparator(getPackageManager()));
        return list;
    }
    private ComponentName component(ResolveInfo info) {
        return new ComponentName(info.activityInfo.packageName,info.activityInfo.name);
    }
    void chooseAudioSource() {
        List<ResolveInfo> apps=installed();
        if(apps.isEmpty()) { message("ไม่พบแอปที่เปิดได้");return; }
        String[] names=new String[apps.size()];
        for(int i=0;i<apps.size();i++) names[i]=apps.get(i).loadLabel(getPackageManager()).toString()+" ↗";
        choose("เปิดแอปเสียงเดิมของรถ • เลือกจากทุกแอป",names,i->{
            if(!external(Intent.makeMainActivity(component(apps.get(i))))) message("เปิดแอปไม่ได้");
        });
    }
    void mapShortcut(int slot, boolean inSettings) {
        List<ResolveInfo> list = installed();
        String[] labels = new String[list.size()+1];
        labels[0]=slot<4?"คืนค่าเดิม • "+DOCK[slot]:"ล้างทางลัด";
        for (int i=0;i<list.size();i++) labels[i+1]=list.get(i).loadLabel(getPackageManager()).toString();
        ArrayAdapter<String> adapter=new ArrayAdapter<String>(this,android.R.layout.select_dialog_item,labels) {
            @Override public View getView(int position, View recycled, ViewGroup parent) {
                TextView row=(TextView)super.getView(position,recycled,parent);
                Drawable icon=position==0?getDrawable(slot<4?ICONS[slot]:R.drawable.grid):list.get(position-1).loadIcon(getPackageManager());
                icon.setBounds(0,0,p(42),p(42));
                row.setCompoundDrawables(icon,null,null,null);row.setCompoundDrawablePadding(p(18));
                return row;
            }
        };
        new AlertDialog.Builder(this).setTitle("เลือกแอป • ช่อง "+(slot%4+1)).setAdapter(adapter,(d,i)->{
            String key="shortcut"+slot;
            if(i==0) prefs.edit().remove(key).apply();
            else prefs.edit().putString(key,component(list.get(i-1)).flattenToString()).apply();
            if(slot<4) drawDock();else dashboard.shortcuts();
            if(inSettings) settings(slot<4?1:0);
            message("บันทึกแล้ว • "+shortcutLabel(slot,null));
        }).setNegativeButton("ยกเลิก",null).show();
    }
    String packageFor(String name) {
        switch(name) {
            case "Spotify":return "com.spotify.music";
            case "YouTube Music":return "com.google.android.apps.youtube.music";
            case "Maps":case "Google Maps":return "com.google.android.apps.maps";
            case "YouTube":return "com.google.android.youtube";
            default:return null;
        }
    }
    void open(String name) {
        if(name.equals("กล้อง 360°")) {
            ComponentName camera=shortcut(3);
            if(camera==null || !launch(Intent.makeMainActivity(camera))) mapShortcut(3,false);
            return;
        }
        String pkg=packageFor(name);
        if(pkg==null) return;
        Intent app=getPackageManager().getLaunchIntentForPackage(pkg);
        if(app!=null && external(app)) return;
        String web=pkg.endsWith(".maps")?"https://www.google.com/maps/":name.equals("Spotify")?
                "https://open.spotify.com/":name.equals("YouTube Music")?"https://music.youtube.com/":"https://www.youtube.com/";
        choose("เปิด "+name+" ไม่ได้",new String[]{"เปิดเว็บไซต์","ติดตั้งจาก Play Store","เลือกแอปอื่น"},i -> {
            if(i==0) url(web);
            else if(i==1) url("https://play.google.com/store/apps/details?id="+pkg);
            else drawer();
        });
    }
    void drawer() {
        clear("apps");
        LinearLayout body=column(), shortcuts=row();
        flex(content,body,1);
        TextView mediaButton=button("สื่อ",v->fullPanel("เพลง"));
        mediaButton.setOnLongClickListener(v->{widgets.chooseFull();return true;});
        flex(shortcuts,mediaButton,1);
        add(shortcuts,new View(this),14,-1);
        flex(shortcuts,button("คู่จอ",v->fullPanel("split")),1);
        add(body,shortcuts,-1,64);
        add(body,new View(this),-1,14);
        GridView grid = new GridView(this);
        grid.setNumColumns(5); grid.setHorizontalSpacing(p(14));grid.setVerticalSpacing(p(14));
        List<ResolveInfo> list = installed();
        grid.setAdapter(new BaseAdapter() {
            public int getCount(){return list.size();}
            public ResolveInfo getItem(int i){return list.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View recycled,ViewGroup parent) {
                LinearLayout cell = (LinearLayout)recycled;
                if (cell == null) {
                    cell=column();cell.setBackground(bg(0xff202833));
                    cell.setLayoutParams(new AbsListView.LayoutParams(-1,p(166)));
                    add(cell,new ImageView(HomeActivity.this),78,78);
                    add(cell,centered("",18,null),-1,48);
                }
                ((ImageView)cell.getChildAt(0)).setImageDrawable(getItem(i).loadIcon(getPackageManager()));
                ((TextView)cell.getChildAt(1)).setText(getItem(i).loadLabel(getPackageManager()));
                return cell;
            }
        });
        grid.setOnItemClickListener((parent,cell,i,id) -> {
            if (!launch(Intent.makeMainActivity(component(list.get(i))))) message("เปิดแอปไม่ได้");
        });
        grid.setOnItemLongClickListener((parent,cell,i,id)->{
            new AlertDialog.Builder(this).setTitle("เปิดแอปจริงนอก Launcher?")
                .setPositiveButton("เปิดเต็มจอ ↗",(d,which)->{
                    if(!external(Intent.makeMainActivity(component(list.get(i))))) message("เปิดแอปไม่ได้");
                }).setNegativeButton("ยกเลิก",null).show();
            return true;
        });
        flex(body,grid,1);
    }

    void choose(String title,String[] labels,Consumer<Integer> selected) {
        new AlertDialog.Builder(this).setTitle(title).setItems(labels,(d,i)->selected.accept(i))
                .setNegativeButton("ยกเลิก",null).show();
    }
    private void option(LinearLayout body,String name,View.OnClickListener click) {
        add(body,button(name,click),-1,68);add(body,new View(this),-1,12);
    }
    void updateWakeLabel() {
        if(wakeLabel!=null) wakeLabel.setText("เรียก “เฮ้ ปาเจโร่”  •  "+(voice.speech.wake()?"เปิด":"ปิด")
                +"  •  "+voice.speech.status());
    }
    void settings(int tab) {
        if(tab!=3) advancedVoice=false;
        clear("settings");
        LinearLayout tabs = column();
        tabs.setBackground(bg(0xff1a212c));tabs.setPadding(p(14),p(16),p(14),p(16));
        for (int i=0;i<TABS.length;i++) {
            int index=i;
            TextView t = centered(TABS[i],22,v -> settings(index));
            if (i==tab) t.setBackground(bg(0xff245272));
            flex(tabs,t,1);
        }
        add(content,tabs,300,-1);add(content,new View(this),22,-1);
        ScrollView scroll = new ScrollView(this);
        LinearLayout body=column();scroll.addView(body);
        flex(content,scroll,1);
        add(body,text("ตั้งค่า   /   "+TABS[tab],26,null),-1,76);
        if (tab==0) {
            option(body,"Maintenance  •  บันทึกและเตือนซ่อมบำรุง",v->maintenance.openList());
            option(body,"ภาพพื้นหลังหน้าแรก",v->dashboard.wallpaperMenu());
            option(body,"หน้าสื่อ • เพลงหรือวิดเจ็ตเต็มพื้นที่",v->widgets.chooseFull());
            for(int i=4;i<8;i++) {
                int slot=i;
                option(body,"ทางลัดหน้าแรก  "+(i-3)+"     "+shortcutLabel(i,null),v->mapShortcut(slot,true));
            }
            option(body,"แอปเพลง     "+musicName(),v->choose("แอปเพลง",new String[]{"YouTube Music","Spotify"},i->{
                prefs.edit().putString("musicProvider",i==0?"YouTube Music":"Spotify").apply();
                media.refreshSource();settings(0);
            }));
            option(body,"แผงเพลง / วิดเจ็ต",v->widgets.choose("เพลง"));
            option(body,"Google Maps / วิดเจ็ต",v->widgets.choose("Maps"));
            boolean equal=prefs.getBoolean("equalPanels",false);
            option(body,"คู่จอ • เพลง / Google Maps     "+(equal?"1 : 1":"1 : 2"),v->{
                prefs.edit().putBoolean("equalPanels",!equal).apply();settings(0);
            });
        } else if (tab==1) {
            for (int i=0;i<DOCK.length;i++) {
                int slot=i;
                option(body,"ช่อง "+(i+1)+"     "+shortcutLabel(i,null),v -> mapShortcut(slot,true));
            }
            add(body,text("กดค้างที่ปุ่มลัดด้านล่างเพื่อเปลี่ยนแอปหรือคืนค่าเดิม",19,null),-1,60);
        } else if (tab==2) {
            for (boolean sound : new boolean[]{true,false}) {
                TextView title=text("",21,null);
                add(body,title,-1,54);
                SeekBar slider=new SeekBar(this);
                if(sound) { volumeSlider=slider;volumeTitle=title; }
                else { lightSlider=slider;lightTitle=title;slider.setMax(100); }
                slider.setContentDescription(sound?"เสียงสื่อ Android":"ความสว่างระบบ");
                slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                    public void onProgressChanged(SeekBar bar,int value,boolean user) { if (user) change(sound,value,false); }
                    public void onStartTrackingTouch(SeekBar bar) {}
                    public void onStopTrackingTouch(SeekBar bar) { handler.post(HomeActivity.this::levels); }
                });
                add(body,slider,-1,70);
            }
            lightAccess=button("",v -> lightOptions());
            add(body,lightAccess,-1,68);
            add(body,new View(this),-1,12);
            LinearLayout actions=row();
            flex(actions,button("เสียงระบบ ↗",v -> system(Settings.ACTION_SOUND_SETTINGS)),1);
            add(actions,new View(this),12,-1);
            flex(actions,button("จอภาพระบบ ↗",v -> system(Settings.ACTION_DISPLAY_SETTINGS)),1);
            add(body,actions,-1,64);
            levels();
        } else if (tab==3) {
            wakeLabel=button("",v->voice.speech.toggle());
            updateWakeLabel();add(body,wakeLabel,-1,64);
            add(body,new View(this),-1,10);
            add(body,text("เรียก “เฮ้ ปาเจโร่”  →  รอเสียงติ๊ก  →  พูด “เพลงถัดไป”",20,null),-1,54);
            option(body,voice.speech.trained()?"สอนเสียงใหม่  •  รอคำปลุกในเครื่อง":"สอนเสียง 3 ครั้ง  •  ฟังต่อเนื่องในเครื่อง (ทดลอง)",v->voice.speech.train());
            option(body,"ลองสั่งด้วยเสียง",v->voice.listen());
            option(body,advancedVoice?"ซ่อนตัวเลือกเพิ่มเติม":"ตัวเลือกเพิ่มเติม  •  Gemini และสิทธิ์",v->{
                advancedVoice=!advancedVoice;settings(3);
            });
            if(!advancedVoice) return;
            if(voice.speech.trained()) option(body,"ลบรูปแบบเสียงและปิดการฟัง",v->new AlertDialog.Builder(this)
                .setTitle("ลบรูปแบบเสียงที่สอนไว้?").setPositiveButton("ลบ",(d,i)->voice.speech.forget())
                .setNegativeButton("ยกเลิก",null).show());
            add(body,text(voice.services(),18,null),-1,44);
            option(body,"บริการรับเสียง  •  "+(prefs.getBoolean("systemSpeech",false)?"Android เริ่มต้น":"อัตโนมัติ (ในเครื่องก่อน)"),v->{
                voice.speech.switchEngine();settings(3);
            });
            option(body,"ตรวจสิทธิ์ไมโครโฟนของแอป ↗",v->launch(
                    new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName()))));
            option(body,"Gemini API   •   "+voice.keyStatus(),v -> voice.configure(() -> settings(3)));
            TextView result=text(voice.status(),19,null);
            result.setSingleLine(false);
            result.setMaxLines(2);
            result.setTextColor(0xffa7deff);
            add(body,result,-1,64);
            option(body,"ทดสอบการเชื่อมต่อ   •   "+Gemini.MODEL,v -> voice.test(result));
            add(body,text("ส่งคำทดสอบไป Google เมื่อกด • ใช้โควตา API",17,null),-1,42);
            option(body,"พิมพ์คำสั่ง",v->voice.type());
            option(body,"นำเข้า Gemini API Key จากไฟล์",v -> voice.pickKey());
            add(body,text("ลองพูด “นำทางไปสยาม” หรือ “เปิดเพลง Bodyslam”",20,null),-1,70);
            add(body,text("บริการรู้จำเสียงอาจประมวลผลออนไลน์",18,null),-1,56);
        } else if(tab==4) {
            option(body,"เปิดเครื่องเล่น SPD  •  เลือกเพลง BT ↗",v->media.spd.open());
            option(body,"ตรวจสอบระบบ SPD Bluetooth / ส่งออกรายงาน",v -> media.diagnostics());
            option(body,"เปิดแอปเสียงเดิมของรถ ↗",v -> chooseAudioSource());
            boolean auto=prefs.getBoolean(AUTO_BT,false) && btAllowed();
            option(body,"เล่นเพลง Bluetooth ต่ออัตโนมัติ   •   "+(auto?"เปิด":"ปิด"),v->{
                if(auto) autoMusic(false);
                else new AlertDialog.Builder(this).setTitle("เล่นเพลงจากมือถืออัตโนมัติ")
                    .setMessage("เมื่อเปิด Launcher หรือเชื่อมต่อเสียง Bluetooth ขณะอยู่หน้า Launcher จะลองเล่นต่อหนึ่งครั้งถ้าเครื่องส่งเซสชัน Bluetooth ที่พักอยู่ ต้องอนุญาตข้อมูลเพลง ไม่ต้องใช้ Wi-Fi หรือ CarPlay")
                    .setPositiveButton("เปิด",(d,i)->autoMusic(true)).setNegativeButton("ยกเลิก",null).show();
            });
            boolean mapsBanner=prefs.getBoolean("mapsBanner",false);
            option(body,"คำแนะนำจากการแจ้งเตือน Google Maps   •   "+(mapsBanner?"เปิด":"ปิด"),v->{
                prefs.edit().putBoolean("mapsBanner",!mapsBanner).apply();
                SessionAccess.refresh();
                settings(4);
                if(!mapsBanner) new AlertDialog.Builder(this).setTitle("แสดงคำเลี้ยวจาก Google Maps")
                    .setMessage("ใช้สิทธิ์อ่านการแจ้งเตือนของระบบ แสดงข้อมูลเพลงและคำเลี้ยว Google Maps ในหน่วยความจำ ไม่บันทึกหรือส่งต่อ เริ่มนำทางใน Google Maps แล้วกลับหน้า Home")
                    .setPositiveButton("จัดการสิทธิ์",(d,i)->notificationAccess())
                    .setNegativeButton("ปิดหน้าต่าง",null).show();
            });
            option(body,"Wi-Fi  •  เลือกเครือข่าย",v -> connections(true));
            option(body,"Bluetooth  •  จับคู่อุปกรณ์",v -> connections(false));
            option(body,"ตั้งเป็นแอปหน้าหลัก",v -> {
                if (Build.VERSION.SDK_INT>=29) {
                    RoleManager roles=getSystemService(RoleManager.class);
                    if (roles!=null && roles.isRoleAvailable(RoleManager.ROLE_HOME) &&
                            !roles.isRoleHeld(RoleManager.ROLE_HOME)) {
                        startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_HOME),20);return;
                    }
                }
                system(Settings.ACTION_HOME_SETTINGS);
            });
            option(body,"เปลี่ยน Launcher เริ่มต้น",v -> system(Settings.ACTION_HOME_SETTINGS));
            option(body,"อนุญาตข้อมูลเพลง (สิทธิ์อ่านการแจ้งเตือน)",v -> notificationAccess());
            option(body,"ตำแหน่ง GPS",v -> system(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
            option(body,"การตั้งค่า Android",v -> system(Settings.ACTION_SETTINGS));
        } else if(tab==6) {
            Intent probe=new Intent().setClassName(this,getPackageName()+".MapsProbeActivity");
            if(getPackageManager().resolveActivity(probe,0)!=null)
                option(body,"ทดสอบ Google Maps SDK จริง • รุ่นส่วนตัว",v->launch(probe));
            quotaTrial.show(body);
        } else {
            add(body,text("Minimal CarPlay   •   v"+updates.version,24,null),-1,74);
            if(updates.hasMapsBundle)
                option(body,"ติดตั้ง Google Maps สด • ปลดล็อก",v->updates.unlockMaps());
            if(MapPanel.LIVE) option(body,"Google Maps สด • เปิดคู่จอ",v->fullPanel("split"));
            option(body,"ตรวจสอบเวอร์ชันใหม่",v -> updates.check());
            option(body,"ดู GitHub Releases",v -> url(Updates.RELEASES));
            add(body,text("อัปเดตเมื่อจอดรถเท่านั้น • Android จะขอให้ยืนยันก่อนติดตั้ง",18,null),-1,62);
        }
    }
}
