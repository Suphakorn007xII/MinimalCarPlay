package th.tq.car;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.media.AudioManager;
import android.media.browse.MediaBrowser;
import android.media.session.MediaController;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.service.media.MediaBrowserService;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

/** Only the four known audio packages and the standard Android media browser API. */
final class SpdAudio {
    static final int SAVE=917;
    static final String MUSIC="com.spd.spdmedia";
    private static final String[] PACKAGES={MUSIC,"com.spd.bt","com.spd.bluetooth","com.android.bluetooth"};
    private final HomeActivity a;
    private final Handler handler=new Handler();
    private final ArrayList<ComponentName> services=new ArrayList<>();
    private MediaBrowser browser;
    MediaController controller;
    private TextView details;
    private String status="ยังไม่ได้เชื่อมต่อ", export;
    private final Runnable timeout=()->failed("บริการไม่ตอบกลับ");

    SpdAudio(HomeActivity host) { a=host; }

    void open() {
        try {
            a.startActivity(Intent.makeMainActivity(new ComponentName(MUSIC,MUSIC+".MusicActivity")));
        } catch(ActivityNotFoundException | SecurityException unavailable) {
            a.message("เปิด SPD โดยตรงไม่ได้ • เลือกแอปเสียงเดิมของรถ");
            a.chooseAudioSource();
        }
    }

    private String report() {
        services.clear();
        PackageManager pm=a.getPackageManager();
        StringBuilder out=new StringBuilder(a.media.statusReport());
        out.append("\nAndroid API: ").append(Build.VERSION.SDK_INT)
            .append(" • เสียงสื่อ Android: ").append(a.getSystemService(AudioManager.class).isMusicActive()?"ทำงาน":"ไม่พบ")
            .append("\nMediaBrowser: ").append(status);
        for(String pkg:PACKAGES) {
            out.append("\n\n").append(pkg);
            try {
                PackageInfo info=pm.getPackageInfo(pkg,PackageManager.GET_ACTIVITIES);
                out.append(" • ").append(info.versionName);
                if(info.activities!=null) for(ActivityInfo item:info.activities) {
                    if(item.enabled && item.exported) out.append("\n  Activity: ").append(item.name);
                }
                Intent query=new Intent(MediaBrowserService.SERVICE_INTERFACE).setPackage(pkg);
                for(ResolveInfo result:pm.queryIntentServices(query,0)) {
                    ServiceInfo service=result.serviceInfo;
                    if(service==null || !service.enabled || !service.exported || !pkg.equals(service.packageName)) continue;
                    boolean allowed=service.permission==null ||
                            a.checkSelfPermission(service.permission)==PackageManager.PERMISSION_GRANTED;
                    out.append("\n  MediaBrowser: ").append(service.name);
                    if(allowed) services.add(new ComponentName(pkg,service.name));
                    else out.append(" • จำกัดสิทธิ์");
                }
            } catch(PackageManager.NameNotFoundException | SecurityException missing) {
                out.append(" • ไม่พบหรือมองไม่เห็น");
            }
        }
        return out.append("\n\nบริการสื่อที่ขอเชื่อมต่อได้: ").append(services.size()).toString();
    }

    void show() {
        LinearLayout body=a.column();
        body.setPadding(a.p(22),0,a.p(22),0);
        TextView text=a.text(report(),19,null);
        details=text;
        text.setSingleLine(false);text.setEllipsize(null);text.setTextIsSelectable(true);
        ScrollView scroll=new ScrollView(a);
        scroll.addView(text);
        a.add(body,scroll,-1,290);
        LinearLayout actions=a.row();
        a.flex(actions,a.button("เปิด SPD ↗",v->open()),1);
        a.flex(actions,a.button("ลองเชื่อมสื่อ",v->connectMenu()),1);
        a.flex(actions,a.button("สิทธิ์เพลง",v->a.notificationAccess()),1);
        a.add(body,actions,-1,64);
        AlertDialog dialog=new AlertDialog.Builder(a).setTitle("SPD Bluetooth • เลือกเพลง BT แล้วกลับด้วย Home")
            .setView(body).setPositiveButton("ตรวจอีกครั้ง",null)
            .setNeutralButton("บันทึกรายงาน",null).setNegativeButton("ปิด",null).create();
        dialog.setOnDismissListener(d->{if(details==text) details=null;});
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->refresh());
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{
            refresh();
            export=text.getText().toString();
            Intent create=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("text/plain").putExtra(Intent.EXTRA_TITLE,"TQ9-SPD.txt");
            try { a.startActivityForResult(create,SAVE); }
            catch(ActivityNotFoundException | SecurityException missing) { a.message("ไม่มีตัวเลือกบันทึกไฟล์ • ถ่ายภาพรายงานแทน"); }
        });
    }

    void save(Uri uri) {
        if(export==null) { a.message("กรุณาตรวจและบันทึกใหม่");return; }
        String snapshot=export;
        export=null;
        new Thread(()->{
            try(OutputStream stream=a.getContentResolver().openOutputStream(uri,"wt")) {
                if(stream==null) throw new IOException();
                stream.write(snapshot.getBytes(StandardCharsets.UTF_8));
            } catch(IOException | RuntimeException error) {
                handler.post(()->a.message("บันทึกไม่ได้ • ลองเลือกพื้นที่อื่น"));return;
            }
            handler.post(()->a.message("บันทึกรายงานแล้ว"));
        },"spd-report").start();
    }

    private void refresh() {
        if(details!=null) details.setText(report());
        else a.media.poll();
    }

    private void connectMenu() {
        refresh();
        if(services.isEmpty()) { a.message("ไม่พบ MediaBrowser ที่อนุญาต • ใช้เปิด SPD แล้วเลือกเพลง BT");return; }
        ArrayList<ComponentName> options=new ArrayList<>(services);
        String[] labels=new String[options.size()+1];
        for(int i=0;i<options.size();i++) labels[i]=options.get(i).flattenToShortString();
        labels[options.size()]="ตัดการเชื่อมต่อ";
        a.choose("ทดสอบบริการสื่อขณะอยู่ใน Launcher",labels,i->{
            disconnect();
            if(i==options.size()) refresh();
            else connect(options.get(i));
        });
    }

    private void connect(ComponentName component) {
        status="กำลังเชื่อมต่อ "+component.getPackageName();
        MediaBrowser.ConnectionCallback callback=new MediaBrowser.ConnectionCallback() {
            @Override public void onConnected() {
                handler.removeCallbacks(timeout);
                try {
                    controller=new MediaController(a,browser.getSessionToken());
                    status="เชื่อมต่อแล้ว • "+controller.getPackageName();
                } catch(RuntimeException invalid) { failed("ไม่มีเซสชันที่ใช้งานได้");return; }
                refresh();
            }
            @Override public void onConnectionFailed() { failed("บริการไม่รับการเชื่อมต่อ"); }
            @Override public void onConnectionSuspended() { failed("บริการหยุดเชื่อมต่อ"); }
        };
        try {
            browser=new MediaBrowser(a,component,callback,null);
            handler.postDelayed(timeout,6000);
            browser.connect();
        } catch(RuntimeException unavailable) { failed("บริการไม่พร้อม");return; }
        refresh();
    }

    private void failed(String reason) {
        disconnect();status=reason;refresh();
    }

    void disconnect() {
        handler.removeCallbacks(timeout);
        if(browser==null) return;
        browser.disconnect();browser=null;controller=null;status="ตัดการเชื่อมต่อแล้ว";
    }
}
