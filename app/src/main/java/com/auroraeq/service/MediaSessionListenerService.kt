package com.auroraeq.app.service

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Minimal notification listener whose only job is to unlock
 * [android.media.session.MediaSessionManager.getActiveSessions] for per-app profiles: Android only
 * exposes other apps' media sessions to an enabled notification listener. No notification content
 * is read, stored, or logged — the callbacks below are deliberately empty.
 */
class MediaSessionListenerService : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) = Unit

    override fun onNotificationRemoved(sbn: StatusBarNotification?) = Unit
}
