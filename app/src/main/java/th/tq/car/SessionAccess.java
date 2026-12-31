package th.tq.car;

import android.service.notification.NotificationListenerService;

// Android grants MediaSessionManager access to enabled notification listeners.
// No notification contents are processed or stored.
public final class SessionAccess extends NotificationListenerService {}
