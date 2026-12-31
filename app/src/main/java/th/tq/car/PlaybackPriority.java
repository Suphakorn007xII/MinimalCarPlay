package th.tq.car;

final class PlaybackPriority {
    static int rank(boolean playing, boolean preferred, boolean current) {
        // Keep the same player through pause/buffering, but never over a playing one.
        return (playing ? 4 : 0) + (current ? 2 : 0) + (preferred ? 1 : 0);
    }
}
