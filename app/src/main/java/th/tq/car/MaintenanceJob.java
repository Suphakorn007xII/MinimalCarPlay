package th.tq.car;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import java.time.LocalDate;
import java.util.concurrent.TimeUnit;

public final class MaintenanceJob extends JobService {
    static final String ACTION="th.tq.car.MAINTENANCE";
    static final String BOOK="maintenance.book", ALERTS="maintenance.alerts";
    private static final String CHANNEL="service";
    static final String LAST="maintenance.last";
    private static final int ID=3103;

    static boolean enabled(Context context) {
        NotificationManager manager=context.getSystemService(NotificationManager.class);
        NotificationChannel channel=manager.getNotificationChannel(CHANNEL);
        return manager.areNotificationsEnabled() && (channel==null || channel.getImportance()!=NotificationManager.IMPORTANCE_NONE);
    }

    static boolean schedule(Context context,boolean on) {
        JobScheduler jobs=context.getSystemService(JobScheduler.class);
        if(!on) {
            jobs.cancel(ID);
            context.getSystemService(NotificationManager.class).cancel(ID);
            return true;
        }
        try {
            return jobs.getPendingJob(ID)!=null || jobs.schedule(new JobInfo.Builder(ID,
                    new ComponentName(context,MaintenanceJob.class))
                    .setPersisted(true).setPeriodic(TimeUnit.HOURS.toMillis(12)).build())==JobScheduler.RESULT_SUCCESS;
        } catch(IllegalStateException | SecurityException ex) { return false; }
    }

    static void check(Context context,SharedPreferences prefs,ServiceBook book) {
        if(!prefs.getBoolean(ALERTS,false) || !enabled(context)) return;
        NotificationManager manager=context.getSystemService(NotificationManager.class);
        LocalDate today=LocalDate.now();
        int due=book.count(ServiceBook.DUE,today),soon=book.count(ServiceBook.SOON,today);
        boolean stale=book.needsReading(today);
        if(due+soon==0 && !stale) {
            manager.cancel(ID);
            prefs.edit().remove(LAST).apply();
            return;
        }
        String title="Maintenance • ถึงกำหนด "+due+"  ใกล้ครบ "+soon;
        String detail=due+soon>0?book.list(false,today).get(0).name:"";
        if(stale) detail+=(detail.isEmpty()?"":" • ")+"กรุณาอัปเดตเลขไมล์";
        String token=today+title+detail;
        if(token.equals(prefs.getString(LAST,""))) return;
        manager.createNotificationChannel(new NotificationChannel(CHANNEL,"แจ้งเตือนบำรุงรักษา",NotificationManager.IMPORTANCE_DEFAULT));
        Intent intent=new Intent(context,HomeActivity.class).setAction(ACTION);
        PendingIntent open=PendingIntent.getActivity(context,ID,intent,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        try {
            manager.notify(ID,new Notification.Builder(context,CHANNEL).setSmallIcon(R.drawable.service_wrench)
                    .setContentTitle(title).setContentText(detail).setContentIntent(open)
                    .setStyle(new Notification.BigTextStyle().bigText(detail)).setAutoCancel(true)
                    .setCategory(Notification.CATEGORY_REMINDER).setOnlyAlertOnce(true).build());
            prefs.edit().putString(LAST,token).apply();
        } catch(SecurityException ignored) { /* The home badge is independent of notification permission. */ }
    }

    @Override public boolean onStartJob(JobParameters params) {
        SharedPreferences prefs=getSharedPreferences("launcher",MODE_PRIVATE);
        try { check(this,prefs,new ServiceBook(prefs.getString(BOOK,null))); }
        catch(Exception invalid) { /* Never overwrite an unreadable service book. */ }
        return false;
    }
    @Override public boolean onStopJob(JobParameters params) { return false; }
}
