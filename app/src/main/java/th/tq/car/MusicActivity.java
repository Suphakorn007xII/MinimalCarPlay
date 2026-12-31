package th.tq.car;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

// Android Home tasks cannot normally be resized. Pair Maps with a regular music task.
public final class MusicActivity extends HomeActivity {
    private boolean pending;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        pending=state==null;
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if(!focus || !pending) return;
        pending=false;
        String query=getIntent().getStringExtra("destination");
        String pkg=packageFor("Maps");
        Intent maps=query==null || query.isEmpty()?getPackageManager().getLaunchIntentForPackage(pkg):
                new Intent(Intent.ACTION_VIEW,Uri.parse("google.navigation:q="+Uri.encode(query)+"&mode=d")).setPackage(pkg);
        if(maps==null || !launch(maps.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT)))
            message("เปิด Google Maps ไม่ได้");
    }
}
