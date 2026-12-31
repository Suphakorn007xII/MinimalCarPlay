package th.tq.car;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.widget.TextView;
import java.util.List;

/** Foreground only. No recording service or recognizer activity is launched. */
final class CarSpeech {
    private static final int MIC=64;
    private final HomeActivity a;
    private final Voice voice;
    private final Handler handler=new Handler();
    private final Runnable retry=this::listenForWake;
    private final Runnable watchdog=()->failure(SpeechRecognizer.ERROR_SPEECH_TIMEOUT);
    private SpeechRecognizer recognizer;
    private boolean foreground,commandMode,localFailed,waitingPermission,enableAfterGrant,thinking;
    private int failures,generation;
    final TextView label;

    CarSpeech(HomeActivity home,Voice owner) {
        a=home;voice=owner;
        label=a.text("",18,v->tap());
        idle();
    }

    private boolean local() {
        return !localFailed && Build.VERSION.SDK_INT>=31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(a);
    }
    boolean available() { return SpeechRecognizer.isRecognitionAvailable(a) || local(); }
    boolean wake() { return a.prefs.getBoolean("handsFree",false); }
    private boolean permitted() { return a.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED; }

    private void idle() {
        label.setTextColor(0xffeef4ff);
        label.setText(thinking?"Gemini กำลังคิด…":voice.enabled()?"ถาม Gemini":"สั่งงานด้วยเสียง");
    }

    void processing(boolean running) {
        thinking=running;
        reset();idle();
        if(!running) schedule(650);
    }

    void resume() {
        foreground=true;
        if(waitingPermission && permitted()) {
            waitingPermission=false;
            if(enableAfterGrant) setWake(true);
            else start(true);
        } else if(!waitingPermission) { idle();schedule(600); }
    }

    void pause() {
        foreground=false;reset();
    }

    void toggle() {
        if(wake()) { setWake(false);return; }
        if(!available()) { a.message("ไม่พบบริการถอดเสียงภาษาไทย");return; }
        new AlertDialog.Builder(a).setTitle("เปิดโหมด “เฮ้ เจมินี” ?")
            .setMessage("ไมค์จะฟังเป็นช่วง ๆ ขณะ Launcher อยู่ด้านหน้า บริการถอดเสียง Android อาจส่งเสียงไปประมวลผลออนไลน์และทำให้เพลงเบาลง เมื่อได้ยินคำปลุก ระบบจะใช้คำสั่งที่ตามมา บางคำสั่งจะส่งให้ Gemini หากตั้งคีย์ไว้")
            .setPositiveButton("เปิดใช้งาน",(d,i)->{
                if(permitted()) setWake(true);else permission(true);
            }).setNegativeButton("ยกเลิก",null).show();
    }

    private void setWake(boolean enabled) {
        a.prefs.edit().putBoolean("handsFree",enabled).apply();
        reset();failures=0;idle();a.updateWakeLabel();
        if(enabled) schedule(550);
    }

    private void permission(boolean wake) {
        enableAfterGrant=wake;waitingPermission=true;
        a.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},MIC);
    }

    void result(int request) {
        if(request!=MIC) return;
        if(!permitted()) {
            waitingPermission=false;setWake(false);a.message("อนุญาตไมโครโฟนในสิทธิ์ของแอปเพื่อสั่งเสียง");
        } else if(foreground) resume();
    }

    void tap() {
        if(thinking || waitingPermission) return;
        if(!available()) { a.message("ไม่พบบริการถอดเสียง ลองพิมพ์แทน");voice.type();return; }
        if(!permitted()) { permission(false);return; }
        if(recognizer!=null && commandMode) { reset();idle();schedule(750);return; }
        failures=0;
        start(true);
    }

    private void schedule(long delay) {
        handler.removeCallbacks(retry);
        if(foreground && wake() && !thinking) handler.postDelayed(retry,delay);
    }

    private void listenForWake() {
        if(!foreground || !wake() || thinking) return;
        if(!a.hasWindowFocus()) { schedule(750);return; }
        if(!permitted() || !available()) { setWake(false);a.message("ตรวจสิทธิ์ไมค์และบริการรับเสียง");return; }
        start(false);
    }

    private void reset() {
        generation++;
        handler.removeCallbacks(retry);
        handler.removeCallbacks(watchdog);
        if(recognizer!=null) {
            recognizer.cancel();recognizer.destroy();recognizer=null;
        }
    }

    private void start(boolean command) {
        reset();
        if(!foreground) return;
        commandMode=command;
        final int id=generation;
        boolean offline=local();
        try {
            recognizer=offline?SpeechRecognizer.createOnDeviceSpeechRecognizer(a):
                    SpeechRecognizer.createSpeechRecognizer(a);
            label.setTextColor(command?0xff86f5bf:0xff93d9ff);
            label.setText(command?"กำลังฟัง…":"ฟัง “เฮ้ เจมินี”");
            recognizer.setRecognitionListener(new RecognitionListener() {
                public void onResults(Bundle results) {
                    if(id!=generation) return;
                    List<String> lines=results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    String input=lines==null || lines.isEmpty()?"":lines.get(0).trim();
                    String tail=WakePhrase.command(input);
                    reset();failures=0;idle();
                    if(!command && tail==null) { schedule(350);return; }
                    if(tail!=null && tail.isEmpty()) {
                        label.setText("พูดคำสั่งได้เลย");
                        handler.postDelayed(()->{ if(generation==id+1 && foreground) start(true); },400);
                        return;
                    }
                    String text=tail==null?input:tail;
                    if(!text.isEmpty() && a.hasWindowFocus()) {
                        a.message(text);voice.run(text);
                    }
                    schedule(900);
                }
                public void onError(int code) {
                    if(id!=generation) return;
                    if(offline && (code==SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                            code==SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE || code==SpeechRecognizer.ERROR_CLIENT)) {
                        localFailed=true;
                        if(SpeechRecognizer.isRecognitionAvailable(a)) { start(command);return; }
                    }
                    failure(code);
                }
                public void onReadyForSpeech(Bundle params) {}
                public void onBeginningOfSpeech() {}
                public void onRmsChanged(float rms) {}
                public void onBufferReceived(byte[] data) {}
                public void onEndOfSpeech() {}
                public void onPartialResults(Bundle partial) {}
                public void onEvent(int event,Bundle data) {}
            });
            Intent intent=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE,"th-TH")
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1);
            handler.postDelayed(watchdog,20000);
            recognizer.startListening(intent);
        } catch(RuntimeException unavailable) {
            if(offline && SpeechRecognizer.isRecognitionAvailable(a)) { localFailed=true;start(command); }
            else failure(SpeechRecognizer.ERROR_CLIENT);
        }
    }

    private void failure(int code) {
        reset();idle();
        boolean silence=code==SpeechRecognizer.ERROR_NO_MATCH || code==SpeechRecognizer.ERROR_SPEECH_TIMEOUT;
        if(silence) failures=0;
        else failures++;
        if(failures>=3 || code==SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
            setWake(false);
            a.message("หยุดรับเสียง • ตรวจไมโครโฟนและภาษาไทย ("+code+")");
            return;
        }
        if(commandMode) a.message(silence?"ไม่ได้ยินคำสั่ง":"บริการรับเสียงขัดข้อง ("+code+")");
        schedule(silence?600:failures*4000L);
    }
}
