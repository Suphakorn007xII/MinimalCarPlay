package th.tq.car;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.speech.RecognizerIntent;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.widget.EditText;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class Voice {
    private final HomeActivity a;
    private final Gemini gemini;
    private boolean busy;

    Voice(HomeActivity home) {
        a=home;
        gemini=new Gemini(a.prefs);
    }

    boolean enabled() { return a.prefs.contains("gemini.encrypted"); }

    void configure(Runnable refresh) {
        EditText field=new EditText(a);
        field.setHint("Gemini API Key");
        field.setSingleLine();
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        field.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
        AlertDialog dialog=new AlertDialog.Builder(a).setTitle("Gemini • ตัวเลือกเพิ่มเติม")
            .setMessage("เก็บคีย์เข้ารหัสเฉพาะเครื่องนี้ คำสั่งที่ระบบพื้นฐานไม่เข้าใจจะส่งเป็นข้อความไปยัง Google และอาจมีค่าใช้จ่าย")
            .setView(field).setPositiveButton("บันทึก",(d,i)->{
                String value=field.getText().toString().trim();
                if(value.isEmpty()) return;
                try { gemini.store(value); refresh.run(); }
                catch(Exception ex) { a.message("บันทึกคีย์ไม่ได้"); }
            }).setNeutralButton("ปิดและลบคีย์",(d,i)->{
                a.prefs.edit().remove("gemini.encrypted").apply();refresh.run();
            }).setNegativeButton("ยกเลิก",null).create();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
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
        busy=true;a.message("Gemini กำลังแปลคำสั่ง");
        new Thread(()->{
            try {
                org.json.JSONObject result=gemini.request(text);
                a.runOnUiThread(()->{
                    busy=false;
                    if(!a.isDestroyed() && a.hasWindowFocus() && enabled())
                        execute(result.optString("action"),result.optString("query"));
                });
            } catch(Exception error) {
                a.runOnUiThread(()->{
                    busy=false;
                    if(!a.isDestroyed()) a.message("ใช้ Gemini ไม่ได้ ตรวจคีย์ อินเทอร์เน็ต หรือโควตา");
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
                if(q.isEmpty()) a.open("Maps");
                else if(!a.launch(new Intent(Intent.ACTION_VIEW,Uri.parse("google.navigation:q="+q))))
                    a.url("geo:0,0?q="+q);
                break;
            case "music":
                if(q.isEmpty()) {
                    if(a.getSystemService(android.media.AudioManager.class).isMusicActive()) a.fullPanel("เพลง");
                    else a.open("Spotify");
                } else {
                    Intent search=new Intent(android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
                        .putExtra(android.app.SearchManager.QUERY,query).setPackage("com.spotify.music");
                    if(!a.launch(search)) a.url("https://open.spotify.com/search/"+q);
                }
                break;
            case "pause":a.media.key(KeyEvent.KEYCODE_MEDIA_PAUSE);break;
            case "next":a.media.key(KeyEvent.KEYCODE_MEDIA_NEXT);break;
            case "previous":a.media.key(KeyEvent.KEYCODE_MEDIA_PREVIOUS);break;
            default:a.message("ไม่เข้าใจคำสั่ง");
        }
    }
}
