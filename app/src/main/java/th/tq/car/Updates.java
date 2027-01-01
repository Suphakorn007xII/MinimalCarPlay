package th.tq.car;

import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONArray;

final class Updates {
    static final int PERMISSION=32;
    static final String RELEASES=Release.PAGE;
    private final HomeActivity a;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final PackageInfo local;
    final String version;
    private boolean busy;
    private Release pending;

    Updates(HomeActivity activity) {
        a=activity;
        try {
            local=a.getPackageManager().getPackageInfo(a.getPackageName(),PackageManager.GET_SIGNATURES);
            version=local.versionName;
        } catch(PackageManager.NameNotFoundException impossible) { throw new IllegalStateException(impossible); }
    }

    void close() { worker.shutdownNow(); }

    private HttpsURLConnection connect(String url) throws IOException {
        HttpsURLConnection http=(HttpsURLConnection)new URL(url).openConnection();
        http.setRequestProperty("User-Agent","MinimalCarPlay/"+version);
        http.setConnectTimeout(10000);
        http.setReadTimeout(20000);
        http.setUseCaches(false);
        return http;
    }

    private void finish(Runnable done) {
        a.runOnUiThread(()->{
            busy=false;
            if(!a.isDestroyed() && !a.isFinishing()) done.run();
        });
    }

    void check() {
        if(busy) { a.message("กำลังดำเนินการ…");return; }
        busy=true;
        a.message("กำลังตรวจสอบ GitHub Releases");
        worker.execute(()->{
            try {
                HttpsURLConnection http=connect("https://api.github.com/repos/"+Release.REPO+"/releases?per_page=30");
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                try(InputStream in=http.getInputStream()) {
                    copy(in,bytes,4L<<20,null);
                } finally { http.disconnect(); }
                Release next=Release.newer(version,new JSONArray(bytes.toString("UTF-8")));
                finish(()->{
                    if(next==null) { a.message("ไม่พบรุ่นใหม่กว่า v"+version);return; }
                    new AlertDialog.Builder(a).setTitle("Minimal CarPlay v"+next.name+(next.preview?" • รุ่นทดสอบ":""))
                        .setMessage("รุ่นปัจจุบัน v"+version+"\nดาวน์โหลดจาก GitHub และติดตั้งเมื่อจอดรถเท่านั้น")
                        .setPositiveButton("ดาวน์โหลดและอัปเดต",(d,i)->begin(next))
                        .setNeutralButton("รายละเอียด",(d,i)->a.url(RELEASES+"/tag/v"+next.name))
                        .setNegativeButton("ภายหลัง",null).show();
                });
            } catch(Exception ex) {
                finish(()->a.message("ตรวจสอบไม่ได้ โปรดลองใหม่หรือเปิด GitHub Releases"));
            }
        });
    }

    private void begin(Release next) {
        if(!a.getPackageManager().canRequestPackageInstalls()) {
            pending=next;
            try {
                a.startActivityForResult(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:"+a.getPackageName())),PERMISSION);
            } catch(android.content.ActivityNotFoundException | SecurityException unavailable) {
                pending=null;a.url(RELEASES+"/tag/v"+next.name);
            }
        } else download(next);
    }

    void permissionResult() {
        Release next=pending;pending=null;
        if(next==null) return;
        if(a.getPackageManager().canRequestPackageInstalls()) download(next);
        else a.message("ยังไม่ได้อนุญาตให้ Launcher ติดตั้งอัปเดต");
    }

    private static long copy(InputStream in,OutputStream out,long limit,MessageDigest digest) throws IOException {
        byte[] buffer=new byte[32768];
        long count=0;
        int read;
        while((read=in.read(buffer))!=-1) {
            count+=read;
            if(count>limit || Thread.currentThread().isInterrupted()) throw new IOException();
            if(digest!=null) digest.update(buffer,0,read);
            out.write(buffer,0,read);
        }
        return count;
    }

    private void download(Release next) {
        if(busy) return;
        busy=true;
        a.message("กำลังดาวน์โหลด v"+next.name);
        worker.execute(()->{
            try {
                File apk=File.createTempFile("launcher-",".apk",a.getCacheDir());
                try {
                    verifyDownload(next,apk);
                    if(!worker.isShutdown()) install(apk);
                } finally { apk.delete(); }
                finish(()->a.message("รอยืนยันการติดตั้งจาก Android"));
            } catch(Exception ex) {
                finish(()->a.message("อัปเดตไม่ได้ โปรดตรวจอินเทอร์เน็ตและลายเซ็น APK"));
            }
        });
    }

    private void verifyDownload(Release next,File apk) throws Exception {
        if(next.size<=0 || next.size>128L<<20) throw new IOException();
        MessageDigest sha=MessageDigest.getInstance("SHA-256");
        HttpsURLConnection http=connect(next.url);
        try(InputStream in=http.getInputStream(); OutputStream out=new FileOutputStream(apk)) {
            if(copy(in,out,next.size,sha)!=next.size) throw new IOException();
        } finally { http.disconnect(); }
        StringBuilder digest=new StringBuilder("sha256:");
        for(byte b:sha.digest()) digest.append(String.format(Locale.US,"%02x",b&255));
        if(!next.hash.equalsIgnoreCase(digest.toString())) throw new IOException();
        verifyPackage(apk,next.name);
    }

    private void verifyPackage(File apk,String expected) throws IOException {
        PackageInfo file=a.getPackageManager().getPackageArchiveInfo(apk.getPath(),PackageManager.GET_SIGNATURES);
        if(file==null || !local.packageName.equals(file.packageName) || !expected.equals(file.versionName)
                || file.versionCode<=local.versionCode || local.signatures==null || local.signatures.length==0
                || !Arrays.equals(local.signatures,file.signatures)) throw new IOException();
    }

    private void install(File apk) throws IOException {
        PackageInstaller installer=a.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params=new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(local.packageName);
        if(Build.VERSION.SDK_INT>=31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
        int id=installer.createSession(params);
        try(PackageInstaller.Session session=installer.openSession(id)) {
            try(InputStream in=new FileInputStream(apk);OutputStream out=session.openWrite("base.apk",0,apk.length())) {
                copy(in,out,apk.length(),null);
                session.fsync(out);
            }
            // Android adds the status and its confirmation intent to this explicit callback.
            Intent callback=new Intent(a,UpdateResult.class);
            int flags=PendingIntent.FLAG_UPDATE_CURRENT;
            if(Build.VERSION.SDK_INT>=31) flags|=PendingIntent.FLAG_MUTABLE;
            session.commit(PendingIntent.getBroadcast(a,id,callback,flags).getIntentSender());
        } catch(IOException | RuntimeException ex) {
            installer.abandonSession(id);throw ex;
        }
    }
}
