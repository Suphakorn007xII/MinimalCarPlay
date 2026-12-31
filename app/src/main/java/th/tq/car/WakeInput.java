package th.tq.car;

import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.SystemClock;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

final class WakeInput {
    private static final ExecutorService worker=Executors.newSingleThreadExecutor();
    private volatile int generation;

    void stop() { generation++; }

    void listen(Handler ui,byte[][] samples,Consumer<Integer> progress,Consumer<byte[][]> done) {
        int id=++generation;
        worker.execute(()->{
            if(id!=generation) return;
            AudioRecord mic=null;
            byte[][] trained=new byte[3][];
            boolean complete=false;
            try {
                int channel=AudioFormat.CHANNEL_IN_MONO,format=AudioFormat.ENCODING_PCM_16BIT;
                int size=AudioRecord.getMinBufferSize(16000,channel,format);
                if(size<=0) throw new IllegalStateException();
                mic=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,channel,format,Math.max(size,6400));
                mic.startRecording();
                if(mic.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING) throw new IllegalStateException();
                WakePattern detector=new WakePattern();
                short[] frame=new short[WakePattern.FRAME];
                int count=0,frames=0;
                long limit=SystemClock.elapsedRealtime()+30000;
                while(id==generation && (samples!=null || SystemClock.elapsedRealtime()<limit)) {
                    if(mic.read(frame,0,frame.length)!=frame.length) break;
                    byte[] input=detector.feed(frame);
                    if(++frames==20) ui.post(()->{if(id==generation) progress.accept(0);});
                    if(input==null) continue;
                    if(samples!=null) {
                        if(!WakePattern.matches(input,samples)) continue;
                    } else {
                        if(count>0 && WakePattern.distance(trained[0],input)>1.65) {
                            ui.post(()->{if(id==generation) progress.accept(-1);});
                            continue;
                        }
                        trained[count++]=input;
                        if(count<3) {
                            int next=count;
                            ui.post(()->{if(id==generation) progress.accept(next);});
                            continue;
                        }
                    }
                    complete=true;break;
                }
            } catch(RuntimeException unavailable) {
                complete=false;
            } finally {
                if(mic!=null) mic.release();
            }
            byte[][] result=complete?(samples==null?trained:samples):null;
            ui.post(()->{if(id==generation) done.accept(result);});
        });
    }
}
