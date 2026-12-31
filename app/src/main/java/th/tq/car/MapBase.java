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

    void search() {
        EditText input=new EditText(a);
        input.setHint("ชื่อสถานที่หรือที่อยู่");input.setSingleLine();
        new AlertDialog.Builder(a).setTitle("นำทางในแอป Google Maps").setView(input)
            .setPositiveButton("เปิดนำทาง ↗",(d,i)->start(input.getText().toString().trim()))
            .setNegativeButton("ยกเลิก",null).show();
    }

    void start(String query) {
        if(query.isEmpty()) { a.open("Maps");return; }
        Intent route=new Intent(Intent.ACTION_VIEW,Uri.parse("google.navigation:q="+Uri.encode(query)+"&mode=d"));
        if(!a.launch(route.setPackage(a.packageFor("Maps")))) a.message("เปิด Google Maps ไม่ได้");
    }
}
