package com.auroraeq.app.util

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Manual update check against the GitHub Releases API — the only network call Aurora EQ ever makes,
 * and only when the user taps "Check for updates" in Settings. Nothing is sent besides the request
 * itself (no account, no identifiers beyond the standard HTTP headers); the response is used solely
 * to compare the newest release on the chosen channel (Stable or Beta) with the installed version.
 * Downloading and installing stay manual on the release page.
 */
const val RELEASES_API_URL =
    "https://api.github.com/repos/xi-mobiles/aurora-eq/releases?per_page=20"

/** Which releases the update check considers. Beta includes dev prereleases. */
enum class UpdateChannel {
    STABLE,
    BETA,
}

/** Dev builds default to Beta so prereleases are visible; stable builds stay on Stable. */
fun defaultUpdateChannel(versionName: String, releaseChannel: String): UpdateChannel =
    if ("-dev" in versionName || releaseChannel == "development") {
        UpdateChannel.BETA
    } else {
        UpdateChannel.STABLE
    }

private const val UPDATE_PREFS = "update_channel"
private const val KEY_CHANNEL = "channel"

fun loadUpdateChannel(context: Context, fallback: UpdateChannel): UpdateChannel {
    val stored =
        context
            .getSharedPreferences(UPDATE_PREFS, Context.MODE_PRIVATE)
            .getString(KEY_CHANNEL, null)
    return UpdateChannel.entries.firstOrNull { it.name == stored } ?: fallback
}

fun saveUpdateChannel(context: Context, channel: UpdateChannel) {
    context
        .getSharedPreferences(UPDATE_PREFS, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_CHANNEL, channel.name)
        .apply()
}

data class ReleaseInfo(
    val tag: String,
    val url: String,
    val prerelease: Boolean,
    /** Direct APK asset download URL, when the release carries one. */
    val apkUrl: String? = null,
)

/**
 * Parses a GitHub releases list body. Drafts and entries without tag/url are dropped. Pure so it is
 * unit-testable without network.
 */
fun parseReleases(json: String): List<ReleaseInfo> = runCatching {
    val array = JSONArray(json)
    buildList {
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            if (obj.optBoolean("draft")) continue
            val tag = obj.optString("tag_name").trim()
            val url = obj.optString("html_url").trim()
            if (tag.isEmpty() || url.isEmpty()) continue
            add(ReleaseInfo(tag, url, obj.optBoolean("prerelease"), parseApkAssetUrl(obj)))
        }
    }
}
    .getOrDefault(emptyList())

/** APK asset URL from a release object: first asset whose name ends in .apk. */
private fun parseApkAssetUrl(release: JSONObject): String? {
    val assets = release.optJSONArray("assets") ?: return null
    for (i in 0 until assets.length()) {
        val asset = assets.optJSONObject(i) ?: continue
        val name = asset.optString("name")
        val downloadUrl = asset.optString("browser_download_url").trim()
        if (name.endsWith(".apk", ignoreCase = true) && downloadUrl.isNotEmpty()) {
            return downloadUrl
        }
    }
    return null
}

/**
 * Highest version visible on [channel], or null when none. Stable hides prereleases; Beta considers
 * everything, so a dev build sees the next dev prerelease.
 */
fun pickLatestRelease(releases: List<ReleaseInfo>, channel: UpdateChannel): ReleaseInfo? =
    releases
        .filter { channel == UpdateChannel.BETA || !it.prerelease }
        .maxWithOrNull { a, b -> compareVersions(a.tag, b.tag) }

sealed interface UpdateCheckResult {
    data class UpToDate(
        val currentVersion: String,
        val channel: UpdateChannel,
        val latestVersion: String,
    ) : UpdateCheckResult

    data class UpdateAvailable(
        val latestVersion: String,
        val releaseUrl: String,
        val apkUrl: String? = null,
    ) : UpdateCheckResult

    data object Failed : UpdateCheckResult
}

/**
 * Parses a GitHub "latest release" JSON body into (tag, html_url), or null when the body is not a
 * usable release object. Pure so it is unit-testable without network.
 */
fun parseLatestRelease(json: String): Pair<String, String>? = runCatching {
    val obj = JSONObject(json)
    val tag = obj.optString("tag_name").trim()
    val url = obj.optString("html_url").trim()
    if (tag.isEmpty() || url.isEmpty()) null else tag to url
}
    .getOrNull()

/**
 * Compares two semver-ish versions ("1.1.0", "v1.1.0-dev.1"): negative when [a] is older, zero when
 * equal, positive when newer. A prerelease is older than the stable release with the same core
 * version (1.1.0-dev.1 < 1.1.0), and prerelease identifiers compare numerically where possible
 * (dev.2 > dev.1). Unparseable input compares as 0.0.0.
 */
