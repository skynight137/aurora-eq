package com.auroraeq.app.domain.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AutoProfileTest {

    private val rules =
        AutoProfileRules(
            outputPresets =
                mapOf(
                    OutputCategory.SPEAKER to "speaker-preset",
                    OutputCategory.BLUETOOTH_USB to "bt-preset",
                ),
            appPresets = mapOf("com.spotify.music" to "spotify-preset"),
        )
    private val valid = setOf("speaker-preset", "bt-preset", "spotify-preset")

    @Test
    fun `app profile wins over output profile`() {
        val resolved =
            resolveAutoPreset(
                rules,
                OutputCategory.BLUETOOTH_USB,
                listOf("com.spotify.music"),
                valid,
            )

        assertEquals("spotify-preset", resolved)
    }

    @Test
    fun `output profile applies when no assigned app is playing`() {
        val resolved =
            resolveAutoPreset(
                rules,
                OutputCategory.BLUETOOTH_USB,
                listOf("com.google.android.youtube"),
                valid,
            )

        assertEquals("bt-preset", resolved)
    }

    @Test
    fun `most recent assigned app decides`() {
        val twoApps =
            rules.copy(
                appPresets =
                    mapOf(
                        "com.spotify.music" to "spotify-preset",
                        "com.example.player" to "bt-preset",
                    ),
            )

        val resolved =
            resolveAutoPreset(
                twoApps,
                OutputCategory.SPEAKER,
                listOf("com.example.player", "com.spotify.music"),
                valid,
            )

        assertEquals("bt-preset", resolved)
    }

    @Test
    fun `deleted preset assignments are ignored`() {
        val resolved =
            resolveAutoPreset(
                rules,
                OutputCategory.BLUETOOTH_USB,
                listOf("com.spotify.music"),
                valid - "spotify-preset",
            )

        assertEquals("bt-preset", resolved)
        assertNull(
            resolveAutoPreset(rules, OutputCategory.WIRED, emptyList(), valid),
        )
    }

    @Test
    fun `decider applies first target and never repeats it`() {
        val decider = AutoProfileDecider(debounceMs = 1500)

        assertEquals(
            AutoProfileDecider.Decision.Apply("a"),
            decider.onTarget("a", nowMs = 0),
        )
        assertEquals(AutoProfileDecider.Decision.None, decider.onTarget("a", nowMs = 5000))
        assertEquals(AutoProfileDecider.Decision.None, decider.onTarget(null, nowMs = 6000))
    }

    @Test
    fun `decider defers flapping target then applies latest on tick`() {
        val decider = AutoProfileDecider(debounceMs = 1500)

        decider.onTarget("a", nowMs = 0)
        assertEquals(
            AutoProfileDecider.Decision.Defer(1000),
            decider.onTarget("b", nowMs = 500),
        )
        // A newer target replaces the pending one.
        assertEquals(
            AutoProfileDecider.Decision.Defer(700),
            decider.onTarget("c", nowMs = 800),
        )
        assertEquals(
            AutoProfileDecider.Decision.Apply("c"),
            decider.onTick(nowMs = 1500),
        )
        assertEquals(AutoProfileDecider.Decision.None, decider.onTick(nowMs = 3000))
    }

    @Test
    fun `decider drops pending when target returns to live preset`() {
        val decider = AutoProfileDecider(debounceMs = 1500)

        decider.onTarget("a", nowMs = 0)
        decider.onTarget("b", nowMs = 500)
        assertEquals(AutoProfileDecider.Decision.None, decider.onTarget("a", nowMs = 900))
        assertEquals(AutoProfileDecider.Decision.None, decider.onTick(nowMs = 2000))
    }

    @Test
    fun `manual apply suppresses immediate auto re-apply`() {
        val decider = AutoProfileDecider(debounceMs = 1500)

        decider.noteManualApply("a", nowMs = 1000)
        assertEquals(AutoProfileDecider.Decision.None, decider.onTarget("a", nowMs = 1100))
        assertEquals(
            AutoProfileDecider.Decision.Defer(1400),
            decider.onTarget("b", nowMs = 1100),
        )
    }
}
