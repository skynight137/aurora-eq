package com.auroraeq.app.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EqToggleLogicTest {

    @Test
    fun `toggle flips eq enabled both ways`() {
        assertFalse(toggledEqEnabled(true))
        assertTrue(toggledEqEnabled(false))
    }

    @Test
    fun `state label matches enabled flag`() {
        assertEquals("EQ On", eqStateLabel(true))
        assertEquals("EQ Off", eqStateLabel(false))
    }
}
