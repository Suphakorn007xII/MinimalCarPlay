package th.tq.car;

import android.app.AlertDialog;
import android.content.ComponentName;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.KeyEvent;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.List;
import java.util.Locale;

final class MediaPanel {
    final HomeActivity a;
    final LinearLayout view;
    private final ImageView art, play, providerIcon;
    private final TextView title, artist, times, provider;
    private final SeekBar seek;
    private final MediaSessionManager manager;
    private MediaController current;
    private boolean dragging,access;
    private final MediaSessionManager.OnActiveSessionsChangedListener listener = this::select;
    private final MediaController.Callback callback = new MediaController.Callback() {
        @Override public void onMetadataChanged(MediaMetadata metadata) { update(); }
        @Override public void onPlaybackStateChanged(PlaybackState state) { progress(); }
        @Override public void onSessionDestroyed() { select(null); }
    };

    MediaPanel(HomeActivity host) {
        a = host;
        manager = a.getSystemService(MediaSessionManager.class);
        view = a.column();
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xff533540, 0xff1c1d25});
        bg.setCornerRadius(a.p(24));
        view.setBackground(bg);
        view.setPadding(a.p(22), a.p(6), a.p(22), a.p(12));
        LinearLayout top = a.row();
        providerIcon=a.image(R.drawable.spotify,"เลือกวิดเจ็ตเพลง",v -> a.widgets.choose("เพลง"));
        provider=a.text("",20,v -> a.widgets.choose("เพลง"));
        provider.setOnLongClickListener(v -> {
            String[] apps={"Spotify","YouTube Music"};
            a.choose("แอปเพลง",apps,i -> {
                a.prefs.edit().putString("musicProvider",apps[i]).apply();
                refreshSource();
                a.home();
            });
            return true;
        });
        a.add(top,providerIcon,56,56);
        a.flex(top,provider,1);
        a.add(top,a.text("คิวเพลง",18,v -> queue()),88,56);
        a.add(top, a.image(R.drawable.expand, "ขยายเพลง", v -> a.expand("เพลง")), 56, 56);
        a.add(view, top, -1, 62);
        art = a.image(R.drawable.sunset, "เล่นหรือพัก", v -> key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
        art.setScaleType(ImageView.ScaleType.FIT_CENTER);
        a.flex(view, art, 1);
        title = a.text("", 27, v -> queue());
        artist = a.text("", 19, v -> {
            if(!access) a.system(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
            else queue();
        });
        artist.setTextColor(0xffd0c3cb);
        a.add(view, title, -1, 44);
        a.add(view, artist, -1, 35);
        seek = new SeekBar(a);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar, int pos, boolean user) {}
            public void onStartTrackingTouch(SeekBar bar) { dragging = true; }
            public void onStopTrackingTouch(SeekBar bar) {
                dragging = false;
                if (current != null) current.getTransportControls().seekTo(bar.getProgress());
            }
        });
        a.add(view, seek, -1, 40);
        times = a.text("", 16, null);
        a.add(view, times, -1, 26);
        LinearLayout controls = a.row();
        ImageView back = a.image(R.drawable.next, "เพลงก่อนหน้า", v -> key(KeyEvent.KEYCODE_MEDIA_PREVIOUS));
        back.setRotation(180);
        a.flex(controls, back, 1);
        play = a.image(R.drawable.play, "เล่นหรือพัก", v -> key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
        play.setBackground(a.bg(0xff85485a));
        a.add(controls, play, 74, 70);
        a.flex(controls, a.image(R.drawable.next, "เพลงถัดไป", v -> key(KeyEvent.KEYCODE_MEDIA_NEXT)), 1);
        a.add(view, controls, -1, 76);
        refreshSource();
    }

    void refreshSource() {
        String name=a.musicName();
        provider.setText(name+"  ▾");
        try { providerIcon.setImageDrawable(a.getPackageManager().getApplicationIcon(a.packageFor(name))); }
        catch(android.content.pm.PackageManager.NameNotFoundException missing) {
            providerIcon.setImageResource(name.equals("Spotify")?R.drawable.spotify:R.drawable.yt);
        }
        if(access) {
            try { select(manager.getActiveSessions(new ComponentName(a,SessionAccess.class)));return; }
            catch(SecurityException denied) { access=false; }
        }
        select(null);
    }

    void start() {
        ComponentName name = new ComponentName(a, SessionAccess.class);
        try {
            manager.addOnActiveSessionsChangedListener(listener, name);
            access=true;
            select(manager.getActiveSessions(name));
        } catch (SecurityException denied) { access=false;select(null); }
    }

    void stop() {
        manager.removeOnActiveSessionsChangedListener(listener);
        if (current != null) current.unregisterCallback(callback);
        current = null;
    }

    private void select(List<MediaController> sessions) {
        if (current != null) current.unregisterCallback(callback);
        current = null;
        String source=a.packageFor(a.musicName());
        if (sessions != null) for (MediaController candidate : sessions) {
            if (source.equals(candidate.getPackageName())) { current=candidate;break; }
        }
        if (current != null) current.registerCallback(callback);
        update();
    }

    private void update() {
        MediaMetadata data = current == null ? null : current.getMetadata();
        title.setText(data == null ? "เลือกเพลง / เล่นต่อ" : data.getDescription().getTitle());
        artist.setText(!access ? "แตะเพื่ออนุญาตการแสดงข้อมูลเพลง" :
                data == null ? "ยังไม่มีเพลง • แตะชื่อแอปเพื่อเลือกวิดเจ็ต" : data.getDescription().getSubtitle());
        Bitmap cover = data == null ? null : data.getDescription().getIconBitmap();
        if (cover == null) art.setImageResource(R.drawable.sunset);
        else art.setImageBitmap(cover);
        long duration = data == null ? 0 : data.getLong(MediaMetadata.METADATA_KEY_DURATION);
        seek.setMax((int)Math.max(0, Math.min(Integer.MAX_VALUE, duration)));
        progress();
    }

    private String format(long ms) {
        return String.format(Locale.US, "%d:%02d", ms / 60000, ms / 1000 % 60);
    }

    void progress() {
        PlaybackState state = current == null ? null : current.getPlaybackState();
        boolean active = state != null && state.getState() == PlaybackState.STATE_PLAYING;
        play.setImageResource(active ? R.drawable.pause : R.drawable.play);
        seek.setEnabled(state != null && seek.getMax() > 0 && (state.getActions() & PlaybackState.ACTION_SEEK_TO) != 0);
        if (dragging) return;
        long pos = state == null ? 0 : state.getPosition();
        if (active && state.getLastPositionUpdateTime() > 0)
            pos += (long)((SystemClock.elapsedRealtime() - state.getLastPositionUpdateTime()) * state.getPlaybackSpeed());
        seek.setProgress((int)Math.max(0, Math.min(pos, seek.getMax())));
        times.setText(seek.getMax() == 0 ? "" : format(seek.getProgress()) + "  /  " + format(seek.getMax()));
    }

    private boolean supports(long action) {
        PlaybackState state=current==null?null:current.getPlaybackState();
        return state!=null && (state.getActions()&action)!=0;
    }

    private void queue() {
        if(current==null) { inactive();return; }
        MediaController session=current;
        List<MediaSession.QueueItem> items=session.getQueue();
        if(items!=null && !items.isEmpty() && supports(PlaybackState.ACTION_SKIP_TO_QUEUE_ITEM)) {
            String[] labels=new String[items.size()];
            for(int i=0;i<items.size();i++) labels[i]=String.valueOf(items.get(i).getDescription().getTitle());
            a.choose("คิวเพลง • "+a.musicName(),labels,i->{
                if(session==current) session.getTransportControls().skipToQueueItem(items.get(i).getQueueId());
            });
        } else if(supports(PlaybackState.ACTION_PLAY_FROM_SEARCH)) {
            EditText input=new EditText(a);
            input.setHint("ชื่อเพลงหรือศิลปิน");input.setSingleLine();
            new AlertDialog.Builder(a).setTitle("เล่นจาก "+a.musicName()).setView(input)
                .setPositiveButton("เล่น",(d,i)->{
                    String query=input.getText().toString().trim();
                    if(session==current && !query.isEmpty()) playSearch(query);
                }).setNegativeButton("ยกเลิก",null).show();
        } else {
            a.choose("แอปไม่แชร์คิวเพลง",new String[]{"เพลงก่อนหน้า","เล่น / พัก","เพลงถัดไป","เลือกวิดเจ็ต"},i->{
                if(i==3) a.widgets.choose("เพลง");
                else key(new int[]{KeyEvent.KEYCODE_MEDIA_PREVIOUS,KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                        KeyEvent.KEYCODE_MEDIA_NEXT}[i]);
            });
        }
    }

    boolean playSearch(String query) {
        if(!supports(PlaybackState.ACTION_PLAY_FROM_SEARCH)) return false;
        current.getTransportControls().playFromSearch(query,null);
        return true;
    }

    private void inactive() {
        String[] choices={"เล่นต่อจากแอปล่าสุดของระบบ","เลือกวิดเจ็ต "+a.musicName(),
                "เปิด "+a.musicName()+" ครั้งแรก ↗","อนุญาตข้อมูลเพลง"};
        a.choose(access?"ยังไม่มีเซสชันเพลง • "+a.musicName():"ยังไม่ได้อนุญาตข้อมูลเพลง",choices,i->{
            if(i==0) dispatch(KeyEvent.KEYCODE_MEDIA_PLAY);
            if(i==1) a.widgets.choose("เพลง");
            if(i==2) a.open(a.musicName());
            if(i==3) a.system(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
        });
    }

    void key(int code) {
        if(current==null) {
            if(!access && a.getSystemService(AudioManager.class).isMusicActive()) dispatch(code);
            else if(code!=KeyEvent.KEYCODE_MEDIA_PAUSE) inactive();
            return;
        }
        PlaybackState state=current.getPlaybackState();
        MediaController.TransportControls controls=current.getTransportControls();
        if(code==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            code=state!=null && state.getState()==PlaybackState.STATE_PLAYING?
                    KeyEvent.KEYCODE_MEDIA_PAUSE:KeyEvent.KEYCODE_MEDIA_PLAY;
        switch(code) {
            case KeyEvent.KEYCODE_MEDIA_NEXT:controls.skipToNext();break;
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:controls.skipToPrevious();break;
            case KeyEvent.KEYCODE_MEDIA_PLAY:controls.play();break;
            case KeyEvent.KEYCODE_MEDIA_PAUSE:controls.pause();break;
        }
    }

    private void dispatch(int code) {
        AudioManager audio = a.getSystemService(AudioManager.class);
        audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
    }
}
