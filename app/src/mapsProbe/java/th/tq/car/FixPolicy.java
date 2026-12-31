package th.tq.car;

final class FixPolicy {
    static final long FRESH_MS=15000;

    static boolean accept(long now,long time,float accuracy,long previous,float previousAccuracy) {
        if(time>now || now-time>FRESH_MS || !(accuracy>0) || accuracy>5000) return false;
        if(previous<0 || now-previous>FRESH_MS) return true;
        // A coarse network fix should not pull the camera off a fresh GPS fix.
        return time>previous && accuracy<=Math.max(50,previousAccuracy*3);
    }

    static float initialZoom(float meters) {
        return meters<=50?16.5f:meters<=250?15f:meters<=1000?13f:11f;
    }
}
