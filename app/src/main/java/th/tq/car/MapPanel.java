package th.tq.car;

import android.app.AlertDialog;
import android.content.Intent;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

final class MapPanel {
    final LinearLayout view;
    private final HomeActivity a;
    private final TextView guide, status;

    MapPanel(HomeActivity host) {
        a=host;
        view=a.column();
        view.setPadding(a.p(20),a.p(12),a.p(20),a.p(16));
        view.setBackground(a.bg(0xff14292d));
        LinearLayout top=a.row();
        a.flex(top,a.text("Google Maps  ▾",25,v->a.widgets.choose("Maps")),1);
        a.add(top,a.button("ค้นหา",v->search()),120,58);
        a.add(top,a.image(R.drawable.expand,"ขยาย",v->a.expand("Maps")),64,58);
        a.add(view,top,-1,72);
        guide=a.text("",32,v->start(""));
        guide.setSingleLine(false);
        guide.setMaxLines(5);
        guide.setGravity(Gravity.CENTER);
        guide.setBackground(a.bg(0xff075b48));
        guide.setPadding(a.p(18),0,a.p(18),0);
        a.flex(view,guide,1);
        status=a.text("",19,v->access());
        status.setSingleLine(false);
        status.setMaxLines(2);
        a.add(view,status,-1,86);
        a.add(view,a.button("Google Maps + เพลง",v->start("")),-1,76);
    }

    void tick() {
        if(view.getParent()==null) return;
        boolean enabled=a.prefs.getBoolean("mapsBanner",false);
        String line=enabled?SessionAccess.instruction:null;
        guide.setText(line==null?"ไปที่ไหน?":line);
        status.setText(!enabled?"แตะเพื่อแสดงคำเลี้ยวจาก Google Maps":!SessionAccess.connected()?
                "แตะเพื่ออนุญาตอ่านการแจ้งเตือน":line==null?"รอข้อมูลนำทางจาก Google Maps":"กำลังนำทาง • Google Maps");
    }

    private void access() {
        if(a.prefs.getBoolean("mapsBanner",false)) {
            if(!SessionAccess.connected()) a.system(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
            else a.open("Maps");
            return;
        }
        new AlertDialog.Builder(a).setTitle("แสดงคำเลี้ยวบน Home")
            .setMessage("ใช้สิทธิ์อ่านการแจ้งเตือนเพื่อแสดงคำเลี้ยว Google Maps และข้อมูลเพลงในหน่วยความจำ ไม่เก็บประวัติ")
            .setPositiveButton("เปิดใช้",(d,i)->{
                a.prefs.edit().putBoolean("mapsBanner",true).apply();
                SessionAccess.refresh();
                if(!SessionAccess.connected()) a.system(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
            }).setNegativeButton("ยกเลิก",null).show();
    }

    private void search() {
        EditText input=new EditText(a);
        input.setHint("ชื่อสถานที่หรือที่อยู่");input.setSingleLine();
        new AlertDialog.Builder(a).setTitle("นำทางด้วย Google Maps").setView(input)
            .setPositiveButton("นำทาง",(d,i)->start(input.getText().toString().trim()))
            .setNegativeButton("ยกเลิก",null).show();
    }

    void start(String query) {
        if(a.getPackageManager().getLaunchIntentForPackage(a.packageFor("Maps"))==null) {
            a.open("Maps");return;
        }
        a.launch(new Intent(a,MusicActivity.class).putExtra("destination",query)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP));
    }
}
