package th.tq.car;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.util.Base64;
import android.widget.TextView;
import java.util.List;

/** Foreground only. No recording service or recognizer activity is launched. */
final class CarSpeech {
    private static final int MIC=64;
    private final HomeActivity a;
    private final Voice voice;
    private final Handler handler=new Handler();
    private final Runnable retry=this::listenForWake;
    private final Runnable watchdog=this::timedOut;
    private final WakePhrase.Turn turn=new WakePhrase.Turn();
    private final WakeInput input=new WakeInput();
    private byte[][] samples;
    private boolean training,monitoring,trainAfterGrant;
    private final Runnable openCommand=()->openPending();
    private SpeechRecognizer recognizer;
    private boolean foreground,commandMode,localFailed,waitingPermission,enableAfterGrant,thinking;
    private int failures,generation,earlyStops;
    private long started;
    private boolean offline,ready,pendingCommand;
    private String lastIssue="";
    private ToneGenerator tone;
    final TextView label;

    CarSpeech(HomeActivity home,Voice owner) {
        a=home;voice=owner;
        label=a.centered("",17,null);
        String[] saved=a.prefs.getString("wakeSamples","").split(",");
        if(saved.length==3) {
            samples=new byte[3][];
            try {
                for(int i=0;i<3;i++) samples[i]=Base64.decode(saved[i],Base64.NO_WRAP);
            } catch(IllegalArgumentException invalid) { samples=null; }
        }
        idle();
    }

    private boolean local() {
        return !a.prefs.getBoolean("systemSpeech",false) && !localFailed &&
                Build.VERSION.SDK_INT>=31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(a);
    }
    boolean available() { return SpeechRecognizer.isRecognitionAvailable(a) || local(); }
    boolean wake() { return a.prefs.getBoolean("handsFree",false); }
    private boolean permitted() { return a.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED; }

    void switchEngine() {
        boolean system=!a.prefs.getBoolean("systemSpeech",false);
        if(system && !SpeechRecognizer.isRecognitionAvailable(a)) {
            a.message("ไม่มีบริการรับเสียงเริ่มต้นของ Android");return;
        }
        a.prefs.edit().putBoolean("systemSpeech",system).apply();
        localFailed=false;failures=0;lastIssue="";
        reset();idle();schedule(500);
    }

    private void idle() {
        label.setTextColor(0xffeef4ff);
        label.setText(thinking?"Gemini กำลังคิด…":wake()?"รอเปิดไมค์…":voice.enabled()?"ถาม Gemini":"สั่งงานด้วยเสียง");
    }

    String status() {
        if(training) return "กำลังสอนเสียง";
        if(monitoring) return "รอคำปลุกในเครื่อง";
        if(!permitted()) return "ยังไม่มีสิทธิ์ไมค์";
        if(!available()) return "ไม่พบบริการรับเสียง";
        if(thinking) return "กำลังประมวลผล";
        if(pendingCommand) return "รอเสียงติ๊ก";
        if(!wake() && !ready) return "ไมค์ได้รับอนุญาต";
        if(ready) return commandMode?"ฟังคำสั่งอยู่":offline?"รอคำปลุก • ในเครื่อง":"รอคำปลุก • ระบบ";
        return lastIssue.isEmpty()?"กำลังเตรียมไมค์":lastIssue;
    }

    private void cue() {
        try {
            if(tone==null) tone=new ToneGenerator(AudioManager.STREAM_MUSIC,55);
            tone.startTone(ToneGenerator.TONE_PROP_BEEP,90);
        } catch(RuntimeException unavailable) { /* Some head units have no tone output. */ }
    }

    void processing(boolean running) {
        thinking=running;
        reset();idle();
        if(!running) schedule(650);
    }

    void resume() {
        foreground=true;
        if(recognizer!=null || pendingCommand || monitoring || training) return;
        a.updateWakeLabel();
        if(waitingPermission && permitted()) {
            waitingPermission=false;
            if(trainAfterGrant) { trainAfterGrant=false;beginTraining(); }
            else if(enableAfterGrant) setWake(true);
            else followUp();
        } else if(!waitingPermission) { idle();schedule(600); }
    }

