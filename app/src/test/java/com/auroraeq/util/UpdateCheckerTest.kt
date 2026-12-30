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
            {"tag_name":"v1.1.0","html_url":"https://github.com/skynight137/aurora-eq/releases/tag/v1.1.0","draft":false}
            """
                .trimIndent()

        assertEquals(
            "v1.1.0" to "https://github.com/skynight137/aurora-eq/releases/tag/v1.1.0",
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
        val latest = "v1.1.0" to "https://example.com/v1.1.0"

        assertEquals(
            UpdateCheckResult.UpdateAvailable("1.1.0", "https://example.com/v1.1.0"),
            evaluateUpdate("1.0.2", latest),
        )
        assertEquals(
            UpdateCheckResult.UpdateAvailable("1.1.0", "https://example.com/v1.1.0"),
            evaluateUpdate("1.1.0-dev.1", latest),
        )
        assertEquals(UpdateCheckResult.UpToDate("1.1.0"), evaluateUpdate("1.1.0", latest))
        assertEquals(
            UpdateCheckResult.UpToDate("1.2.0-dev.1"),
            evaluateUpdate("1.2.0-dev.1", latest),
        )
        assertEquals(UpdateCheckResult.Failed, evaluateUpdate("1.0.2", null))
    }
}
