package th.tq.car;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.role.RoleManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

public final class HomeActivity extends Activity {
    static final String[] APPS = {"Android Auto","CarPlay","Maps","VCM","กล้อง 360°","Spotify","YouTube","Home","Apps"};
    private static final int[] ICONS = {R.drawable.auto, R.drawable.carplay, R.drawable.maps,
            R.drawable.vcm, R.drawable.camera, R.drawable.spotify, R.drawable.yt, R.drawable.home, R.drawable.grid};
    private static final int[] DEFAULTS = {0,1,7,8,4};
    private static final String[] PANELS = {"เพลง","Maps","YouTube"};
    private static final String[] TABS = {"หน้าจอหลัก","เมนูลัด","เสียงและแสง","ผู้ช่วยเสียง","ระบบรถ"};
    private final Handler handler = new Handler();
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (media.view.isShown()) media.progress();
            levels();
            handler.postDelayed(this, 1000);
        }
    };
    private float scale;
    private LinearLayout content, dock;
    private TextView volume, light;
    private AudioManager audio;
    private MapPanel map;
    MediaPanel media;
    SharedPreferences prefs;
    private Voice voice;
    private boolean resumed;
    private String full = "", page = "";
    private Toast toast;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("launcher", MODE_PRIVATE);
        audio = getSystemService(AudioManager.class);
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        scale = Math.min(dm.widthPixels / 1280f, dm.heightPixels / 800f);
        getWindow().setStatusBarColor(0xff10141b);
        getWindow().setNavigationBarColor(0xff10141b);
        immersive();
        LinearLayout root = column();
        root.setBackgroundColor(0xff10141b);
        root.setPadding(p(18), 0, p(18), 0);
        LinearLayout bar = row();
        TextClock clock = new TextClock(this);
        clock.setFormat12Hour("HH:mm");clock.setFormat24Hour("HH:mm");
        clock.setTextSize(TypedValue.COMPLEX_UNIT_PX, p(30));
        clock.setGravity(Gravity.CENTER_VERTICAL);
        flex(bar, clock, 1);
        voice = new Voice(this);
        LinearLayout assistant = row();
        assistant.setBackground(bg(0xff213548));
        add(assistant, image(R.drawable.voice,"พูดคำสั่ง",v -> voice.listen()),60,56);
        add(assistant, text("สั่งงานด้วยเสียง",19,v -> voice.listen()),164,56);
        add(assistant, text("⌨",28,v -> voice.type()),62,56);
        add(bar, assistant,286,56);
        LinearLayout right = row();
        right.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        add(right, text("⚙  ตั้งค่า",22,v -> settings(0)),140,60);
        flex(bar,right,1);
        flex(root,bar,9);
        content = row();
        flex(root,content,71);
        dock = row();
        flex(root,dock,20);
        media = new MediaPanel(this);
        map = new MapPanel(this);
        setContentView(root);
        drawDock();
        if (prefs.contains("light")) brightness(prefs.getInt("light",100));
        home();
    }

    private void immersive() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN |
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }
    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) immersive();
    }
    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        media.start();
        map.visible(map.view.getParent() != null);
        handler.post(tick);
    }
    @Override protected void onPause() {
        resumed = false;
        handler.removeCallbacks(tick);
        map.visible(false);
        media.stop();
        super.onPause();
    }
    @Override protected void onDestroy() {
        map.destroy();
        super.onDestroy();
    }
    @Override protected void onNewIntent(Intent intent) { super.onNewIntent(intent); home(); }
    @Override public void onBackPressed() {
        if (!page.equals("home") || !full.isEmpty()) home();
        else if (!isTaskRoot() || !getIntent().hasCategory(Intent.CATEGORY_HOME)) moveTaskToBack(true);
    }
    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request,permissions,results);
        if (request == 8) map.startLocation();
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (request == 17 && result == RESULT_OK && data != null) {
            List<String> lines = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (lines != null && !lines.isEmpty()) voice.run(lines.get(0));
        }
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
        t.setGravity(Gravity.CENTER);t.setTextColor(0xfff3f7ff);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX,p(size));
        t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);t.setText(label);
        if (click != null) t.setOnClickListener(click);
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
        try { startActivity(intent);return true; }
        catch (android.content.ActivityNotFoundException | SecurityException ex) { return false; }
    }
    void system(String action) {
        if (!launch(new Intent(action))) message("เครื่องนี้ไม่รองรับเมนูนี้");
    }
    void url(String url) {
        if (!launch(new Intent(Intent.ACTION_VIEW,Uri.parse(url)))) message("ไม่พบแอปที่รองรับ");
    }
    private void clear(String name) {
        page = name;map.visible(false);content.removeAllViews();
    }
    void home() { full = ""; drawPanels(); }
    void fullPanel(String name) { full = name;drawPanels(); }
    void expand(String name) { fullPanel(full.equals(name) ? "" : name); }
    private String side(int i) { return prefs.getString("panel"+i,PANELS[i]); }
    private void drawPanels() {
        clear("home");
        if (!full.isEmpty()) flex(content,panel(full),1);
        else {
            boolean half = prefs.getBoolean("half",false);
            flex(content,panel(side(0)),half ? 1 : 2);
            add(content,new View(this),16,-1);
            flex(content,panel(side(1)),half ? 1 : 3);
        }
        map.visible(resumed && map.view.getParent() != null);
    }
    private View panel(String name) {
        if (name.equals("Maps")) return map.view;
        if (name.equals("เพลง")) return media.view;
        LinearLayout video = column();video.setBackground(bg(0xff1b202a));
        add(video,image(R.drawable.yt,"เปิด YouTube",v -> open("YouTube")),170,150);
        add(video,text("เปิด YouTube เมื่อจอดรถ",22,v -> open("YouTube")),-1,64);
        return video;
    }
    private int slot(int i) { return prefs.getInt("dock"+i,DEFAULTS[i]); }
    private void drawDock() {
        dock.removeAllViews();
        add(dock,meter(false),230,102);
        for (int i=0;i<5;i++) {
            int id=slot(i);
            LinearLayout pair = column();
            add(pair,image(ICONS[id],APPS[id],null),80,80);
            add(pair,text(APPS[id],17,null),-1,32);
            pair.setOnClickListener(v -> open(APPS[id]));
            flex(dock,pair,1);
        }
        add(dock,meter(true),230,102);levels();
    }
    private LinearLayout meter(boolean sound) {
        LinearLayout group = row();group.setBackground(bg(0xff202832));
        LinearLayout center = column();
        TextView label = text("",18,null);
        if (sound) volume=label;else light=label;
        add(center,image(sound?R.drawable.sound:R.drawable.sun,sound?"เสียง":"แสง",null),52,52);
        add(center,label,-1,32);
        for (int step : new int[]{-1,1}) {
            TextView key = text(step<0?"−":"+",36,v -> change(sound,step*(sound?1:10),true));
            key.setContentDescription((step<0?"ลด":"เพิ่ม")+(sound?"เสียง":"ความสว่าง"));
            flex(group,key,1);
            if (step<0) add(group,center,68,-1);
        }
        return group;
    }
    private int brightness() {
        return prefs.getInt("light",Math.round(Settings.System.getInt(getContentResolver(),
                Settings.System.SCREEN_BRIGHTNESS,255)*100f/255));
    }
    private void brightness(int level) {
        int value = Math.max(5,Math.min(100,level));
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = value/100f; getWindow().setAttributes(lp);
        prefs.edit().putInt("light",value).apply();
    }
    private void levels() {
        volume.setText(String.valueOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC)));
        light.setText(brightness()+"%");
    }
    void change(boolean sound,int value,boolean relative) {
        int stream = AudioManager.STREAM_MUSIC;
        if (sound) {
            int target = value + (relative ? audio.getStreamVolume(stream) : 0);
            try {
                audio.setStreamVolume(stream,Math.max(0,Math.min(audio.getStreamMaxVolume(stream),target)),0);
                if (audio.isVolumeFixed()) message("เครื่องใช้ตัวควบคุมเสียงของรถ");
            } catch (SecurityException denied) { message("ระบบไม่อนุญาตให้ปรับเสียง"); }
        } else brightness(value+(relative?brightness():0));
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
    private void bind(String name, boolean run) {
        List<ResolveInfo> list = installed();
        String[] labels = new String[list.size()];
        for (int i=0;i<labels.length;i++) labels[i]=list.get(i).loadLabel(getPackageManager()).toString();
        choose("เลือกแอปสำหรับ "+name,labels,i -> {
            prefs.edit().putString("app."+name,component(list.get(i)).flattenToString()).apply();
            if (run) open(name);else settings(1);
        });
    }
    void open(String name) {
        if (name.equals("Home")) { home();return; }
        if (name.equals("Apps")) { drawer();return; }
        ComponentName bound = ComponentName.unflattenFromString(prefs.getString("app."+name,""));
        if (bound != null && launch(Intent.makeMainActivity(bound))) return;
        String pkg = name.equals("Spotify")?"com.spotify.music":name.equals("Maps")?
                "com.google.android.apps.maps":name.equals("YouTube")?"com.google.android.youtube":null;
        if (pkg != null) {
            Intent app = getPackageManager().getLaunchIntentForPackage(pkg);
            if (app != null && launch(app)) return;
        }
        bind(name,true);
    }
    void drawer() {
        clear("apps");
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
                    add(cell,text("",18,null),-1,48);
                }
                ((ImageView)cell.getChildAt(0)).setImageDrawable(getItem(i).loadIcon(getPackageManager()));
                ((TextView)cell.getChildAt(1)).setText(getItem(i).loadLabel(getPackageManager()));
                return cell;
            }
        });
        grid.setOnItemClickListener((parent,cell,i,id) -> {
            if (!launch(Intent.makeMainActivity(component(list.get(i))))) message("เปิดแอปไม่ได้");
        });
        flex(content,grid,1);
    }

    void choose(String title,String[] labels,Consumer<Integer> selected) {
        new AlertDialog.Builder(this).setTitle(title).setItems(labels,(d,i)->selected.accept(i))
                .setNegativeButton("ยกเลิก",null).show();
    }
    private void option(LinearLayout body,String name,View.OnClickListener click) {
        add(body,button(name,click),-1,68);add(body,new View(this),-1,12);
    }
    private void settings(int tab) {
        clear("settings");
        LinearLayout tabs = column();
        tabs.setBackground(bg(0xff1a212c));tabs.setPadding(p(14),p(16),p(14),p(16));
        for (int i=0;i<TABS.length;i++) {
            int index=i;
            TextView t = text(TABS[i],22,v -> settings(index));
            if (i==tab) t.setBackground(bg(0xff245272));
            flex(tabs,t,1);
        }
        add(content,tabs,300,-1);add(content,new View(this),22,-1);
        ScrollView scroll = new ScrollView(this);
        LinearLayout body=column();scroll.addView(body);
        flex(content,scroll,1);
        add(body,text("ตั้งค่า   /   "+TABS[tab],26,null),-1,76);
        if (tab==0) {
            option(body,"สัดส่วนหน้าจอ     "+(prefs.getBoolean("half",false)?"50:50":"40:60"),
                    v -> choose("สัดส่วนหน้าจอ",new String[]{"40:60","50:50"},i -> {
                        prefs.edit().putBoolean("half",i==1).apply();settings(0);
                    }));
            for (int i=0;i<2;i++) {
                int slot=i;
                option(body,(i==0?"ซ้าย":"ขวา")+"     "+side(i),v -> choose("เลือกเนื้อหา",PANELS,n -> {
                    SharedPreferences.Editor edit=prefs.edit();
                    if (side(1-slot).equals(PANELS[n])) edit.putString("panel"+(1-slot),side(slot));
                    edit.putString("panel"+slot,PANELS[n]).apply();settings(0);
                }));
            }
            option(body,"สลับซ้าย / ขวา",v -> {
                prefs.edit().putString("panel0",side(1)).putString("panel1",side(0)).apply();settings(0);
            });
            option(body,"กลับ Home เพื่อดูผล",v -> home());
        } else if (tab==1) {
            String[] choices = java.util.Arrays.copyOf(APPS,7);
            for (int i : new int[]{0,1,4}) {
                option(body,"ช่อง "+(i+1)+"     "+APPS[slot(i)],v -> choose("เมนูลัด",choices,n -> {
                    SharedPreferences.Editor edit=prefs.edit();
                    for (int j=0;j<5;j++) if(slot(j)==n) edit.putInt("dock"+j,slot(i));
                    edit.putInt("dock"+i,n).apply();drawDock();settings(1);
                }));
            }
            option(body,"จับคู่แอปในเครื่องกับปุ่มลัด",v -> choose("เลือกปุ่ม",choices,i -> bind(choices[i],false)));
            add(body,text("Android Auto และ CarPlay จับคู่กับแอปรับสัญญาณเดิมของรถได้",17,null),-1,60);
        } else if (tab==2) {
            for (boolean sound : new boolean[]{true,false}) {
                add(body,text(sound?"เสียงสื่อ Android":"ความสว่างเฉพาะ Launcher",21,null),-1,54);
                SeekBar slider=new SeekBar(this);
                slider.setMax(sound?audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC):100);
                slider.setProgress(sound?audio.getStreamVolume(AudioManager.STREAM_MUSIC):brightness());
                slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                    public void onProgressChanged(SeekBar bar,int value,boolean user) { if (user) change(sound,value,false); }
                    public void onStartTrackingTouch(SeekBar bar) {}
                    public void onStopTrackingTouch(SeekBar bar) {}
                });
                add(body,slider,-1,70);
            }
            option(body,"ใช้ความสว่างตามระบบ",v -> {
                prefs.edit().remove("light").apply();
                WindowManager.LayoutParams lp=getWindow().getAttributes();
                lp.screenBrightness=-1;getWindow().setAttributes(lp);settings(2);
            });
        } else if (tab==3) {
            option(body,"พูดภาษาไทย",v -> voice.listen());
            option(body,"พิมพ์คำสั่ง",v -> voice.type());
            option(body,"Gemini API   •   "+(voice.enabled()?"ตั้งคีย์แล้ว":"ไม่ได้ตั้งค่า"),v -> voice.configure(() -> settings(3)));
            add(body,text("ลองพูด “นำทางไปสยาม” หรือ “เปิดเพลง Bodyslam”",20,null),-1,70);
            add(body,text("บริการรู้จำเสียงอาจประมวลผลออนไลน์",18,null),-1,56);
        } else {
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
            option(body,"อนุญาตข้อมูลเพลง (สิทธิ์อ่านการแจ้งเตือน)",v -> system(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
            option(body,"ตำแหน่ง GPS",v -> system(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
            option(body,"การตั้งค่า Android",v -> system(Settings.ACTION_SETTINGS));
            option(body,"osmdroid 6.1.20 • Apache License 2.0",v -> url("https://www.apache.org/licenses/LICENSE-2.0"));
        }
    }
}
