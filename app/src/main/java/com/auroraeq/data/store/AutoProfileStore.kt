package com.auroraeq.app.data.store

import android.content.Context
import android.content.SharedPreferences
import com.auroraeq.app.domain.profile.AutoProfileRules
import com.auroraeq.app.domain.profile.DetectedApp
import com.auroraeq.app.domain.profile.OutputCategory
import com.auroraeq.app.util.AppLog
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "AutoProfileStore"
private const val PREFS_NAME = "aurora_eq_prefs"
private const val KEY_RULES = "auto_profile_rules_v1"
private const val KEY_DETECTED = "auto_profile_detected_apps_v1"

/** Cap on remembered detected apps; oldest entries drop off first. */
const val MAX_DETECTED_APPS = 30

/**
 * Persists [AutoProfileRules] and the detected-playing app list as JSON in the same
 * SharedPreferences file as [PresetStore]/[ChainStore]. Corrupt data falls back to empty, same
 * convention as the other stores.
 */
class AutoProfileStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadRules(): AutoProfileRules {
        val raw = prefs.getString(KEY_RULES, null) ?: return AutoProfileRules()
        return parseAutoProfileRulesJson(raw)
    }

    fun saveRules(rules: AutoProfileRules) {
        prefs.edit().putString(KEY_RULES, autoProfileRulesToJson(rules)).apply()
    }

    fun loadDetectedApps(): List<DetectedApp> {
        val raw = prefs.getString(KEY_DETECTED, null) ?: return emptyList()
        return parseDetectedAppsJson(raw)
    }

    fun saveDetectedApps(apps: List<DetectedApp>) {
        prefs.edit().putString(KEY_DETECTED, detectedAppsToJson(apps)).apply()
    }
}

internal fun autoProfileRulesToJson(rules: AutoProfileRules): String =
    JSONObject()
        .apply {
            put(
                "output",
                JSONObject().apply {
                    rules.outputPresets.forEach { (category, presetId) ->
                        put(category.name, presetId)
                    }
                },
            )
            put(
                "app",
                JSONObject().apply {
                    rules.appPresets.forEach { (packageName, presetId) ->
                        put(packageName, presetId)
                    }
                },
            )
        }
        .toString()

internal fun parseAutoProfileRulesJson(raw: String): AutoProfileRules =
    runCatching {
            val obj = JSONObject(raw)
            val output = mutableMapOf<OutputCategory, String>()
            obj.optJSONObject("output")?.let { outputObj ->
                outputObj.keys().forEach { key ->
                    val category =
                        OutputCategory.entries.firstOrNull { it.name == key }
                            ?: return@forEach
                    output[category] = outputObj.getString(key)
                }
            }
            val app = mutableMapOf<String, String>()
            obj.optJSONObject("app")?.let { appObj ->
                appObj.keys().forEach { key -> app[key] = appObj.getString(key) }
            }
            AutoProfileRules(output, app)
        }
        .onFailure {
            AppLog.w(TAG, "Corrupt auto-profile rules JSON; falling back to empty", it)
        }
        .getOrDefault(AutoProfileRules())

internal fun detectedAppsToJson(apps: List<DetectedApp>): String {
    val array = JSONArray()
    apps.forEach { app ->
        array.put(
            JSONObject().apply {
                put("package", app.packageName)
                put("label", app.label)
                put("lastSeenMs", app.lastSeenMs)
            }
        )
    }
    return array.toString()
}

internal fun parseDetectedAppsJson(raw: String): List<DetectedApp> =
    runCatching {
            val array = JSONArray(raw)
            List(array.length()) { i ->
                val obj = array.getJSONObject(i)
                DetectedApp(
                    packageName = obj.getString("package"),
                    label = obj.getString("label"),
                    lastSeenMs = obj.optLong("lastSeenMs", 0L),
                )
            }
        }
        .onFailure {
            AppLog.w(TAG, "Corrupt detected-apps JSON; falling back to empty", it)
        }
        .getOrDefault(emptyList())
