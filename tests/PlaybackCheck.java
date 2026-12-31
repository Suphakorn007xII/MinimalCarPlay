package th.tq.car;

import static th.tq.car.PlaybackPriority.rank;

public final class PlaybackCheck {
    public static void main(String[] args) {
        int paused=rank(false,false,true,true,true);
        int buffering=rank(false,true,false,false,false);
        assert rank(true,false,false,false,false)>buffering && buffering>paused;
        assert rank(false,false,true,true,false)>rank(false,false,true,false,true);
        assert rank(false,false,true,false,false)>rank(false,false,false,true,true);
        assert rank(true,false,false,false,false)==rank(true,false,false,true,true);
        assert PlaybackPriority.bluetooth("com.android.bluetooth");
        assert PlaybackPriority.bluetooth("com.vendor.BTMusic");
        assert !PlaybackPriority.bluetooth("com.tencent.ibg.joox");
        System.out.println("Playback selection checks passed");
    }
}
