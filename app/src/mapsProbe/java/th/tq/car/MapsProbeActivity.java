package th.tq.car;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.GoogleApiAvailability;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.MapFragment;
import com.google.android.gms.maps.model.LatLng;

public final class MapsProbeActivity extends Activity {
    private TextView status;
    private final Runnable timeout=()->status.setText(
            "ยังไม่ยืนยันผล • ถ้าแผนที่ว่าง ตรวจอินเทอร์เน็ต, Maps SDK for Android, Billing และข้อจำกัดคีย์");

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        LinearLayout bar=new LinearLayout(this);
        status=new TextView(this);
        status.setGravity(Gravity.CENTER);
        status.setTextSize(16);
        status.setText("กำลังโหลดแผนที่กรุงเทพฯ • ไม่ใช้ GPS และไม่ขอเส้นทาง");
        bar.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        Button back=new Button(this);
        back.setText("กลับ");
        back.setOnClickListener(v->finish());
        bar.addView(back);
        root.addView(bar);
        FrameLayout frame=new FrameLayout(this);
        frame.setId(701);
        root.addView(frame,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);

        GoogleApiAvailability services=GoogleApiAvailability.getInstance();
        int code=services.isGooglePlayServicesAvailable(this);
        if(code!=ConnectionResult.SUCCESS) {
            status.setText("Google Play services ไม่พร้อม: "+services.getErrorString(code));
            return;
        }
        MapFragment fragment=(MapFragment)getFragmentManager().findFragmentById(frame.getId());
        if(fragment==null) {
            fragment=MapFragment.newInstance();
            getFragmentManager().beginTransaction().replace(frame.getId(),fragment).commitNow();
        }
        status.postDelayed(timeout,30000);
        fragment.getMapAsync(map->{
            if(isDestroyed() || isFinishing()) return;
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(13.7455,100.534),15));
            map.getUiSettings().setZoomControlsEnabled(true);
            // onMapReady only supplies a controller. Wait for actual map rendering.
            map.setOnMapLoadedCallback(()->{
                status.removeCallbacks(timeout);
                status.setText("Maps SDK โหลดแผนที่แล้ว • ตรวจว่ามีถนนและชื่อสถานที่บนจอ");
            });
        });
    }

    @Override protected void onDestroy() {
        status.removeCallbacks(timeout);
        super.onDestroy();
    }
}
