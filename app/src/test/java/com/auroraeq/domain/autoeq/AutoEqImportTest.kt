package com.auroraeq.app.domain.autoeq

import com.auroraeq.app.domain.model.EQ_BAND_COUNT
import com.auroraeq.app.domain.model.EQ_BAND_FREQUENCIES_HZ
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoEqImportTest {

    private val parametricSample =
        """
        Preamp: -6.5 dB
        Filter 1: ON LSC Fc 105 Hz Gain 5.5 dB Q 0.70
        Filter 2: ON PK Fc 220 Hz Gain -2.0 dB Q 1.00
        Filter 3: ON PK Fc 1000 Hz Gain 3.0 dB Q 1.41
        Filter 4: OFF PK Fc 5000 Hz Gain 9.0 dB Q 1.00
        Filter 5: ON HSC Fc 8000 Hz Gain -4.0 dB Q 0.70
        """
            .trimIndent()

    @Test
    fun `parametric preset parses preamp and enabled filters only`() {
        val preset = parseAutoEq(parametricSample)

        assertNotNull(preset)
        preset!!
        assertEquals(-6.5f, preset.preampDb, 0.001f)
        assertEquals(4, preset.filterCount)
        assertEquals(EQ_BAND_COUNT, preset.bandGainsDb.size)
    }

    @Test
    fun `peaking filter peaks at its center band`() {
        val preset = parseAutoEq("Filter 1: ON PK Fc 1000 Hz Gain 6.0 dB Q 1.41")!!

        val centerIndex = EQ_BAND_FREQUENCIES_HZ.indexOf(1000)
        assertEquals(6.0f, preset.bandGainsDb[centerIndex], 0.05f)
        // Far away bands are essentially untouched.
        assertEquals(0.0f, preset.bandGainsDb[0], 0.1f)
        assertEquals(0.0f, preset.bandGainsDb[EQ_BAND_COUNT - 1], 0.1f)
        // Neighbours get a partial lift, monotonically less than the center.
        assertTrue(preset.bandGainsDb[centerIndex - 1] in 0.5f..5.9f)
        assertTrue(preset.bandGainsDb[centerIndex + 1] in 0.5f..5.9f)
    }

    @Test
    fun `low shelf boosts below its corner and not above`() {
        val preset = parseAutoEq("Filter 1: ON LSC Fc 105 Hz Gain 5.5 dB Q 0.70")!!

        assertEquals(5.5f, preset.bandGainsDb[0], 0.2f)
        val highIndex = EQ_BAND_FREQUENCIES_HZ.indexOf(10000)
        assertEquals(0.0f, preset.bandGainsDb[highIndex], 0.1f)
    }

    @Test
    fun `band gains clamp to the domain limit`() {
        val preset =
            parseAutoEq(
                """
                Preamp: -30.0 dB
                Filter 1: ON PK Fc 1000 Hz Gain 15.0 dB Q 0.50
                Filter 2: ON PK Fc 1000 Hz Gain 15.0 dB Q 0.50
                """
                    .trimIndent()
            )!!

        val centerIndex = EQ_BAND_FREQUENCIES_HZ.indexOf(1000)
        assertEquals(12.0f, preset.bandGainsDb[centerIndex], 0.001f)
        assertEquals(-20.0f, preset.preampDb, 0.001f)
    }

    @Test
    fun `graphic eq gains interpolate in log frequency`() {
        val preset =
            parseAutoEq("GraphicEQ: 20 2.0; 1000 6.0; 20000 -3.0")!!

        assertEquals(3, preset.filterCount)
        assertEquals(2.0f, preset.bandGainsDb[0], 0.001f)
        val centerIndex = EQ_BAND_FREQUENCIES_HZ.indexOf(1000)
        assertEquals(6.0f, preset.bandGainsDb[centerIndex], 0.001f)
        assertEquals(-3.0f, preset.bandGainsDb[EQ_BAND_COUNT - 1], 0.001f)
        // Between 20 Hz and 1000 Hz the curve rises monotonically.
        val rising = preset.bandGainsDb.subList(0, centerIndex + 1)
        assertEquals(rising.sorted(), rising)
    }

    @Test
    fun `non autoeq text is rejected`() {
        assertNull(parseAutoEq("{\"name\":\"preset\"}"))
        assertNull(parseAutoEq(""))
        assertNull(parseAutoEq("Filter 1: OFF PK Fc 1000 Hz Gain 6.0 dB Q 1.00"))
        assertFalse(looksLikeAutoEq("{\"name\":\"preset\"}"))
        assertTrue(looksLikeAutoEq(parametricSample))
    }

    @Test
    fun `converted chain carries preamp and linked eq`() {
        val chain = parseAutoEq(parametricSample)!!.toSignalChain()

        assertTrue(chain.preamp.enabled)
        assertEquals(-6.5f, chain.preamp.gainDb, 0.001f)
        assertTrue(chain.eq.enabled)
        assertTrue(chain.eq.linked)
        assertEquals(chain.eq.left.bandGainsDb, chain.eq.right.bandGainsDb)
    }
}
