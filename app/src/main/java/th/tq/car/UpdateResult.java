package th.tq.car;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.widget.Toast;

public final class UpdateResult extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent result) {
        int status=result.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE);
        if(status==PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm=result.getParcelableExtra(Intent.EXTRA_INTENT);
            if(confirm!=null) {
                try {
                    context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    return;
                } catch(android.content.ActivityNotFoundException | SecurityException ignored) {}
            }
        }
        if(status!=PackageInstaller.STATUS_SUCCESS)
            Toast.makeText(context,"ไม่ได้ติดตั้งอัปเดต • รุ่นเดิมยังใช้งานได้",Toast.LENGTH_LONG).show();
    }
}
