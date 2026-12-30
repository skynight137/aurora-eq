package com.auroraeq.app.automation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AutomationIntentsTest {

    @Test
    fun `apply preset parses and trims the name`() {
        assertEquals(
            AutomationCommand.ApplyPreset("HD 600"),
            parseAutomationCommand(
                AutomationIntents.ACTION_APPLY_PRESET,
                mapOf(AutomationIntents.EXTRA_PRESET_NAME to "  HD 600  "),
            ),
        )
    }

    @Test
    fun `apply preset without a usable name is ignored`() {
        assertNull(parseAutomationCommand(AutomationIntents.ACTION_APPLY_PRESET, emptyMap()))
        assertNull(
            parseAutomationCommand(
                AutomationIntents.ACTION_APPLY_PRESET,
                mapOf(AutomationIntents.EXTRA_PRESET_NAME to "   "),
            ),
        )
        assertNull(
            parseAutomationCommand(
                AutomationIntents.ACTION_APPLY_PRESET,
                mapOf(AutomationIntents.EXTRA_PRESET_NAME to 42),
            ),
        )
    }

    @Test
    fun `set eq enabled accepts boolean and string extras`() {
        assertEquals(
            AutomationCommand.SetEqEnabled(true),
            parseAutomationCommand(
                AutomationIntents.ACTION_SET_EQ_ENABLED,
                mapOf(AutomationIntents.EXTRA_ENABLED to true),
            ),
        )
        assertEquals(
            AutomationCommand.SetEqEnabled(false),
            parseAutomationCommand(
                AutomationIntents.ACTION_SET_EQ_ENABLED,
                mapOf(AutomationIntents.EXTRA_ENABLED to "false"),
            ),
        )
    }

    @Test
    fun `set eq enabled without a usable extra is ignored`() {
        assertNull(parseAutomationCommand(AutomationIntents.ACTION_SET_EQ_ENABLED, emptyMap()))
        assertNull(
            parseAutomationCommand(
                AutomationIntents.ACTION_SET_EQ_ENABLED,
                mapOf(AutomationIntents.EXTRA_ENABLED to "yes"),
            ),
        )
    }

    @Test
    fun `toggle needs no extras and unknown actions are ignored`() {
        assertEquals(
            AutomationCommand.ToggleEq,
            parseAutomationCommand(AutomationIntents.ACTION_TOGGLE_EQ, emptyMap()),
        )
        assertNull(parseAutomationCommand("com.auroraeq.app.DELETE_EVERYTHING", emptyMap()))
        assertNull(parseAutomationCommand(null, emptyMap()))
    }
}
