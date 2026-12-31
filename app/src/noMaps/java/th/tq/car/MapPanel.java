package th.tq.car;

import android.app.AlertDialog;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

final class MapPanel extends MapBase {
    static final boolean LIVE=false;
    private final TextView guide, status;

    MapPanel(HomeActivity host) {
        super(host);
        view.setPadding(a.p(20),a.p(12),a.p(20),a.p(16));
        view.setBackground(a.bg(0xff14292d));
        LinearLayout top=a.row();
        a.flex(top,a.text("Google Maps  ▾",25,v->a.widgets.choose("Maps")),1);
        a.add(top,a.button("นำทาง ↗",v->search()),140,58);
        a.add(top,a.image(R.drawable.expand,"ขยาย",v->a.expand("Maps")),64,58);
        a.add(view,top,-1,72);
        guide=a.text("",28,v->{
            if(SessionAccess.navigating()) resumeTrip();
            else if(a.updates.hasMapsBundle) a.updates.unlockMaps();
            else search();
        });
        guide.setSingleLine(false);
        guide.setMaxLines(5);
        guide.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        guide.setBackground(a.bg(0xff075b48));
        guide.setPadding(a.p(18),0,a.p(18),0);
        a.flex(view,guide,1);
        status=a.text("",19,v->access());
        status.setSingleLine(false);
        status.setMaxLines(2);
        a.add(view,status,-1,86);
        a.add(view,a.button("เปิด Google Maps ↗",v->resumeTrip()),-1,76);
    }

    void tick() {
        if(view.getParent()==null) return;
        boolean enabled=a.prefs.getBoolean("mapsBanner",false);
        String line=enabled?SessionAccess.instruction:null;
        guide.setText(line!=null?line:a.updates.hasMapsBundle?"แตะเพื่อติดตั้ง Google Maps สด\nใช้รหัสหรือไฟล์ maps-unlock.txt":
                "รุ่น Public • ไม่มีแผนที่สด\nเปิดนำทางในแอป Google Maps");
        status.setText(!enabled?"แตะเพื่อแสดงคำเลี้ยวจาก Google Maps":!SessionAccess.connected()?
                "แตะเพื่ออนุญาตอ่านการแจ้งเตือน":line==null?"รอข้อมูลนำทางจาก Google Maps":"กำลังนำทาง • Google Maps");
    }

    private void access() {
        if(a.prefs.getBoolean("mapsBanner",false)) {
            if(!SessionAccess.connected()) a.notificationAccess();
            else a.open("Maps");
            return;
        }
        new AlertDialog.Builder(a).setTitle("แสดงคำเลี้ยวบน Home")
            .setMessage("ใช้สิทธิ์อ่านการแจ้งเตือนเพื่อแสดงคำเลี้ยว Google Maps และข้อมูลเพลงในหน่วยความจำ ไม่เก็บประวัติ")
            .setPositiveButton("เปิดใช้",(d,i)->{
                a.prefs.edit().putBoolean("mapsBanner",true).apply();
                SessionAccess.refresh();
                if(!SessionAccess.connected()) a.notificationAccess();
            }).setNegativeButton("ยกเลิก",null).show();
    }

}
