package th.tq.car;

import static th.tq.car.PlaybackPriority.rank;

public final class PlaybackCheck {
    public static void main(String[] args) {
        // Spotify is selected and paused while YouTube Music starts playing.
        assert rank(true,false,false)>rank(false,true,true);
        // Buffering after a skip must not switch the UI back to paused Spotify.
        assert rank(false,false,true)>rank(false,true,false);
        // Two sessions playing on first launch: use the configured provider.
        assert rank(true,true,false)>rank(true,false,false);
        assert rank(false,false,false)==0;
        System.out.println("Playback selection checks passed");
    }
}
