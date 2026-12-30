package com.auroraeq.app.domain.profile

/**
 * Automatic preset profiles: a preset can be assigned to an output-device category and/or to an app
 * package, and is applied automatically when that output becomes active or that app starts
 * playback.
 *
 * Honesty boundary (same as the session-0 coverage note): app detection comes from
 * `AudioManager.getActivePlaybackConfigurations()` — it proves an app is *playing*, not that the
 * session-0 effect chain actually reaches that app's audio on this device. The UI labels it
 * "detected playing" for exactly that reason.
 */
enum class OutputCategory(val label: String) {
    SPEAKER("Speaker"),
    WIRED("Wired headset"),
    BLUETOOTH_USB("Bluetooth / USB"),
}

/** An app seen playing audio, remembered so the user can assign it a preset later. */
data class DetectedApp(
    val packageName: String,
    val label: String,
    val lastSeenMs: Long,
)

/** User assignments: output category -> preset id, package name -> preset id. */
data class AutoProfileRules(
    val outputPresets: Map<OutputCategory, String> = emptyMap(),
    val appPresets: Map<String, String> = emptyMap(),
) {
    val isEmpty: Boolean
        get() = outputPresets.isEmpty() && appPresets.isEmpty()
}

/**
 * Picks the preset that should be live right now. An app profile wins over an output profile: the
 * most recently started playing app with an assigned (still existing) preset decides; otherwise the
 * current output category's preset; otherwise null (leave the live chain untouched — auto profiles
 * never force a change when nothing matches).
 */
fun resolveAutoPreset(
    rules: AutoProfileRules,
    currentOutput: OutputCategory?,
    activePackagesMostRecentFirst: List<String>,
    validPresetIds: Set<String>,
): String? {
    for (packageName in activePackagesMostRecentFirst) {
        val presetId = rules.appPresets[packageName]
        if (presetId != null && presetId in validPresetIds) return presetId
    }
    val outputPreset = currentOutput?.let { rules.outputPresets[it] }
    return outputPreset?.takeIf { it in validPresetIds }
}

/**
 * Debounce + no-repeat gate in front of auto-apply. Output/app events can flap (Bluetooth
 * reconnect, track changes, short notification sounds), so a target change inside [debounceMs] of
 * the last apply is deferred, not dropped: the caller schedules a tick after the window and
 * [onTick] then applies the latest pending target. Applying the preset that is already live is
 * always a no-op.
 */
class AutoProfileDecider(private val debounceMs: Long = DEFAULT_DEBOUNCE_MS) {

    sealed interface Decision {
        /** Apply [presetId] now. */
        data class Apply(val presetId: String) : Decision

        /** A different target arrived inside the debounce window; re-check after [delayMs]. */
        data class Defer(val delayMs: Long) : Decision

        /** Nothing to do. */
        data object None : Decision
    }

    private var lastAppliedPresetId: String? = null
    private var lastAppliedMs: Long = Long.MIN_VALUE
    private var pendingPresetId: String? = null

    fun onTarget(presetId: String?, nowMs: Long): Decision {
        if (presetId == null || presetId == lastAppliedPresetId) {
            pendingPresetId = null
            return Decision.None
        }
        val elapsed = nowMs - lastAppliedMs
        return if (lastAppliedMs == Long.MIN_VALUE || elapsed >= debounceMs) {
            apply(presetId, nowMs)
        } else {
            pendingPresetId = presetId
            Decision.Defer(debounceMs - elapsed)
        }
    }

    /** Called when a [Decision.Defer] delay elapses; applies the pending target if still valid. */
    fun onTick(nowMs: Long): Decision {
        val pending = pendingPresetId ?: return Decision.None
        if (pending == lastAppliedPresetId) {
            pendingPresetId = null
            return Decision.None
        }
        val elapsed = nowMs - lastAppliedMs
        return if (elapsed >= debounceMs) {
            apply(pending, nowMs)
        } else {
            Decision.Defer(debounceMs - elapsed)
        }
    }

    /** Records a manual preset apply so auto-apply doesn't immediately re-apply the same one. */
    fun noteManualApply(presetId: String, nowMs: Long) {
        lastAppliedPresetId = presetId
        lastAppliedMs = nowMs
        pendingPresetId = null
    }

    private fun apply(presetId: String, nowMs: Long): Decision {
        lastAppliedPresetId = presetId
        lastAppliedMs = nowMs
        pendingPresetId = null
        return Decision.Apply(presetId)
    }

    companion object {
        const val DEFAULT_DEBOUNCE_MS = 1500L
    }
}
