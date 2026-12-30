package com.auroraeq.app.data.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.auroraeq.app.domain.profile.DetectedApp
import com.auroraeq.app.domain.profile.OutputCategory
import com.auroraeq.app.util.AppLog

private const val TAG = "ProfileWatcher"

/**
 * Watches the two signals automatic profiles react to:
 *
 * - Output device: [AudioManager.getDevices] + [AudioDeviceCallback], classified into
 *   [OutputCategory]. Presence priority is Bluetooth/USB > wired > speaker, matching how Android
 *   routes media when several outputs exist.
 * - Playing apps: [AudioManager.AudioPlaybackCallback] +
 *   [AudioManager.getActivePlaybackConfigurations]. The client package is only available through
 *   `AudioPlaybackConfiguration.getClientUid()` on API 29+; below that (minSdk is 26) app profiles
 *   simply never trigger and no app is detected — output profiles keep working.
 *
 * Detection proves an app is playing, not that the session-0 chain reaches it; see
 * [com.auroraeq.app.domain.profile.AutoProfileRules] doc.
 */
class ProfileWatcher(
    context: Context,
    private val onOutputCategory: (OutputCategory) -> Unit,
    private val onActivePackages: (List<String>) -> Unit,
    private val onDetectedApp: (DetectedApp) -> Unit,
) {

    private val appContext = context.applicationContext
    private val audioManager =
        appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val handler = Handler(Looper.getMainLooper())

    /** package -> last time it was seen in PLAYING state, for most-recent-first ordering. */
    private val playingSinceMs = mutableMapOf<String, Long>()

    private val deviceCallback =
        object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) =
                reportOutput()

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) =
                reportOutput()
        }

    private val playbackCallback =
        object : AudioManager.AudioPlaybackCallback() {
            override fun onPlaybackConfigChanged(configs: List<AudioPlaybackConfiguration>) =
                reportPlayback(configs)
        }

    fun start() {
        audioManager.registerAudioDeviceCallback(deviceCallback, handler)
        audioManager.registerAudioPlaybackCallback(playbackCallback, handler)
        reportOutput()
        reportPlayback(audioManager.activePlaybackConfigurations)
    }

    fun stop() {
        audioManager.unregisterAudioDeviceCallback(deviceCallback)
        audioManager.unregisterAudioPlaybackCallback(playbackCallback)
    }

    private fun reportOutput() {
        val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        onOutputCategory(classifyOutput(devices.map { it.type }))
    }

    private fun reportPlayback(configs: List<AudioPlaybackConfiguration>) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val now = System.currentTimeMillis()
        val playingPackages = mutableSetOf<String>()
        for (config in configs) {
            if (config.playerState != AudioPlaybackConfiguration.PLAYER_STATE_PLAYING) continue
            val uid = config.clientUid
            if (uid <= 0) continue
            val packages = appContext.packageManager.getPackagesForUid(uid) ?: continue
            val packageName = packages.firstOrNull() ?: continue
            if (packageName == appContext.packageName) continue
            playingPackages += packageName
            if (packageName !in playingSinceMs) {
                playingSinceMs[packageName] = now
                onDetectedApp(
                    DetectedApp(packageName, appLabel(packageName), now)
                )
            }
        }
        playingSinceMs.keys.retainAll(playingPackages)
        val mostRecentFirst =
            playingPackages.sortedByDescending { playingSinceMs[it] ?: 0L }
        onActivePackages(mostRecentFirst)
    }

    private fun appLabel(packageName: String): String =
        runCatching {
                val pm = appContext.packageManager
                pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
            }
            .onFailure { AppLog.w(TAG, "No label for $packageName", it) }
            .getOrDefault(packageName)

    companion object {
        /**
         * Classifies the set of present output device types. Bluetooth/USB wins over wired wins
         * over speaker, because a connected headset is where media actually goes.
         */
        internal fun classifyOutput(deviceTypes: List<Int>): OutputCategory =
            when {
                deviceTypes.any { it in BLUETOOTH_USB_TYPES } -> OutputCategory.BLUETOOTH_USB
                deviceTypes.any { it in WIRED_TYPES } -> OutputCategory.WIRED
                else -> OutputCategory.SPEAKER
            }

        private val BLUETOOTH_USB_TYPES =
            setOf(
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_USB_HEADSET,
                AudioDeviceInfo.TYPE_USB_DEVICE,
                AudioDeviceInfo.TYPE_USB_ACCESSORY,
                AudioDeviceInfo.TYPE_HDMI,
                AudioDeviceInfo.TYPE_HDMI_ARC,
                // TYPE_BLE_HEADSET / TYPE_BLE_SPEAKER are API 31+ constants; their int values
                // are inlined at compile time, so referencing them is safe on older devices —
                // those types simply never appear there.
                AudioDeviceInfo.TYPE_BLE_HEADSET,
                AudioDeviceInfo.TYPE_BLE_SPEAKER,
            )

        private val WIRED_TYPES =
            setOf(
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_LINE_ANALOG,
                AudioDeviceInfo.TYPE_LINE_DIGITAL,
                AudioDeviceInfo.TYPE_AUX_LINE,
            )
    }
}
