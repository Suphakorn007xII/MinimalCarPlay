package th.tq.car;

import android.app.Notification;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

// No notification history: only the current Google Maps navigation instruction is kept in memory.
public final class SessionAccess extends NotificationListenerService {
    private static String navigationKey;
    static String instruction;

    static void clearNavigation() {
        navigationKey=null;
        instruction=null;
    }

    @Override public void onNotificationPosted(StatusBarNotification item) {
        if(!"com.google.android.apps.maps".equals(item.getPackageName()) ||
                !getSharedPreferences("launcher",MODE_PRIVATE).getBoolean("mapsBanner",false)) return;
        Notification n=item.getNotification();
        if(!Notification.CATEGORY_NAVIGATION.equals(n.category) || !item.isOngoing()) {
            onNotificationRemoved(item);return;
        }
        CharSequence title=n.extras.getCharSequence(Notification.EXTRA_TITLE,"");
        CharSequence detail=n.extras.getCharSequence(Notification.EXTRA_TEXT,"");
        String line=(title+"\n"+detail).trim();
        navigationKey=item.getKey();
        instruction=line.isEmpty()?null:line;
    }

    @Override public void onNotificationRemoved(StatusBarNotification item) {
        if(item.getKey().equals(navigationKey)) clearNavigation();
    }
    @Override public void onListenerDisconnected() { clearNavigation(); }
    @Override public void onDestroy() { clearNavigation();super.onDestroy(); }
}
