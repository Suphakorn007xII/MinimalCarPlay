package th.tq.car;

final class PlaybackPriority {
    static int rank(boolean playing,boolean pending,boolean paused,boolean current,boolean preferred) {
        // Android returns active sessions in priority order. Do not pin a previous player over live audio.
        if(playing) return 12;
        if(pending) return 8;
        if(!paused) return 0;
        return 4+(current?2:0)+(preferred?1:0);
    }

    static boolean bluetooth(String pkg) {
        String name=pkg.toLowerCase(java.util.Locale.ROOT);
        return name.contains("bluetooth") || name.contains("btmusic") || name.contains("a2dpsink");
    }
}
