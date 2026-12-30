package com.auroraeq.app.data.audio

import android.content.ComponentName
import android.content.Context
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationManagerCompat
import com.auroraeq.app.domain.profile.DetectedApp
import com.auroraeq.app.service.MediaSessionListenerService
import com.auroraeq.app.util.AppLog

private const val TAG = "ProfileWatcher"

/**
 * Watches playing apps via [MediaSessionManager.getActiveSessions]. The obvious API,
 * `AudioPlaybackConfiguration.getClientUid()`, is a hidden SystemApi — regular apps receive
 * anonymized configurations with no client identity, so it cannot name the playing app. Media
 * sessions can, but only for an enabled notification listener ([MediaSessionListenerService]);
 * without that grant, app profiles simply never trigger. Apps that publish no media session are
 * invisible here.
 *
 * Detection proves an app is playing, not that the session-0 chain reaches it; see
 * [com.auroraeq.app.domain.profile.AutoProfileRules] doc.
 */
class ProfileWatcher(
    context: Context,
    private val onActivePackages: (List<String>) -> Unit,
    private val onDetectedApp: (DetectedApp) -> Unit,
    private val onAppDetectionAccess: (Boolean) -> Unit = {},
) {

    private val appContext = context.applicationContext
    private val sessionManager =
        appContext.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    private val handler = Handler(Looper.getMainLooper())

    /** package -> first time it was seen in PLAYING state, for most-recent-first ordering. */
    private val playingSinceMs = mutableMapOf<String, Long>()

    /** Controllers we hold a callback on, keyed by session token. */
    private val controllers = mutableMapOf<Any, MediaController>()

    private val sessionsListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            onSessionsChanged(controllers.orEmpty())
        }

    private val controllerCallback =
        object : MediaController.Callback() {
            override fun onPlaybackStateChanged(state: PlaybackState?) = reportPlaying()

            override fun onSessionDestroyed() = reportPlaying()
        }

    fun start() {
        refreshSessions()
    }

    fun stop() {
        runCatching { sessionManager.removeOnActiveSessionsChangedListener(sessionsListener) }
        controllers.values.forEach { it.unregisterCallback(controllerCallback) }
        controllers.clear()
    }

    /**
     * (Re)registers for active-session updates. Safe to call repeatedly — e.g. when the user
     * returns from granting notification access. Without the grant, [getActiveSessions] throws
     * [SecurityException]; that is reported as no access, not an error.
     */
    fun refreshSessions() {
        val component = ComponentName(appContext, MediaSessionListenerService::class.java)
        val granted =
            NotificationManagerCompat.getEnabledListenerPackages(appContext)
                .contains(appContext.packageName)
        onAppDetectionAccess(granted)
        if (!granted) {
            onActivePackages(emptyList())
            return
        }
        runCatching {
            sessionManager.removeOnActiveSessionsChangedListener(sessionsListener)
            sessionManager.addOnActiveSessionsChangedListener(
                sessionsListener,
                component,
                handler,
            )
            onSessionsChanged(sessionManager.getActiveSessions(component))
        }
            .onFailure {
                AppLog.w(TAG, "Media sessions unavailable", it)
                onAppDetectionAccess(false)
            }
    }

    private fun onSessionsChanged(active: List<MediaController>) {
        val seen = mutableSetOf<Any>()
        for (controller in active) {
            val token = controller.sessionToken
            seen += token
            if (token !in controllers) {
                controllers[token] = controller
                controller.registerCallback(controllerCallback, handler)
            }
        }
        val gone = controllers.keys - seen
        gone.forEach { token ->
            controllers.remove(token)?.unregisterCallback(controllerCallback)
        }
        reportPlaying()
    }

    private fun reportPlaying() {
        val now = System.currentTimeMillis()
        val playingPackages = mutableSetOf<String>()
        for (controller in controllers.values) {
            if (controller.playbackState?.state != PlaybackState.STATE_PLAYING) continue
            val packageName = controller.packageName ?: continue
            if (packageName == appContext.packageName) continue
            playingPackages += packageName
            if (packageName !in playingSinceMs) {
                playingSinceMs[packageName] = now
                onDetectedApp(DetectedApp(packageName, appLabel(packageName), now))
            }
        }
        playingSinceMs.keys.retainAll(playingPackages)
        onActivePackages(playingPackages.sortedByDescending { playingSinceMs[it] ?: 0L })
    }

    private fun appLabel(packageName: String): String = runCatching {
        val pm = appContext.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    }
        .onFailure { AppLog.w(TAG, "No label for $packageName", it) }
        .getOrDefault(packageName)

}
