package com.auroraeq.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.auroraeq.app.data.repository.EqRepository
import com.auroraeq.app.data.store.ChainStore
import com.auroraeq.app.data.store.PresetStore
import com.auroraeq.app.domain.model.PRESET_SOURCE_AUTOEQ
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Covers active-preset tracking: applying a preset marks it active (persisted), applying another
 * moves the marker, deleting the active preset clears it, and AutoEq imports carry their source.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EqRepositoryActivePresetTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun clearPrefs() {
        context.getSharedPreferences("aurora_eq_prefs", Context.MODE_PRIVATE).edit().clear().apply()
    }

    private fun newRepository() = EqRepository(ChainStore(context), PresetStore(context))

    @Test
    fun `applying presets moves the active marker and persists it`() {
        val repository = newRepository()
        repository.saveCurrentAsPreset("One")
        repository.saveCurrentAsPreset("Two")
        val (one, two) = repository.presets.value
        assertNull(repository.activePresetId.value)

        repository.applyPreset(one.id)
        assertEquals(one.id, repository.activePresetId.value)

        repository.applyPreset(two.id)
        assertEquals(two.id, repository.activePresetId.value)
        assertEquals(two.id, newRepository().activePresetId.value)

        repository.deletePreset(two.id)
        assertNull(repository.activePresetId.value)
    }

    @Test
    fun `automation apply by name also marks active`() {
        val repository = newRepository()
        repository.saveCurrentAsPreset("Bass Boost")
        val preset = repository.presets.value.single()

        assertEquals(true, repository.applyPresetByName("bass boost"))
        assertEquals(preset.id, repository.activePresetId.value)
    }

    @Test
    fun `autoeq import carries autoeq source, saved preset does not`() {
        val repository = newRepository()
        val saved =
            repository.importAutoEqPreset(
                "Preamp: -6.5 dB\nFilter 1: ON PK Fc 1000 Hz Gain 3.0 dB Q 1.41",
                "HD 600",
            )
        repository.saveCurrentAsPreset("Mine")

        assertEquals("HD 600", saved)
        assertEquals(
            PRESET_SOURCE_AUTOEQ,
            repository.presets.value.first { it.name == "HD 600" }.source,
        )
        assertNull(repository.presets.value.first { it.name == "Mine" }.source)
    }

    @Test
    fun `manual chain edit clears active marker`() {
        val repository = newRepository()
        repository.saveCurrentAsPreset("One")
        val preset = repository.presets.value.single()
        repository.applyPreset(preset.id)
        assertEquals(preset.id, repository.activePresetId.value)

        repository.setPreampGain(3f)
        assertNull(repository.activePresetId.value)
    }
}
