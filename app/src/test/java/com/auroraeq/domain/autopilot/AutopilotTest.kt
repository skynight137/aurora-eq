package com.auroraeq.app.domain.autopilot

import com.auroraeq.app.domain.model.EQ_BAND_COUNT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutopilotTest {

    @Test
    fun `silent fft gives silence energies and offsets decay to zero`() {
        val energies = bandEnergiesDb(ByteArray(1024), 48_000_000)
        assertEquals(EQ_BAND_COUNT, energies.size)
        assertFalse(hasSignal(energies))

        var offsets = List(EQ_BAND_COUNT) { 2f }
        repeat(50) { offsets = nextAutopilotOffsets(offsets, energies) }
        assertTrue(offsets.all { kotlin.math.abs(it) < 0.01f })
    }

    @Test
    fun `strong band gets boost weak band gets cut within bounds`() {
        // Low bands loud, high bands quiet.
        val energies = List(EQ_BAND_COUNT) { i -> if (i < 10) -10f else -50f }
        assertTrue(hasSignal(energies))

        var offsets = List(EQ_BAND_COUNT) { 0f }
        repeat(100) { offsets = nextAutopilotOffsets(offsets, energies) }
        assertTrue(offsets[0] > 0f)
        assertTrue(offsets[30] < 0f)
        assertTrue(offsets.all { it in -AUTOPILOT_MAX_OFFSET_DB..AUTOPILOT_MAX_OFFSET_DB })
    }

    @Test
    fun `fft energy lands near the tone frequency`() {
        // 1024-point FFT at 48 kHz: bin width 46.875 Hz; put energy at bin 21 (~984 Hz).
        val fft = ByteArray(1024)
        fft[2 * 21] = 100
        fft[2 * 21 + 1] = 0
        val energies = bandEnergiesDb(fft, 48_000_000)
        val peakBand = energies.indices.maxByOrNull { energies[it] }!!
        // 1000 Hz is band index 17.
        assertTrue("peak band $peakBand", peakBand in 16..18)
    }

    @Test
    fun `one capture only moves offsets partway (smoothing)`() {
        val energies = List(EQ_BAND_COUNT) { i -> if (i < 10) -10f else -50f }
        val offsets = nextAutopilotOffsets(List(EQ_BAND_COUNT) { 0f }, energies)
        assertTrue(offsets.all { kotlin.math.abs(it) < 1f })
    }

    @Test
    fun `effective band gain is user plus offset clamped to band range`() {
        assertEquals(3.5f, effectiveBandGainDb(2f, 1.5f), 0.001f)
        assertEquals(12f, effectiveBandGainDb(11f, 3f), 0.001f)
        assertEquals(-12f, effectiveBandGainDb(-11f, -3f), 0.001f)
        assertEquals(2f, effectiveBandGainDb(2f, 0f), 0.001f)
    }
}
