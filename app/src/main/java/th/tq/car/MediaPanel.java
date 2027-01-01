package th.tq.car;

import android.app.AlertDialog;
import android.app.Notification;
import android.content.ComponentName;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.SystemClock;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.List;
import java.util.Locale;

final class MediaPanel {
    final HomeActivity a;
    final FrameLayout view;
    private final ImageView art, play, pause, providerIcon;
    private final TextView title, artist, times, provider;
    private final SeekBar seek;
    private final MediaSessionManager manager;
    final SpdAudio spd;
    private boolean sessionsReadable;
    private MediaController current;
    private MediaController bluetooth;
    private CharSequence trackName;
    private int sessionCount;
    private boolean fromNote;
    private boolean dragging,access,started;
    private String shown;
    private StatusBarNotification lastNote;
    private Bitmap lastCover;
    private final MediaController.Callback callback = new MediaController.Callback() {
        @Override public void onMetadataChanged(MediaMetadata metadata) { update(); }
        @Override public void onPlaybackStateChanged(PlaybackState state) { update(); }
        @Override public void onSessionDestroyed() { poll(); }
    };

    MediaPanel(HomeActivity host) {
        a = host;
        spd=new SpdAudio(host);
        manager = a.getSystemService(MediaSessionManager.class);
        view = new FrameLayout(a);
        view.setBackground(a.bg(0xff1c1d25));
        view.setClipToOutline(true);
        art = a.image(R.drawable.sunset, "เล่นเพลง", null);
        art.setPadding(0,0,0,0);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        view.addView(art,-1,-1);
        View shade=new View(a);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0xa0091425,0x18051628,0x55041531,0xe10a1936,0xfa0a1630}));
        view.addView(shade,-1,-1);
        LinearLayout body=a.column();
        body.setPadding(a.p(22),a.p(8),a.p(22),a.p(18));
        view.addView(body,-1,-1);
        LinearLayout top = a.row();
        providerIcon=a.image(R.drawable.spotify,"เลือกเพลง",v -> chooseMusic());
        provider=a.text("",20,v -> chooseMusic());
        provider.setOnLongClickListener(v -> {
            String[] apps={"Spotify","YouTube Music"};
            a.choose("แอปเพลง",apps,i -> {
                a.prefs.edit().putString("musicProvider",apps[i]).apply();
                refreshSource();
                a.fullPanel("เพลง");
            });
            return true;
        });
        a.add(top,providerIcon,56,56);
        a.flex(top,provider,1);
        a.add(top,a.text("คิวเพลง",18,v -> queue()),88,56);
        a.add(top,a.image(R.drawable.expand,"ขยายเพลง",v->a.expand("เพลง")),56,56);
        a.add(body, top, -1, 62);
        a.flex(body,new View(a),1);
        title = a.text("", 29, v -> {
            if(!access) a.notificationAccess();
            else queue();
        });
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        title.setShadowLayer(6,0,2,0xbb000000);
        artist = a.text("", 19, v -> {
            if(!access) a.notificationAccess();
            else queue();
        });
        artist.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        artist.setTextColor(0xffe0e9ff);
        a.add(body, title, -1, 46);
        a.add(body, artist, -1, 36);
        seek = new SeekBar(a);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar, int pos, boolean user) {}
            public void onStartTrackingTouch(SeekBar bar) { dragging = true; }
            public void onStopTrackingTouch(SeekBar bar) {
                dragging = false;
                if (current != null) current.getTransportControls().seekTo(bar.getProgress());
            }
        });
        seek.setPadding(a.p(8),0,a.p(8),0);
        seek.setProgressTintList(android.content.res.ColorStateList.valueOf(0xffdae6ff));
        seek.setThumbTintList(android.content.res.ColorStateList.valueOf(0xffffffff));
        LinearLayout timeline=a.row();
        a.flex(timeline,seek,1);
        times = a.text("", 15, null);
        a.add(timeline,times,120,-1);
        a.add(body,timeline,-1,44);
        LinearLayout controls = a.row();
        ImageView back = a.image(R.drawable.next, "เพลงก่อนหน้า", v -> key(KeyEvent.KEYCODE_MEDIA_PREVIOUS));
        back.setRotation(180);
        a.flex(controls, back, 1);
        play = a.image(R.drawable.play, "เล่นเพลง", v -> key(KeyEvent.KEYCODE_MEDIA_PLAY));
        pause = a.image(R.drawable.pause, "พักเพลง", v -> key(KeyEvent.KEYCODE_MEDIA_PAUSE));
        GradientDrawable circle=new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);circle.setColor(0xfff3f7ff);
        play.setBackground(circle);play.setColorFilter(0xff14234c);
        play.setPadding(a.p(18),a.p(18),a.p(18),a.p(18));
        a.add(controls, play, 80, 80);
        GradientDrawable pauseCircle=new GradientDrawable();
        pauseCircle.setShape(GradientDrawable.OVAL);pauseCircle.setColor(0xfff3f7ff);
        pause.setBackground(pauseCircle);
        pause.setColorFilter(0xff14234c);
        pause.setPadding(a.p(18),a.p(18),a.p(18),a.p(18));
        a.add(controls,pause,80,80);
        art.setOnClickListener(v->{
            if(play.getVisibility()==View.VISIBLE) play.performClick();
            else pause.performClick();
        });
        a.flex(controls, a.image(R.drawable.next, "เพลงถัดไป", v -> key(KeyEvent.KEYCODE_MEDIA_NEXT)), 1);
        a.add(body, controls, -1, 88);
        refreshSource();
    }

    private void chooseMusic() {
        a.widgets.choose("เพลง");
    }

    private void showProvider(String name) {
        showProvider(name,current==null?a.packageFor(name):current.getPackageName());
    }

    private void showProvider(String name,String pkg) {
        if(name.equals(shown)) return;
        shown=name;
        provider.setText(name+"  ▾");
        try { providerIcon.setImageDrawable(a.getPackageManager().getApplicationIcon(pkg)); }
        catch(android.content.pm.PackageManager.NameNotFoundException missing) {
            providerIcon.setImageResource(name.equals("Spotify")?R.drawable.spotify:R.drawable.yt);
        }
    }

    void refreshSource() {
        if(started) poll();
        else showProvider(a.musicName());
    }

    void start() { started=true;poll(); }

    void stop() {
        started=false;
        spd.disconnect();
        if (current != null) current.unregisterCallback(callback);
        current = null;bluetooth=null;
    }

    void openInfo() {
        if(!access) a.notificationAccess();
        else if(TextUtils.isEmpty(trackName)) diagnostics();
        else a.fullPanel("เพลง");
    }

    void diagnostics() { spd.show(); }

    String statusReport() {
        poll();
        StatusBarNotification note=SessionAccess.song(null,null);
        PlaybackState state=current==null?null:current.getPlaybackState();
        return "บริการอ่านการแจ้งเตือน: "+(SessionAccess.connected()?"เชื่อมต่อ":"ไม่เชื่อมต่อ")+
                "\nเครื่องเล่นที่ Android รายงาน: "+(sessionsReadable?String.valueOf(sessionCount):"ไม่มีสิทธิ์อ่าน")+
                "\nเครื่องเล่นที่เลือก: "+(current==null?"ไม่พบ":current.getPackageName())+
                "\nแจ้งเตือนเพลงล่าสุด: "+(note==null?"ไม่พบ":note.getPackageName())+
                "\nชื่อเพลง: "+(TextUtils.isEmpty(trackName)?"ไม่พบ":fromNote?"จากการแจ้งเตือน":"จากเครื่องเล่น")+
                "\nสถานะ / คำสั่งที่รองรับ: "+(state==null?"ไม่พบ":state.getState()+" / "+state.getActions());
    }

    void resumeBluetooth() {
        if(!started) return;
        poll();
        AudioManager audio=a.getSystemService(AudioManager.class);
        if(audio.getMode()!=AudioManager.MODE_NORMAL || audio.isMusicActive() || bluetooth==null) return;
        PlaybackState state=bluetooth.getPlaybackState();
        if(state==null || state.getState()!=PlaybackState.STATE_PAUSED) return;
        PlaybackState foreground=current==null?null:current.getPlaybackState();
        if(foreground!=null && foreground.getState()!=PlaybackState.STATE_PAUSED) return;
        bluetooth.getTransportControls().play();
    }

    // Playback can move between two existing sessions without a session-list callback.
    void poll() {
        if(!started) return;
        String preferred=a.musicName();
        String name=preferred;
        MediaController best=null;
        bluetooth=null;
        sessionCount=0;
        sessionsReadable=false;
        int score=0;
        try {
            List<MediaController> sessions=manager.getActiveSessions(new ComponentName(a,SessionAccess.class));
            sessionCount=sessions.size();
            sessionsReadable=true;
            access=true;
            for(MediaController candidate:sessions) {
                String pkg=candidate.getPackageName();
                String app=pkg.equals(a.packageFor("YouTube Music"))?"YouTube Music":
                        pkg.equals(a.packageFor("Spotify"))?"Spotify":pkg.equals(a.packageFor("YouTube"))?"YouTube":null;
                PlaybackState state=candidate.getPlaybackState();
                int mode=state==null?PlaybackState.STATE_NONE:state.getState();
                boolean playing=mode==PlaybackState.STATE_PLAYING;
                boolean pending=mode==PlaybackState.STATE_BUFFERING || mode==PlaybackState.STATE_CONNECTING ||
                        mode==PlaybackState.STATE_SKIPPING_TO_NEXT || mode==PlaybackState.STATE_SKIPPING_TO_PREVIOUS;
                boolean same=current!=null && current.getSessionToken().equals(candidate.getSessionToken());
                int rank=PlaybackPriority.rank(playing,pending,mode==PlaybackState.STATE_PAUSED,same,preferred.equals(app));
                if(mode==PlaybackState.STATE_NONE) {
                    MediaMetadata metadata=candidate.getMetadata();
                    if(metadata!=null && !TextUtils.isEmpty(metadata.getDescription().getTitle())) rank=1;
                }
                if(rank>0 && bluetooth==null && PlaybackPriority.bluetooth(pkg)) bluetooth=candidate;
                if(rank<=score) continue;
                if(app==null) {
                    if(PlaybackPriority.bluetooth(pkg)) app="Bluetooth";
                    else if(same) app=shown;
                    else try {
                        android.content.pm.PackageManager pm=a.getPackageManager();
                        app=pm.getApplicationLabel(pm.getApplicationInfo(pkg,0)).toString();
                    } catch(android.content.pm.PackageManager.NameNotFoundException missing) { app="สื่อระบบ"; }
                }
                best=candidate;score=rank;name=app;
            }
        } catch(SecurityException denied) { access=false;bluetooth=null;best=null; }
        // A dormant local player can outlive a switch to a notification-only BT receiver.
        if(best!=null && score<8) {
            StatusBarNotification latest=SessionAccess.song(null,null);
            if(latest!=null && PlaybackPriority.bluetooth(latest.getPackageName()) &&
                    !latest.getPackageName().equals(best.getPackageName()) &&
                    a.getSystemService(AudioManager.class).isMusicActive()) best=null;
        }
        if(best==null && !SessionAccess.connected()) access=false;
        if(spd.controller!=null && score<8) {
            PlaybackState state=spd.controller.getPlaybackState();
            if(best==null || (state!=null && state.getState()==PlaybackState.STATE_PLAYING)) {
                best=spd.controller;
                name="SPD • "+best.getPackageName();
                access=true;
            }
        }
        if(current==null || best==null || !current.getSessionToken().equals(best.getSessionToken())) {
            if(current!=null) current.unregisterCallback(callback);
            current=best;
            if(current!=null) current.registerCallback(callback);
        }
        if(current!=null || SessionAccess.song(null,null)==null) showProvider(name);
        update();
    }

    private void update() {
        if(!started) return;
        MediaMetadata data = current == null ? null : current.getMetadata();
        StatusBarNotification note=SessionAccess.song(current==null?null:current.getPackageName(),
                current==null?null:current.getSessionToken());
        if(current==null && note!=null) {
            String pkg=note.getPackageName();
            try {
                android.content.pm.PackageManager pm=a.getPackageManager();
                showProvider(pm.getApplicationLabel(pm.getApplicationInfo(pkg,0)).toString(),pkg);
            } catch(android.content.pm.PackageManager.NameNotFoundException missing) { showProvider("สื่อระบบ",pkg); }
        }
        Notification n=note==null?null:note.getNotification();
        CharSequence track=data==null?null:data.getDescription().getTitle();
        if(TextUtils.isEmpty(track) && data!=null) track=data.getText(MediaMetadata.METADATA_KEY_TITLE);
        CharSequence by=data==null?null:data.getDescription().getSubtitle();
        boolean missing=TextUtils.isEmpty(track);
        boolean matches=n!=null && (missing || TextUtils.equals(track,n.extras.getCharSequence(Notification.EXTRA_TITLE)));
        if(matches) {
            if(missing) track=n.extras.getCharSequence(Notification.EXTRA_TITLE);
            if(TextUtils.isEmpty(by)) by=n.extras.getCharSequence(Notification.EXTRA_TEXT);
        }
        boolean permission=!access && n==null;
        fromNote=missing && !TextUtils.isEmpty(track);
        trackName=track;
        title.setText(permission?"แตะเพื่อเปิดสิทธิ์เพลง":TextUtils.isEmpty(track)?"รอชื่อเพลงจากแอป":track);
        artist.setText(permission?"อ่านการแจ้งเตือน • Minimal CarPlay":TextUtils.isEmpty(by)?shown:by);
        Bitmap cover = data == null ? null : data.getDescription().getIconBitmap();
        if(cover!=null && cover.isRecycled()) cover=null;
        if(!matches) note=null;
        if(lastCover!=cover || lastNote!=note) {
            lastCover=cover;lastNote=note;
            if(cover!=null) art.setImageBitmap(cover);
            else if(note!=null && n.getLargeIcon()!=null) art.setImageIcon(n.getLargeIcon());
            else art.setImageResource(R.drawable.sunset);
        }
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
        PlaybackPriority.Controls buttons=PlaybackPriority.controls(active,
                state!=null && state.getState()==PlaybackState.STATE_PAUSED);
        a.dashboard.song(TextUtils.isEmpty(trackName)?"เพลง / Bluetooth":trackName,buttons);
        play.setVisibility(buttons==PlaybackPriority.Controls.PAUSE?View.GONE:View.VISIBLE);
        pause.setVisibility(buttons==PlaybackPriority.Controls.PLAY?View.GONE:View.VISIBLE);
        art.setContentDescription(active?"พักเพลง":"เล่นเพลง");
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
            a.choose("คิวเพลง • "+shown,labels,i->{
                if(session==current) session.getTransportControls().skipToQueueItem(items.get(i).getQueueId());
            });
        } else if(supports(PlaybackState.ACTION_PLAY_FROM_SEARCH)) {
            EditText input=new EditText(a);
            input.setHint("ชื่อเพลงหรือศิลปิน");input.setSingleLine();
            new AlertDialog.Builder(a).setTitle("เล่นจาก "+shown).setView(input)
                .setPositiveButton("เล่น",(d,i)->{
                    String query=input.getText().toString().trim();
                    if(session==current && !query.isEmpty()) playSearch(query);
                }).setNegativeButton("ยกเลิก",null).show();
        } else {
            a.choose("แอปไม่แชร์คิวเพลง",new String[]{"เพลงก่อนหน้า","เล่น","พัก","เพลงถัดไป","เลือกวิดเจ็ต"},i->{
                if(i==4) chooseMusic();
                else key(new int[]{KeyEvent.KEYCODE_MEDIA_PREVIOUS,KeyEvent.KEYCODE_MEDIA_PLAY,KeyEvent.KEYCODE_MEDIA_PAUSE,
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
            if(i==0) key(KeyEvent.KEYCODE_MEDIA_PLAY);
            if(i==1) chooseMusic();
            if(i==2) a.open(a.musicName());
            if(i==3) a.notificationAccess();
        });
    }

    void key(int code) {
        a.cancelAutoPlay();
        poll();
        if(current==null) {
            dispatch(code);
            return;
        }
        PlaybackState state=current.getPlaybackState();
        if(state==null || state.getState()==PlaybackState.STATE_NONE) { dispatch(code);return; }
        MediaController.TransportControls controls=current.getTransportControls();
        if(code==KeyEvent.KEYCODE_MEDIA_PLAY && state.getState()==PlaybackState.STATE_PLAYING) return;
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
