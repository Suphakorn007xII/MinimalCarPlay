package th.tq.car;

import android.content.res.ColorStateList;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import java.time.Instant;
import java.util.Set;

import static th.tq.car.NavigationQuota.*;

// Deliberately disconnected from Maps intents: those do not consume Navigation SDK quota.
final class QuotaTrial {
    private final HomeActivity a;
    private NavigationQuota trial=new NavigationQuota();
    private TextToSpeech speech;
    private boolean ready;
    private int generation;
    private String pending;

    QuotaTrial(HomeActivity host) { a=host; }

    void show(LinearLayout body) {
        a.add(body,a.text("จำลองเท่านั้น • ไม่ใช่ยอด Google • ไม่ส่งคำขอจริง",22,null),-1,52);
        TextView count=a.text("",28,null);
        a.add(body,count,-1,58);
        ProgressBar meter=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);
        meter.setMax(FREE);
        a.add(body,meter,-1,28);
        TextView notice=a.text("",21,null);
        notice.setSingleLine(false);
        a.add(body,notice,-1,90);
        LinearLayout controls=a.row();
        a.flex(controls,a.button("+1 จุดหมาย",v->run(1,count,meter,notice)),1);
        a.add(controls,new android.view.View(a),12,-1);
        a.flex(controls,a.button("+10 จุดหมาย",v->run(10,count,meter,notice)),1);
        a.add(controls,new android.view.View(a),12,-1);
        a.flex(controls,a.button("ถึงเกณฑ์ถัดไป",v->run(-1,count,meter,notice)),1);
        a.add(body,controls,-1,68);
        a.add(body,a.text("เตือน 800 และ 900 • หยุดที่ 950 • รอบเดือนตามเวลาฝั่งแปซิฟิกสหรัฐฯ",18,null),-1,60);
        a.add(body,a.button("เริ่มจำลองใหม่",v->{
            close();
            trial=new NavigationQuota();
            run(0,count,meter,notice);
        }),-1,60);
        run(0,count,meter,notice);
    }

    private void run(int amount,TextView count,ProgressBar meter,TextView notice) {
        Instant now=Instant.now();
        int before=trial.usedAt(now);
        Result result=Result.OK;
        if(amount<0) {
            int target=before<FIRST?FIRST:before<SECOND?SECOND:STOP;
            do { result=trial.reserve(1,now); } while(trial.usedAt(now)<target);
        } else if(amount>0) result=trial.reserve(amount,now);
        int used=trial.usedAt(now);
        int color=used>=STOP?0xffff817b:used>=SECOND?0xffffa760:used>=FIRST?0xffffdb80:0xff65ded0;
        meter.setProgressTintList(ColorStateList.valueOf(color));
        meter.setProgress(used);
        count.setText("ยอดจำลอง   "+used+" / 1,000 จุดหมาย");
        notice.setTextColor(color);
        String message;
        if(used>=STOP) message="ถึงลิมิต 950 แล้ว หยุดคำขอใหม่\nใช้ Google Maps ภายนอกแทน";
        else if(result==Result.BLOCKED) message="ไม่รับคำขอนี้ เพราะจะเกิน 950 จุดหมาย\nเหลือก่อนถึงลิมิต "+(STOP-used)+" จุดหมาย";
        else message=(used>=FIRST?"ใกล้ครบโควตาเดือนนี้แล้ว • ":"")+"เหลือโควตาฟรี "+(FREE-used)+" จุดหมาย";
        notice.setText(message);
        if(result!=Result.OK && result!=Result.BLOCKED)
            announce("ทดสอบ ใช้ไป "+used+" จุดหมาย "+message);
    }

    private void announce(String text) {
        pending=text;
        if(speech!=null) { if(ready) speak();return; }
        int id=++generation;
        speech=new TextToSpeech(a,status->a.getWindow().getDecorView().post(()->{
            if(id!=generation || speech==null) return;
            Set<Voice> voices=status==TextToSpeech.SUCCESS?speech.getVoices():null;
            if(voices!=null) {
                for(Voice voice:voices) {
                    if("th".equals(voice.getLocale().getLanguage()) && !voice.isNetworkConnectionRequired()
                            && speech.setVoice(voice)==TextToSpeech.SUCCESS) {
                        ready=true;
                        speak();
                        return;
                    }
                }
            }
            a.message("ไม่พบเสียงไทยออฟไลน์ • แสดงข้อความแทน");
            close();
        }));
    }

    private void speak() {
        if(speech.speak(pending,TextToSpeech.QUEUE_FLUSH,null,"quota-trial")==TextToSpeech.ERROR)
            a.message("อ่านเสียงไม่ได้ • แสดงข้อความแทน");
    }

    void close() {
        generation++;
        ready=false;
        if(speech!=null) { speech.stop();speech.shutdown();speech=null; }
    }
}