    void pause() {
        foreground=false;reset();
        idle();
        if(tone!=null) { tone.release();tone=null; }
    }

    void toggle() {
        if(training) { reset();idle();schedule(600);a.updateWakeLabel();return; }
        if(wake()) { setWake(false);return; }
        if(!available()) { a.message("เปิดบริการรู้จำเสียงของ Android และภาษาไทยก่อน");return; }
        new AlertDialog.Builder(a).setTitle("เปิดโหมด “เฮ้ ปาเจโร่” ?")
            .setMessage("พูด “เฮ้ ปาเจโร่” แล้วรอเสียงติ๊กก่อนพูดคำสั่ง เช่น “เพลงถัดไป” เฉพาะเมื่อ Launcher อยู่ด้านหน้า "+(trained()?"รอคำปลุกในเครื่องต่อเนื่อง":"หากยังไม่สอนเสียง จะรอคำปลุกเป็นช่วงด้วย Android")+" บริการถอดเสียงอาจประมวลผลออนไลน์และทำให้เพลงเบาลง บางคำสั่งส่งให้ Gemini เมื่อตั้งคีย์ไว้")
            .setPositiveButton("เปิดใช้งาน",(d,i)->{
                if(permitted()) setWake(true);else permission(true);
            }).setNegativeButton("ยกเลิก",null).show();
    }

    boolean trained() { return samples!=null; }

    void forget() {
        samples=null;
        a.prefs.edit().remove("wakeSamples").apply();
        setWake(false);
        a.settings(3);
    }

    void train() {
        if(thinking || waitingPermission || training) return;
        if(!available()) { a.message("ต้องมีบริการถอดเสียง Android สำหรับคำสั่ง");return; }
        new AlertDialog.Builder(a).setTitle("สอนเสียง “เฮ้ ปาเจโร่” • ทดลอง")
            .setMessage("จอดรถและปิดเพลงก่อน รอข้อความแล้วพูด 3 ครั้ง เว้นจังหวะทุกครั้ง เก็บเฉพาะรูปแบบเสียงในเครื่อง ไม่เก็บไฟล์เสียง เปิดฟังต่อเนื่องเฉพาะหน้า Launcher เมื่อสำเร็จ อาจฟังผิดในที่เสียงดัง คำสั่งหลังเสียงติ๊กอาจถอดเสียงออนไลน์")
            .setPositiveButton("เริ่มสอน",(d,i)->{
                if(permitted()) beginTraining();
                else { trainAfterGrant=true;permission(true); }
            }).setNegativeButton("ยกเลิก",null).show();
    }

    private void beginTraining() {
        reset();training=true;
        label.setText("เตรียมไมค์…");
        int id=generation;
        handler.postDelayed(()->{
            if(id!=generation || !foreground) return;
            if(!a.hasWindowFocus()) { reset();idle();schedule(900);return; }
            localWake(true);
        },650);
    }

    private void localWake(boolean enroll) {
        monitoring=!enroll;
        input.listen(handler,enroll?null:samples,index->{
            failures=0;
            if(enroll) {
                String prompt=index<0?"เสียงไม่ตรง ลองอีกครั้ง":"พูด “เฮ้ ปาเจโร่” ครั้งที่ "+(index+1)+"/3";
                label.setText(prompt);a.message(prompt);
            } else label.setText("รอคำปลุกในเครื่อง");
            a.updateWakeLabel();
        },result->{
            if(result==null) {
                if(enroll) { reset();idle();a.message("สอนไม่สำเร็จ ลองในที่เงียบและตรวจไมค์");schedule(1000); }
                else failure(SpeechRecognizer.ERROR_AUDIO);
                a.updateWakeLabel();
            } else if(enroll) {
                samples=result;
                String[] encoded=new String[3];
                for(int i=0;i<3;i++) encoded[i]=Base64.encodeToString(samples[i],Base64.NO_WRAP);
                a.prefs.edit().putString("wakeSamples",String.join(",",encoded)).apply();
                setWake(true);a.settings(3);a.message("พร้อมรอคำปลุกในเครื่อง");
            } else followUp();
        });
    }

