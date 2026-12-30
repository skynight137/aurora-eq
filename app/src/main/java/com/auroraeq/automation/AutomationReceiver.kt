package com.auroraeq.app.automation

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.auroraeq.app.asEqApplication
import com.auroraeq.app.util.AppLog

/**
 * Exported receiver for automation apps (Tasker/MacroDroid/adb). Works with the UI closed: the
 * broadcast creates the process, [com.auroraeq.app.EqApplication] builds the repository and starts
 * the foreground service, and commands apply through the same repository funnel as every slider.
 *
 * Security surface is intentionally minimal — only apply-preset-by-name and EQ on/off/toggle, no
 * reads, no gain/stage writes. Any app on the device can send these; that is the documented
 * tradeoff of automation support (see README).
 */
class AutomationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val extras =
            intent.extras?.keySet()?.associateWith { key -> intent.extras?.get(key) }
                ?: emptyMap()
        val command = parseAutomationCommand(intent.action, extras)
        if (command == null) {
            AppLog.w(TAG, "Ignored automation intent action=${intent.action}")
            return
        }

        val repository = context.applicationContext.asEqApplication().eqRepository
        when (command) {
            is AutomationCommand.ApplyPreset -> {
                val applied = repository.applyPresetByName(command.presetName)
                AppLog.i(
                    TAG,
                    if (applied) "Applied preset \"${command.presetName}\" via automation intent"
                    else "Automation preset not found: \"${command.presetName}\"",
                )
            }
            is AutomationCommand.SetEqEnabled -> {
                repository.setEqEnabled(command.enabled)
                AppLog.i(TAG, "EQ enabled=${command.enabled} via automation intent")
            }
            AutomationCommand.ToggleEq -> {
                val next = repository.toggleEqEnabled()
                AppLog.i(TAG, "EQ toggled to enabled=$next via automation intent")
            }
        }
    }

    private companion object {
        const val TAG = "Automation"
    }
}
