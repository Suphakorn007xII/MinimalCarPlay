package th.tq.car;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.speech.RecognizerIntent;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class Voice {
    static final int IMPORT=18;
    private final HomeActivity a;
    private final Gemini gemini;
    private boolean busy;
    private boolean privateBuild;
    private int keyRevision;
    private String testStatus="ยังไม่ได้ทดสอบ";

    Voice(HomeActivity home) {
        a=home;
        gemini=new Gemini(a.prefs);
        loadTestKey(false);
    }

    boolean enabled() { return a.prefs.contains("gemini.encrypted"); }

    String keyStatus() {
        String source=enabled()?"ตั้งคีย์แล้ว":"ไม่ได้ตั้งค่า";
        return privateBuild?"รุ่นส่วนตัว • "+source:source;
    }

    private void loadTestKey(boolean replace) {
        try(InputStream in=a.getAssets().open("gemini-test.key")) {
            privateBuild=true;
            if(!replace && (enabled() || a.prefs.getBoolean("gemini.disabled",false))) return;
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            byte[] buffer=new byte[256];
            int n;
            while((n=in.read(buffer))!=-1) {
                if(bytes.size()+n>256) throw new IllegalArgumentException();
                bytes.write(buffer,0,n);
            }
            gemini.store(KeyFile.parse(bytes.toString("UTF-8")));
            keyChanged();
            a.message("นำเข้าคีย์ทดสอบแล้ว • ทดสอบได้ในเมนูผู้ช่วยเสียง");
        } catch(FileNotFoundException normalBuild) {
            privateBuild=false;
        } catch(Exception failure) {
            a.message("นำเข้าคีย์ทดสอบไม่ได้ ลองใหม่ที่เมนูผู้ช่วยเสียง");
        }
    }

    private void keyChanged() {
        keyRevision++;
        testStatus="ยังไม่ได้ทดสอบ";
    }

    String status() { return testStatus; }

    String services() {
        ConnectivityManager cm=a.getSystemService(ConnectivityManager.class);
        NetworkCapabilities net=cm.getNetworkCapabilities(cm.getActiveNetwork());
        boolean online=net!=null && net.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        boolean speech=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).resolveActivity(a.getPackageManager())!=null;
        return "อินเทอร์เน็ต: "+(online?"เชื่อมต่อ":"ยังไม่ยืนยัน")+"     รับเสียง: "+(speech?"พบบริการ":"ไม่พบบริการ");
    }

    void test(TextView result) {
        if(!enabled()) { a.message("ยังไม่มีคีย์ Gemini");return; }
        if(busy) { a.message("กรุณารอคำขอก่อนหน้า");return; }
        final int revision=keyRevision;
        busy=true;
        result.setText("กำลังทดสอบ "+Gemini.MODEL+"…");
        new Thread(()->{
            String outcome;
            try {
                // Exercise the real classifier without dispatching an action to the car.
                String action=gemini.request("เปิดแผนที่").getString("action");
                outcome="map".equals(action)?"เชื่อมต่อสำเร็จ • เข้าใจคำสั่งแผนที่":"เชื่อมต่อได้ แต่ตีความคำสั่งไม่ตรง";
            } catch(Exception error) {
                outcome=Gemini.describe(error);
            }
            final String message=outcome;
            a.runOnUiThread(()->{
                busy=false;
                if(a.isDestroyed() || revision!=keyRevision) return;
                testStatus=message;
                result.setText(message);
                if(a.hasWindowFocus()) a.message(message);
            });
        },"gemini-test").start();
    }

    void configure(Runnable refresh) {
        if(privateBuild) {
            a.choose("Gemini • รุ่นทดสอบส่วนตัว",new String[]{"ใช้คีย์จาก APK ทดสอบ","กรอกหรือวางคีย์อื่น","ปิด Gemini"},i -> {
                if(i==1) { editKey(refresh);return; }
                if(i==0) loadTestKey(true);else disable();
                refresh.run();
            });
        } else editKey(refresh);
    }

    private void disable() {
        a.prefs.edit().remove("gemini.encrypted").putBoolean("gemini.disabled",true).apply();
        keyChanged();
    }

    private void editKey(Runnable refresh) {
        EditText field=new EditText(a);
        field.setHint("Gemini API Key");
        field.setSingleLine();
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        field.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
        AlertDialog dialog=new AlertDialog.Builder(a).setTitle("Gemini • ตัวเลือกเพิ่มเติม")
            .setMessage("เก็บคีย์เข้ารหัสเฉพาะเครื่องนี้ คำสั่งที่ระบบพื้นฐานไม่เข้าใจจะส่งเป็นข้อความไปยัง Google และอาจมีค่าใช้จ่าย")
            .setView(field).setPositiveButton("บันทึก",(d,i)->{
                save(field.getText().toString(),refresh);
            }).setNeutralButton("ปิดและลบคีย์",(d,i)->{
                disable();refresh.run();
            }).setNegativeButton("ยกเลิก",null).create();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
    }

    private void save(String text,Runnable refresh) {
        try {
            gemini.store(KeyFile.parse(text));
            keyChanged();
            refresh.run();a.message("บันทึกคีย์แล้ว");
        } catch(IllegalArgumentException invalid) { a.message("ไม่พบ Gemini API Key ในข้อความ"); }
        catch(Exception ex) { a.message("บันทึกคีย์ไม่ได้"); }
    }

    void pickKey() {
        new AlertDialog.Builder(a).setTitle("นำเข้าคีย์โดยไม่ต้องพิมพ์")
            .setMessage("เลือกไฟล์ส่วนตัว .txt ที่มีคีย์บรรทัดเดียว หรือ GEMINI_API_KEY=… จากเครื่องหรือ Drive ระบบจะเก็บคีย์แบบเข้ารหัสแทนคีย์เดิม และส่งข้อความที่ไม่รู้จักให้ Google ซึ่งอาจมีค่าใช้จ่าย")
            .setPositiveButton("เลือกไฟล์",(d,i)->{
                try {
                    a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),IMPORT);
                } catch(android.content.ActivityNotFoundException missing) {
                    a.message("ไม่พบตัวเลือกไฟล์ ใช้วิธีวางคีย์แทน");
                }
            }).setNegativeButton("ยกเลิก",null).show();
    }

    void importKey(Uri uri,Runnable refresh) {
        if(!"content".equals(uri.getScheme())) { a.message("โปรดเลือกไฟล์จากตัวจัดการไฟล์");return; }
        new Thread(()->{
            try(InputStream in=a.getContentResolver().openInputStream(uri)) {
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                byte[] buffer=new byte[1024];
                int count;
                while((count=in.read(buffer))!=-1) {
                    if(bytes.size()+count>16384) throw new java.io.IOException();
                    bytes.write(buffer,0,count);
                }
                String text=new String(bytes.toByteArray(),StandardCharsets.UTF_8);
                a.runOnUiThread(()->{ if(!a.isDestroyed()) save(text,refresh); });
            } catch(Exception error) {
                a.runOnUiThread(()->a.message("อ่านไฟล์ไม่ได้ โปรดใช้ไฟล์ข้อความไม่เกิน 16 KB"));
            }
        },"key-import").start();
    }

    void listen() {
        Intent intent=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE,"th-TH")
            .putExtra(RecognizerIntent.EXTRA_PROMPT,"พูดคำสั่ง เช่น เปิดเพลง หรือ นำทางไปสยาม");
        try { a.startActivityForResult(intent,17); }
        catch(android.content.ActivityNotFoundException | SecurityException ex) {
            a.message("ไม่พบบริการรับเสียง ลองพิมพ์แทน");type();
        }
    }

    void type() {
        EditText field=new EditText(a);field.setSingleLine();field.setHint("เช่น เพิ่มเสียง 2 ระดับ");
        new AlertDialog.Builder(a).setTitle("พิมพ์คำสั่ง").setView(field)
            .setPositiveButton("ส่ง",(d,i)->run(field.getText().toString()))
            .setNegativeButton("ยกเลิก",null).show();
    }

    void run(String line) {
        String text=line.trim();
        if(text.isEmpty() || text.length()>200 || busy) return;
        String s=text.toLowerCase(Locale.ROOT).replaceAll("\\s+","");
        if(s.matches(".*(อย่า|ยกเลิก|ไม่ต้อง).*")) return;
        if(s.matches(".*(หน้าแรก|หน้าหลัก|หน้าโฮม).*")) { a.home();return; }
        if(s.matches(".*(แอปทั้งหมด|แอพทั้งหมด).*")) { a.drawer();return; }
        if(s.contains("กล้อง")) { a.open("กล้อง 360°");return; }
        if(s.matches("(เปิด)?(youtubemusic|ยูทูบมิวสิค|ยูทูปมิวสิค)")) {
            a.prefs.edit().putString("musicProvider","YouTube Music").apply();
            a.media.refreshSource();a.fullPanel("เพลง");return;
        }
        if(s.matches("(เปิด)?(googlemaps?|กูเกิลแมป|กูเกิลแมพ)")) { a.fullPanel("Maps");return; }
        if(s.contains("แผนที่เต็มจอ")) { a.fullPanel("Maps");return; }
        if(s.contains("เพลงเต็มจอ")) { a.fullPanel("เพลง");return; }
        if(s.matches(".*(?<!เ)ปิดเสียง.*")) { a.change(true,0,false);return; }
        if(s.contains("เล่นต่อ") || s.contains("เล่นเพลงต่อ")) { a.media.key(KeyEvent.KEYCODE_MEDIA_PLAY);return; }
        if(s.contains("แบ่งจอ") || s.contains("แบ่งหน้าจอ") || s.contains("แบ่งครึ่ง") ||
                (s.contains("แผนที่") && s.contains("เพลง"))) {
            boolean half=s.contains("ครึ่ง") || s.contains("50");
            a.prefs.edit().putBoolean("half",half).putString("panel0","เพลง").putString("panel1","Maps").apply();
            a.home();return;
        }
        if(s.matches(".*(ลด|เบา|เพิ่ม|หรี่|ปรับ|ดัง).*(เสียง|สว่าง|แสง).*")) {
            boolean sound=s.contains("เสียง");
            Matcher digits=Pattern.compile("[0-9]{1,3}").matcher(s);
            int amount=digits.find()?Integer.parseInt(digits.group()):sound?1:10;
            boolean relative=!s.matches(".*(เหลือ|เป็น|ปรับ|เปอร์เซ็นต์|%).*");
            if(relative && s.matches(".*(ลด|เบา|หรี่).*")) amount=-amount;
            a.change(sound,amount,relative);return;
        }
        if(s.contains("เพลงถัด")||s.contains("เพลงต่อไป")||s.contains("ข้ามเพลง")) { execute("next","");return; }
        if(s.contains("เพลงก่อน")||s.contains("ย้อนเพลง")) { execute("previous","");return; }
        if(s.matches(".*(หยุดเพลง|พักเพลง|หยุดเล่น|(?<!เ)ปิดเพลง).*")) { execute("pause","");return; }
        Matcher destination=Pattern.compile("(?:นำทาง(?:ไป)?|พา(?:ฉัน|ผม)?ไป|เปิดแผนที่(?:ไป)?)\\s*(.*)").matcher(text);
        if(destination.find()) { execute("map",destination.group(1));return; }
        Matcher music=Pattern.compile("(?:เปิด|ฟัง|เล่น)เพลง(?:ของ)?\\s*(.*)").matcher(text);
        if(music.find()) { execute("music",music.group(1));return; }
        if(!enabled()) { a.message("ไม่เข้าใจคำสั่ง ลองเปิดเพลง หรือ เปิดแผนที่");return; }
        final int revision=keyRevision;
        busy=true;a.message("Gemini กำลังแปลคำสั่ง");
        new Thread(()->{
            try {
                org.json.JSONObject result=gemini.request(text);
                a.runOnUiThread(()->{
                    busy=false;
                    if(!a.isDestroyed() && a.hasWindowFocus() && enabled() && revision==keyRevision)
                        execute(result.optString("action"),result.optString("query"));
                });
            } catch(Exception error) {
                a.runOnUiThread(()->{
                    busy=false;
                    if(!a.isDestroyed() && revision==keyRevision) a.message(Gemini.describe(error));
                });
            }
        },"voice-intent").start();
    }

    private void execute(String action,String query) {
        String q=Uri.encode(query.trim());
        switch(action) {
            case "home":a.home();break;
            case "apps":a.drawer();break;
            case "map":
                if(q.isEmpty()) a.fullPanel("Maps");
                else if(!a.launch(new Intent(Intent.ACTION_VIEW,Uri.parse("google.navigation:q="+q))
                        .setPackage(a.packageFor("Google Maps"))))
                    a.url("https://www.google.com/maps/dir/?api=1&destination="+q);
                break;
            case "music":
                String player=a.musicName();
                if(q.isEmpty()) a.media.key(KeyEvent.KEYCODE_MEDIA_PLAY);
                else if(!a.media.playSearch(query)) {
                    Intent search=new Intent(android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
                        .putExtra(android.app.SearchManager.QUERY,query).setPackage(a.packageFor(player));
                    if(!a.launch(search)) a.url((player.equals("Spotify")?"https://open.spotify.com/search/":
                            "https://music.youtube.com/search?q=")+q);
                }
                break;
            case "pause":a.media.key(KeyEvent.KEYCODE_MEDIA_PAUSE);break;
            case "next":a.media.key(KeyEvent.KEYCODE_MEDIA_NEXT);break;
            case "previous":a.media.key(KeyEvent.KEYCODE_MEDIA_PREVIOUS);break;
            default:a.message("ไม่เข้าใจคำสั่ง");
        }
    }
}
