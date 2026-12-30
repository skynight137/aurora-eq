package com.auroraeq.app.automation

/**
 * Automation broadcast contract (Tasker / MacroDroid / adb). Deliberately tiny surface: apply a
 * named preset, set the EQ stage on/off, or toggle it. Nothing here can read presets, change
 * gains, or touch any other stage — see README "Automation intents".
 */
object AutomationIntents {
    const val ACTION_APPLY_PRESET = "com.auroraeq.app.APPLY_PRESET"
    const val ACTION_SET_EQ_ENABLED = "com.auroraeq.app.SET_EQ_ENABLED"
    const val ACTION_TOGGLE_EQ = "com.auroraeq.app.TOGGLE_EQ"

    const val EXTRA_PRESET_NAME = "preset_name"
    const val EXTRA_ENABLED = "enabled"
}

sealed interface AutomationCommand {
    data class ApplyPreset(val presetName: String) : AutomationCommand

    data class SetEqEnabled(val enabled: Boolean) : AutomationCommand

    data object ToggleEq : AutomationCommand
}

/**
 * Pure intent parsing, separated from the receiver so it is unit-testable without Android.
 * [extras] values are whatever the sender put in: Boolean for `enabled` from Tasker, but adb
 * `--ez` also delivers Boolean; a String "true"/"false" is accepted too since some automation
 * apps only send strings. Unknown actions and missing/blank extras parse to null (ignored).
 */
fun parseAutomationCommand(action: String?, extras: Map<String, Any?>): AutomationCommand? =
    when (action) {
        AutomationIntents.ACTION_APPLY_PRESET -> {
            val name = (extras[AutomationIntents.EXTRA_PRESET_NAME] as? String)?.trim()
            if (name.isNullOrEmpty()) null else AutomationCommand.ApplyPreset(name)
        }
        AutomationIntents.ACTION_SET_EQ_ENABLED -> {
            val enabled =
                when (val raw = extras[AutomationIntents.EXTRA_ENABLED]) {
                    is Boolean -> raw
                    is String -> raw.trim().toBooleanStrictOrNull()
                    else -> null
                }
            enabled?.let { AutomationCommand.SetEqEnabled(it) }
        }
        AutomationIntents.ACTION_TOGGLE_EQ -> AutomationCommand.ToggleEq
        else -> null
    }