fun compareVersions(a: String, b: String): Int {
    val (coreA, preA) = splitVersion(a)
    val (coreB, preB) = splitVersion(b)
    for (i in 0 until maxOf(coreA.size, coreB.size)) {
        val diff = coreA.getOrElse(i) { 0 }.compareTo(coreB.getOrElse(i) { 0 })
        if (diff != 0) return diff
    }
    if (preA.isEmpty() && preB.isEmpty()) return 0
    if (preA.isEmpty()) return 1
    if (preB.isEmpty()) return -1
    for (i in 0 until maxOf(preA.size, preB.size)) {
        val partA = preA.getOrNull(i) ?: return -1
        val partB = preB.getOrNull(i) ?: return 1
        val numA = partA.toIntOrNull()
        val numB = partB.toIntOrNull()
        val diff =
            if (numA != null && numB != null) numA.compareTo(numB) else partA.compareTo(partB)
        if (diff != 0) return diff
    }
    return 0
}

private fun splitVersion(version: String): Pair<List<Int>, List<String>> {
    val cleaned = version.trim().removePrefix("v").removePrefix("V")
    val core = cleaned.substringBefore('-').substringBefore('+')
    val prerelease =
        if ('-' in cleaned) {
            cleaned.substringAfter('-').substringBefore('+').split('.').filter { it.isNotEmpty() }
        } else {
            emptyList()
        }
    return core.split('.').map { it.toIntOrNull() ?: 0 } to prerelease
}

/**
 * Decides the user-facing result from the installed version and the newest release on [channel].
 * UpToDate carries the channel and its latest tag so the message can show the channel took effect
 * even when the installed build is newer than that channel's latest (no downgrade).
 */
fun evaluateUpdate(
    currentVersion: String,
    latest: ReleaseInfo?,
    channel: UpdateChannel,
): UpdateCheckResult {
    if (latest == null) return UpdateCheckResult.Failed
    return if (compareVersions(latest.tag, currentVersion) > 0) {
        UpdateCheckResult.UpdateAvailable(
            latest.tag.removePrefix("v"),
            latest.url,
            latest.apkUrl,
        )
    } else {
        UpdateCheckResult.UpToDate(currentVersion, channel, latest.tag.removePrefix("v"))
    }
}

/**
 * Downloads [apkUrl] into [cacheDir]/updates/, reporting 0..100 progress (-1 when the server gives
 * no length). Returns the downloaded file, or null on any failure. The user still confirms the
 * actual install in the system dialog — nothing installs silently.
 */
suspend fun downloadUpdateApk(
    apkUrl: String,
    cacheDir: File,
    onProgress: (Int) -> Unit,
): File? =
    withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(cacheDir, "updates").apply { mkdirs() }
            val target = File(dir, "AuroraEQ-update.apk")
            val connection = URL(apkUrl).openConnection() as HttpURLConnection
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.setRequestProperty("User-Agent", "AuroraEQ-Android")
            try {
                if (connection.responseCode != HttpURLConnection.HTTP_OK) return@runCatching null
                val total = connection.contentLengthLong
                var downloaded = 0L
                connection.inputStream.use { input ->
                    target.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            onProgress(
                                if (total > 0) (downloaded * 100 / total).toInt() else -1,
                            )
                        }
                    }
                }
                if (downloaded == 0L) null else target
            } finally {
                connection.disconnect()
            }
        }
            .getOrNull()
    }

/** User-facing up-to-date line naming the channel and its latest release. */
fun upToDateMessage(result: UpdateCheckResult.UpToDate): String {
    val channelName = if (result.channel == UpdateChannel.STABLE) "Stable" else "Beta"
    val newer =
        if (compareVersions(result.currentVersion, result.latestVersion) > 0) " is newer" else ""
    return "You're up to date. Latest $channelName is v${result.latestVersion}; " +
        "installed ${result.currentVersion}$newer."
}

/** Fetches releases for [channel] and evaluates the newest against [currentVersion]. */
suspend fun checkForUpdate(currentVersion: String, channel: UpdateChannel): UpdateCheckResult =
    withContext(Dispatchers.IO) {
        val body = runCatching {
            val connection = URL(RELEASES_API_URL).openConnection() as HttpURLConnection
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("User-Agent", "AuroraEQ-Android")
            try {
                if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                    null
                } else {
                    connection.inputStream.bufferedReader().use { it.readText() }
                }
            } finally {
                connection.disconnect()
            }
        }
            .getOrNull()
        if (body == null) UpdateCheckResult.Failed
        else
            evaluateUpdate(currentVersion, pickLatestRelease(parseReleases(body), channel), channel)
    }
