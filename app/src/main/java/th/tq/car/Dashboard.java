package th.tq.car;

import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.InputStream;

final class Dashboard {
    static final int PICK_IMAGE=701;
    private final HomeActivity a;
    final FrameLayout view;
    private final LakeWallpaper backdrop;
    private final ImageView play,pause;
    private final TextView title;
    private final LinearLayout apps;
    private int request;

    Dashboard(HomeActivity host) {
        a=host;
        view=new FrameLayout(a);
        backdrop=new LakeWallpaper(a);
        backdrop.setOnLongClickListener(v->{ wallpaperMenu();return true; });
        view.addView(backdrop,-1,-1);
        View shade=new View(a);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x11041525,0,0x98041629}));
        view.addView(shade,-1,-1);
        FrameLayout.LayoutParams badge=new FrameLayout.LayoutParams(-2,a.p(64),Gravity.TOP|Gravity.END);
        badge.setMargins(0,a.p(18),a.p(24),0);
        view.addView(a.maintenance.badge,badge);
        LinearLayout bottom=a.row();
        bottom.setPadding(a.p(24),0,a.p(24),a.p(20));
        view.addView(bottom,new FrameLayout.LayoutParams(-1,a.p(138),Gravity.BOTTOM));
        LinearLayout player=a.row();
        player.setBackground(a.bg(0xe00b2539));
        ImageView previous=a.image(R.drawable.next,"ก่อนหน้า",v->a.media.key(KeyEvent.KEYCODE_MEDIA_PREVIOUS));
        previous.setRotation(180);
        title=a.text("เพลง / Bluetooth",22,v->a.media.openInfo());
        title.setOnLongClickListener(v->{a.media.spd.open();return true;});
        title.setSingleLine(false);
        title.setMaxLines(2);
        title.setPadding(a.p(14),0,a.p(4),0);
        a.flex(player,title,1);
        a.add(player,previous,68,90);
        play=a.image(R.drawable.play,"เล่นเพลง",v->a.media.key(KeyEvent.KEYCODE_MEDIA_PLAY));
        pause=a.image(R.drawable.pause,"พักเพลง",v->a.media.key(KeyEvent.KEYCODE_MEDIA_PAUSE));
        play.setBackground(a.bg(0xff14586a));
        pause.setBackground(a.bg(0xff14586a));
        a.add(player,play,72,72);
        a.add(player,new View(a),6,1);
        a.add(player,pause,72,72);
        a.add(player,a.image(R.drawable.next,"ถัดไป",v->a.media.key(KeyEvent.KEYCODE_MEDIA_NEXT)),68,90);
        a.flex(bottom,player,39);
        a.flex(bottom,new View(a),18);
        apps=a.row();
        apps.setBackground(a.bg(0xe00b2539));
        a.flex(bottom,apps,43);
        String uri=a.prefs.getString("wallpaper",null);
        int mode=a.prefs.getInt("lakeMode",0);
        if(uri!=null || mode==3) {
            backdrop.setImageResource(R.drawable.twilight);
            if(uri!=null) load(Uri.parse(uri));
        } else backdrop.mode(true,mode==0);
    }

    void tick() { backdrop.tick(); }

    void song(CharSequence track,PlaybackPriority.Controls controls) {
        title.setText(track);
        play.setVisibility(controls==PlaybackPriority.Controls.PAUSE?View.GONE:View.VISIBLE);
        pause.setVisibility(controls==PlaybackPriority.Controls.PLAY?View.GONE:View.VISIBLE);
    }

    void shortcuts() {
        apps.removeAllViews();
        for(int i=4;i<8;i++) {
            int slot=i;
            ComponentName component=a.shortcut(slot);
            LinearLayout item=a.column();
            if(component!=null) {
                ImageView icon=new ImageView(a);
                String label=a.shortcutLabel(slot,icon);
                a.add(item,icon,60,60);
                a.add(item,a.centered(label,16,null),-1,32);
            } else {
                a.add(item,a.centered("+",36,null),-1,58);
                a.add(item,a.centered("เลือกแอป",16,null),-1,32);
            }
            item.setOnClickListener(v->{
                if(component==null || !a.launch(Intent.makeMainActivity(component))) a.mapShortcut(slot,false);
            });
            item.setOnLongClickListener(v->{a.mapShortcut(slot,false);return true;});
            a.flex(apps,item,1);
        }
    }

    void wallpaperMenu() {
        a.choose("ภาพพื้นหลัง • ตามเวลาบนจอรถ",new String[]{
                "ทะเลสาบ 4 ช่วงเวลา • เคลื่อนไหว",
                "ทะเลสาบ 4 ช่วงเวลา • ภาพนิ่ง",
                "เลือกรูปจากเครื่อง","ภูเขายามเย็น • ภาพเดิม"},i->{
            if(i==2) {
                Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
                try { a.startActivityForResult(pick,PICK_IMAGE); }
                catch(android.content.ActivityNotFoundException ex) { a.message("ไม่พบตัวเลือกรูปภาพ"); }
            } else {
                request++;
                a.prefs.edit().putInt("lakeMode",i).apply();
                backdrop.mode(i!=3,i==0);
                if(i==3) backdrop.setImageResource(R.drawable.twilight);
                save(null);
            }
        });
    }

    private void save(Uri uri) {
        String old=a.prefs.getString("wallpaper",null);
        String value=uri==null?null:uri.toString();
        a.prefs.edit().putString("wallpaper",value).apply();
        if(old!=null && !old.equals(value)) {
            try { a.getContentResolver().releasePersistableUriPermission(Uri.parse(old),Intent.FLAG_GRANT_READ_URI_PERMISSION); }
            catch(SecurityException ignored) { }
        }
    }

    void load(Uri uri) {
        int id=++request;
        new Thread(()->{
            try {
                BitmapFactory.Options opts=new BitmapFactory.Options();
                opts.inJustDecodeBounds=true;
                try(InputStream in=a.getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(in,null,opts); }
                opts.inJustDecodeBounds=false;
                opts.inSampleSize=1;
                while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>2560) opts.inSampleSize*=2;
                Bitmap bitmap;
                try(InputStream in=a.getContentResolver().openInputStream(uri)) { bitmap=BitmapFactory.decodeStream(in,null,opts); }
                if(bitmap==null) throw new java.io.IOException();
                a.runOnUiThread(()->{
                    if(a.isDestroyed() || id!=request) return;
                    try {
                        a.getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        save(uri);
                        backdrop.mode(false,false);
                        backdrop.setImageBitmap(bitmap);
                    } catch(SecurityException denied) { a.message("ไม่สามารถใช้รูปนี้ได้"); }
                });
            } catch(Exception ex) { a.runOnUiThread(()->a.message("เปิดรูปไม่ได้ กรุณาเลือกรูปใหม่")); }
        }).start();
    }
}
