package com.auroraeq.app.domain.genre

import com.auroraeq.app.domain.model.EQ_BAND_COUNT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GenrePresetsTest {

    @Test
    fun `all seven genres exist with 31 in-range bands`() {
        assertEquals(
            listOf("flat", "bass", "vocal", "jazz", "classic", "rock", "pop"),
            GENRE_PRESETS.map { it.id },
        )
        GENRE_PRESETS.forEach { genre ->
            assertEquals(EQ_BAND_COUNT, genre.bandGainsDb.size)
            assertTrue(genre.bandGainsDb.all { it in -12f..12f })
        }
    }

    @Test
    fun `flat is all zero and bass boosts lows over highs`() {
        assertTrue(genrePresetById("flat")!!.bandGainsDb.all { it == 0f })
        val bass = genrePresetById("bass")!!.bandGainsDb
        assertTrue(bass[4] > 4f) // 50 Hz
        assertTrue(bass[4] > bass[24]) // low boost above 8 kHz
    }

    @Test
    fun `vocal boosts presence and preamp compensates max boost`() {
        val vocal = genrePresetById("vocal")!!
        assertTrue(vocal.bandGainsDb[21] > 3f) // 2.5 kHz presence
        assertTrue(vocal.preampGainDb < 0f)
        assertEquals(0f, genrePresetById("flat")!!.preampGainDb)
    }

    @Test
    fun `active genre derived from bands and preamp, manual band edit clears it`() {
        val jazz = genrePresetById("jazz")!!
        assertEquals(
            "jazz",
            activeGenreId(jazz.bandGainsDb, jazz.bandGainsDb, jazz.preampGainDb),
        )
        val edited = jazz.bandGainsDb.toMutableList().also { it[10] += 0.5f }
        assertNull(activeGenreId(edited, jazz.bandGainsDb, jazz.preampGainDb))
        assertNull(activeGenreId(jazz.bandGainsDb, jazz.bandGainsDb, jazz.preampGainDb + 1f))
    }
}