    private void setWake(boolean enabled) {
        a.prefs.edit().putBoolean("handsFree",enabled).apply();
        reset();failures=0;lastIssue="";idle();a.updateWakeLabel();
        if(enabled) schedule(550);
    }

    private void permission(boolean wake) {
        enableAfterGrant=wake;waitingPermission=true;
        a.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},MIC);
    }

    void result(int request) {
        if(request!=MIC) return;
        if(!permitted()) {
            waitingPermission=false;trainAfterGrant=false;setWake(false);a.message("อนุญาตไมโครโฟนในสิทธิ์ของแอปเพื่อสั่งเสียง");
        } else if(foreground) resume();
    }

    void tap() {
        if(training) { toggle();return; }
        if(thinking || waitingPermission || pendingCommand) return;
        if(!available()) { a.message("ไม่พบบริการถอดเสียง ลองพิมพ์แทน");voice.type();return; }
        if(!permitted()) { permission(false);return; }
        if(recognizer!=null && commandMode) { reset();idle();schedule(750);return; }
        failures=0;
        followUp();
    }

    private void schedule(long delay) {
        handler.removeCallbacks(retry);
        if(foreground && wake() && !thinking && recognizer==null && !pendingCommand) handler.postDelayed(retry,delay);
    }

    private void listenForWake() {
        if(!foreground || !wake() || thinking || pendingCommand || recognizer!=null || training || monitoring) return;
        if(!a.hasWindowFocus()) { schedule(750);return; }
        if(!permitted()) { failure(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS);return; }
        if(!available()) { failure(SpeechRecognizer.ERROR_CLIENT);return; }
        if(trained()) localWake(false);
        else start(false);
    }

    private void reset() {
        generation++;
        input.stop();monitoring=false;training=false;commandMode=false;
        ready=false;pendingCommand=false;
        handler.removeCallbacks(openCommand);
        handler.removeCallbacks(retry);
        handler.removeCallbacks(watchdog);
        if(recognizer!=null) {
            try { recognizer.cancel(); } catch(RuntimeException ignored) { }
            try { recognizer.destroy(); } catch(RuntimeException ignored) { }
            recognizer=null;
        }
    }

    private void followUp() {
        reset();
        pendingCommand=true;
        a.updateWakeLabel();
        failures=0;earlyStops=0;
        label.setText("รอเสียงตอบรับ…");
        // Give the previous Android service time to release the microphone.
        handler.postDelayed(openCommand,450);
    }

    private void openPending() {
        if(!pendingCommand) return;
        pendingCommand=false;
        if(!foreground || thinking || !a.hasWindowFocus()) { idle();schedule(900);return; }
        start(true);
    }

    private void timedOut() {
        if(!ready && fallback()) return;
        failure(ready?SpeechRecognizer.ERROR_SPEECH_TIMEOUT:SpeechRecognizer.ERROR_CLIENT);
    }

    private boolean fallback() {
        if(!offline || (commandMode && ready) || !SpeechRecognizer.isRecognitionAvailable(a)) return false;
        localFailed=true;
        if(commandMode) followUp();
        else { reset();idle();schedule(900); }
        return true;
    }

    private void start(boolean command) {
        reset();
        if(!foreground) return;
        started=SystemClock.elapsedRealtime();
        commandMode=command;
        turn.begin(command);
        final int id=generation;
        offline=local();
        try {
            recognizer=offline?SpeechRecognizer.createOnDeviceSpeechRecognizer(a):
                    SpeechRecognizer.createSpeechRecognizer(a);
            label.setTextColor(0xffeed59c);
            label.setText("กำลังเปิดไมค์…");
            recognizer.setRecognitionListener(new RecognitionListener() {
                public void onResults(Bundle results) {
                    if(id!=generation) return;
                    List<String> lines=results==null?null:results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    WakePhrase.Step step=turn.result(lines,false);
                    if(step==WakePhrase.Step.TRIGGER) { followUp();return; }
                    if(step!=WakePhrase.Step.ACCEPT) { onError(SpeechRecognizer.ERROR_NO_MATCH);return; }
                    String text=lines.get(0).trim();
                    reset();failures=0;idle();
                    if(a.hasWindowFocus()) {
                        a.message(text);voice.run(text);
                    }
                    schedule(1500);
                }
                public void onError(int code) {
                    if(id!=generation) return;
                    if(code==SpeechRecognizer.ERROR_NO_MATCH || code==SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                        // A broken provider can immediately return "silence" without opening the mic.
                        if(SystemClock.elapsedRealtime()-started<800) {
                            if(++earlyStops>=3) {
                                if(!fallback()) failure(SpeechRecognizer.ERROR_CLIENT);
                                return;
                            }
                        } else earlyStops=0;
                    } else if(code!=SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS &&
                            code!=SpeechRecognizer.ERROR_TOO_MANY_REQUESTS && fallback()) return;
                    failure(code);
                }
                public void onReadyForSpeech(Bundle params) {
                    if(id!=generation || !turn.ready()) return;
                    ready=true;lastIssue="";
                    handler.removeCallbacks(watchdog);
                    handler.postDelayed(watchdog,command?8500:20000);
                    label.setTextColor(command?0xff86f5bf:0xff93d9ff);
                    label.setText(command?"พูดคำสั่งได้เลย":"ฟัง “เฮ้ ปาเจโร่”");
                    a.updateWakeLabel();
                    if(command) cue();
                }
                public void onBeginningOfSpeech() {
                    if(id==generation && command && ready) {
                        label.setText("ได้ยินคำสั่ง…");
                        handler.removeCallbacks(watchdog);
                        handler.postDelayed(watchdog,12000);
                    }
                }
                public void onPartialResults(Bundle partial) {
                    if(id!=generation || command || partial==null) return;
                    List<String> lines=partial.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if(turn.result(lines,true)==WakePhrase.Step.TRIGGER) followUp();
                }
                public void onRmsChanged(float rms) {}
                public void onBufferReceived(byte[] data) {}
                public void onEndOfSpeech() {}
                public void onEvent(int event,Bundle data) {}
            });
            Intent intent=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE,"th-TH")
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,!command)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1);
            if(command) intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,1400L);
            handler.postDelayed(watchdog,8000);
            recognizer.startListening(intent);
        } catch(RuntimeException unavailable) {
            if(!fallback()) failure(SpeechRecognizer.ERROR_CLIENT);
        }
    }

    private void failure(int code) {
        boolean command=commandMode;
        reset();idle();
        boolean silence=code==SpeechRecognizer.ERROR_NO_MATCH || code==SpeechRecognizer.ERROR_SPEECH_TIMEOUT;
        if(silence) {
            failures=0;
            if(command) a.message("ไม่ได้ยินคำสั่ง ลองเรียกใหม่");
            schedule(command?1500:950);
            return;
        }
        failures=Math.min(6,failures+1);
        switch(code) {
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS: lastIssue="ตรวจสิทธิ์ไมค์";break;
            case SpeechRecognizer.ERROR_AUDIO:
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY: lastIssue="ไมค์ไม่พร้อม";break;
            case SpeechRecognizer.ERROR_NETWORK:
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT: lastIssue="ตรวจอินเทอร์เน็ต";break;
            case SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED:
            case SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE: lastIssue="ตรวจภาษาไทย";break;
            default: lastIssue="บริการเสียง ("+code+")";
        }
        if(command || failures==1) a.message(lastIssue);
        if(!wake()) return;
        label.setTextColor(0xffffc670);
        label.setText(lastIssue);
        a.updateWakeLabel();
        if(code==SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) return;
        long delay=code==SpeechRecognizer.ERROR_TOO_MANY_REQUESTS?60000:Math.min(30000,1000L<<failures);
        schedule(delay);
    }
}
