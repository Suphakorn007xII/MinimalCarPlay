package th.tq.car;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.widget.EditText;
import android.widget.LinearLayout;

abstract class MapBase {
    static final int LOCATION_REQUEST=802;
    final HomeActivity a;
    final LinearLayout view;
    private boolean returnToPair;

    MapBase(HomeActivity host) {
        a=host;
        view=a.column();
    }

    abstract void tick();
    void visible(boolean shown) {}
    void permissionResult() {}
    void lowMemory() {}
    void destroy() {}
    boolean clearRoute() { return false; }

    boolean consumeReturn() {
        boolean requested=returnToPair;
        returnToPair=false;
        return requested;
    }

    void resumeTrip() {
        if(SessionAccess.openTrip()) return;
        a.open("Maps");
    }

    void search() {
        EditText input=new EditText(a);
        input.setHint("ชื่อสถานที่หรือที่อยู่");input.setSingleLine();
        new AlertDialog.Builder(a).setTitle("เลือกปลายทางใน Google Maps").setView(input)
            .setMessage("ตรวจจุดหมายและกดเริ่มใน Google Maps เพื่อใช้เสียงและหาเส้นทางใหม่")
            .setPositiveButton("ไป Google Maps ↗",(d,i)->navigate(input.getText().toString()))
            .setNegativeButton("ยกเลิก",null).show();
    }

    void start(String query) {
        if(query.isEmpty()) { a.open("Maps");return; }
        navigate(query);
    }

    final void navigate(String input) {
        TripTarget target;
        try { target=new TripTarget(input); }
        catch(IllegalArgumentException invalid) { a.message("ระบุชื่อสถานที่หรือพิกัดที่ถูกต้อง");return; }
        // Free text can resolve to a different branch. Show the route for review before driving.
        Uri review=Uri.parse("https://www.google.com/maps/dir/").buildUpon()
                .appendQueryParameter("api","1").appendQueryParameter("travelmode","driving")
                .appendQueryParameter("destination",target.label).build();
        Uri uri=target.coordinates?Uri.parse("google.navigation:q="+target.label+"&mode=d"):review;
        String pkg=a.packageFor("Maps");
        if(a.launch(new Intent(Intent.ACTION_VIEW,uri).setPackage(pkg)) ||
                (target.coordinates && a.launch(new Intent(Intent.ACTION_VIEW,review).setPackage(pkg)))) {
            clearRoute();
            returnToPair=true;
            return;
        }
        new AlertDialog.Builder(a).setTitle("เปิดแอป Google Maps ไม่ได้")
            .setMessage("ตรวจว่าได้ติดตั้งและเปิดใช้งาน Google Maps บนจอรถ เว็บไซต์ใช้ดูเส้นทางได้ แต่อาจไม่มีเสียงหรือการหาเส้นทางใหม่")
            .setPositiveButton("ดูเส้นทางบนเว็บ",(d,i)->a.url(review.toString()))
            .setNeutralButton("Play Store",(d,i)->a.url("https://play.google.com/store/apps/details?id="+pkg))
            .setNegativeButton("ปิด",null).show();
    }
}
