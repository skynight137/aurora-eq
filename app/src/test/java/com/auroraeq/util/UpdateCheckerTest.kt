package com.auroraeq.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun `parses tag and url from a latest release body`() {
        val json =
            """
            {"tag_name":"v1.1.0","html_url":"https://github.com/xi-mobiles/aurora-eq/releases/tag/v1.1.0","draft":false}
            """
                .trimIndent()

        assertEquals(
            "v1.1.0" to "https://github.com/xi-mobiles/aurora-eq/releases/tag/v1.1.0",
            parseLatestRelease(json),
        )
    }

    @Test
    fun `unusable bodies parse to null`() {
        assertNull(parseLatestRelease("not json"))
        assertNull(parseLatestRelease("{}"))
        assertNull(parseLatestRelease("""{"tag_name":"v1.1.0"}"""))
        assertNull(parseLatestRelease("""{"html_url":"https://example.com"}"""))
    }

    @Test
    fun `core versions compare numerically`() {
        assertTrue(compareVersions("1.1.0", "1.0.2") > 0)
        assertTrue(compareVersions("v1.0.2", "1.1.0") < 0)
        assertEquals(0, compareVersions("1.1.0", "v1.1.0"))
        assertTrue(compareVersions("1.10.0", "1.9.0") > 0)
        assertTrue(compareVersions("2.0.0", "1.99.99") > 0)
    }

    @Test
    fun `prerelease is older than the same stable`() {
        assertTrue(compareVersions("1.1.0-dev.1", "1.1.0") < 0)
        assertTrue(compareVersions("1.1.0", "1.1.0-dev.9") > 0)
        assertTrue(compareVersions("1.1.0-dev.2", "1.1.0-dev.1") > 0)
        assertTrue(compareVersions("1.1.0-dev.1", "1.0.2") > 0)
    }

    @Test
    fun `evaluate reports available, up to date, and failed`() {
        val latest = ReleaseInfo("v1.1.0", "https://example.com/v1.1.0", prerelease = false)

        assertEquals(
            UpdateCheckResult.UpdateAvailable("1.1.0", "https://example.com/v1.1.0"),
            evaluateUpdate("1.0.2", latest, UpdateChannel.STABLE),
        )
        assertEquals(
            UpdateCheckResult.UpdateAvailable("1.1.0", "https://example.com/v1.1.0"),
            evaluateUpdate("1.1.0-dev.1", latest, UpdateChannel.STABLE),
        )
        assertEquals(
            UpdateCheckResult.UpToDate("1.1.0", UpdateChannel.STABLE, "1.1.0"),
            evaluateUpdate("1.1.0", latest, UpdateChannel.STABLE),
        )
        assertEquals(
            UpdateCheckResult.UpToDate("1.2.0-dev.1", UpdateChannel.BETA, "1.1.0"),
            evaluateUpdate("1.2.0-dev.1", latest, UpdateChannel.BETA),
        )
        assertEquals(UpdateCheckResult.Failed, evaluateUpdate("1.0.2", null, UpdateChannel.STABLE))
    }

    private val releasesJson =
        """
        [
          {"tag_name":"v1.1.0-dev.3","html_url":"https://example.com/dev3","prerelease":true,"draft":false},
          {"tag_name":"v1.0.2","html_url":"https://example.com/v102","prerelease":false,"draft":false},
          {"tag_name":"v1.1.0-dev.2","html_url":"https://example.com/dev2","prerelease":true,"draft":false},
          {"tag_name":"v9.9.9","html_url":"https://example.com/draft","prerelease":false,"draft":true},
          {"tag_name":"","html_url":"https://example.com/empty","prerelease":false}
        ]
        """
            .trimIndent()

    @Test
    fun `parses releases list dropping drafts and unusable entries`() {
        val releases = parseReleases(releasesJson)

        assertEquals(3, releases.size)
        assertTrue(releases.first().prerelease)
        assertEquals(emptyList<ReleaseInfo>(), parseReleases("not json"))
        assertEquals(emptyList<ReleaseInfo>(), parseReleases("{}"))
    }

    @Test
    fun `stable channel hides prereleases, beta picks highest dev`() {
        val releases = parseReleases(releasesJson)

        assertEquals("v1.0.2", pickLatestRelease(releases, UpdateChannel.STABLE)?.tag)
        assertEquals("v1.1.0-dev.3", pickLatestRelease(releases, UpdateChannel.BETA)?.tag)
        assertNull(pickLatestRelease(emptyList(), UpdateChannel.BETA))
    }

    @Test
    fun `dev build on beta sees next dev prerelease as update`() {
        val picked = pickLatestRelease(parseReleases(releasesJson), UpdateChannel.BETA)

        assertEquals(
            UpdateCheckResult.UpdateAvailable("1.1.0-dev.3", "https://example.com/dev3"),
            evaluateUpdate("1.1.0-dev.2", picked, UpdateChannel.BETA),
        )
    }

    @Test
    fun `up to date message names channel latest when installed is newer`() {
        val result =
            evaluateUpdate(
                "1.1.0-dev.4",
                ReleaseInfo("v1.0.2", "https://example.com/v102", prerelease = false),
                UpdateChannel.STABLE,
            )

        assertEquals(
            UpdateCheckResult.UpToDate("1.1.0-dev.4", UpdateChannel.STABLE, "1.0.2"),
            result,
        )
        assertEquals(
            "You're up to date. Latest Stable is v1.0.2; installed 1.1.0-dev.4 is newer.",
            upToDateMessage(result as UpdateCheckResult.UpToDate),
        )
    }

    @Test
    fun `up to date message names channel latest when equal`() {
        val result =
            evaluateUpdate(
                "1.1.0-dev.4",
                ReleaseInfo("v1.1.0-dev.4", "https://example.com/dev4", prerelease = true),
                UpdateChannel.BETA,
            )

        assertEquals(
            "You're up to date. Latest Beta is v1.1.0-dev.4; installed 1.1.0-dev.4.",
            upToDateMessage(result as UpdateCheckResult.UpToDate),
        )
    }

    @Test
    fun `apk asset url parsed and carried into update available`() {
        val json =
            """
            [{"tag_name":"v1.2.0","html_url":"https://example.com/v120","prerelease":false,
              "assets":[
                {"name":"AuroraEQ-1.2.0.apk.asc","browser_download_url":"https://example.com/a.asc"},
                {"name":"AuroraEQ-1.2.0.apk","browser_download_url":"https://example.com/a.apk"}
              ]}]
            """
                .trimIndent()

        val picked = pickLatestRelease(parseReleases(json), UpdateChannel.STABLE)
        assertEquals("https://example.com/a.apk", picked?.apkUrl)
        assertEquals(
            UpdateCheckResult.UpdateAvailable(
                "1.2.0",
                "https://example.com/v120",
                "https://example.com/a.apk",
            ),
            evaluateUpdate("1.1.0", picked, UpdateChannel.STABLE),
        )
    }

    @Test
    fun `default channel follows build type`() {
        assertEquals(UpdateChannel.BETA, defaultUpdateChannel("1.1.0-dev.2", "development"))
        assertEquals(UpdateChannel.BETA, defaultUpdateChannel("1.1.0-dev.2", "stable"))
        assertEquals(UpdateChannel.BETA, defaultUpdateChannel("1.1.0", "development"))
        assertEquals(UpdateChannel.STABLE, defaultUpdateChannel("1.0.2", "stable"))
    }
}
