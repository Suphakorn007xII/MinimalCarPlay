package th.tq.car;

import android.app.Notification;
import android.app.PendingIntent;
import android.media.session.MediaSession;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.HashMap;

// Main thread only. Keep live media notifications, never a notification history.
public final class SessionAccess extends NotificationListenerService {
    private static SessionAccess service;
    private static final HashMap<String,StatusBarNotification> music=new HashMap<>();
    private static String navigationKey;
    private static PendingIntent navigationIntent;
    private static long navigationTime;
    static String instruction;

    static boolean connected() { return service!=null; }
    static boolean navigating() { return navigationKey!=null; }
    static boolean openTrip() {
        if(navigationIntent==null) return false;
        try { navigationIntent.send();return true; }
        catch(PendingIntent.CanceledException expired) { clearNavigation();return false; }
    }

    static StatusBarNotification song(String pkg, MediaSession.Token token) {
        StatusBarNotification latest=null;
        for(StatusBarNotification item:music.values()) {
            if(!pkg.equals(item.getPackageName())) continue;
            Object other=item.getNotification().extras.get(Notification.EXTRA_MEDIA_SESSION);
            if(token!=null && other!=null && !token.equals(other)) continue;
            if(latest==null || latest.getPostTime()<item.getPostTime()) latest=item;
        }
        return latest;
    }

    @Override public void onListenerConnected() {
        service=this;
        refresh();
    }

    static void refresh() {
        clearNavigation();
        music.clear();
        if(service==null) return;
        try {
            StatusBarNotification[] items=service.getActiveNotifications();
            if(items!=null) for(StatusBarNotification item:items) service.onNotificationPosted(item);
        } catch(SecurityException ignored) { }
    }

    static void clearNavigation() {
        navigationKey=null;
        navigationTime=0;
        navigationIntent=null;
        instruction=null;
    }

    @Override public void onNotificationPosted(StatusBarNotification item) {
        String pkg=item.getPackageName();
        Notification n=item.getNotification();
        if("com.google.android.apps.youtube.music".equals(pkg) || "com.spotify.music".equals(pkg)
                || "com.google.android.youtube".equals(pkg)) {
            if(n.extras.containsKey(Notification.EXTRA_MEDIA_SESSION) ||
                    Notification.CATEGORY_TRANSPORT.equals(n.category)) music.put(item.getKey(),item);
            else music.remove(item.getKey());
            return;
        }
        if(!"com.google.android.apps.maps".equals(item.getPackageName()) ||
                !getSharedPreferences("launcher",MODE_PRIVATE).getBoolean("mapsBanner",false)) return;
        if(!Notification.CATEGORY_NAVIGATION.equals(n.category) || !item.isOngoing()) {
            onNotificationRemoved(item);return;
        }
        if(item.getPostTime()<navigationTime) return;
        String title=n.extras.getCharSequence(Notification.EXTRA_TITLE,"").toString().trim();
        String detail=n.extras.getCharSequence(Notification.EXTRA_TEXT,"").toString().trim();
        if(detail.isEmpty()) detail=n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT,"").toString().trim();
        String sub=n.extras.getCharSequence(Notification.EXTRA_SUB_TEXT,"").toString().trim();
        if(title.equals(detail)) detail="";
        if(!sub.isEmpty() && !sub.equals(title) && !sub.equals(detail))
            detail=detail.isEmpty()?sub:detail+"  •  "+sub;
        String line=(title+"\n"+detail).trim();
        navigationTime=item.getPostTime();
        navigationKey=item.getKey();
        navigationIntent=n.contentIntent;
        instruction=line.isEmpty()?"กำลังนำทาง • แตะเพื่อดู Google Maps":line;
    }

    @Override public void onNotificationRemoved(StatusBarNotification item) {
        music.remove(item.getKey());
        if(item.getKey().equals(navigationKey)) clearNavigation();
    }
    @Override public void onListenerDisconnected() {
        if(service==this) {
            service=null;
            music.clear();
            clearNavigation();
        }
    }
    @Override public void onDestroy() { onListenerDisconnected();super.onDestroy(); }
}
