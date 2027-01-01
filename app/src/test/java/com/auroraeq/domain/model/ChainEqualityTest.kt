package com.auroraeq.app.domain.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChainEqualityTest {

    private val base = SignalChainState()

    @Test
    fun `identical and float-noise chains are equal`() {
        assertTrue(chainsEqual(base, SignalChainState()))
        assertTrue(chainsEqual(base, base.copy(preamp = base.preamp.copy(gainDb = 0.0005f))))
    }

    @Test
    fun `band preamp and stage changes are dirty`() {
        val bandChanged =
            base.copy(
                eq =
                    base.eq.copy(
                        left =
                            base.eq.left.copy(
                                bandGainsDb =
                                    base.eq.left.bandGainsDb.mapIndexed { i, g ->
                                        if (i == 10) g + 1f else g
                                    },
                            ),
                    ),
            )
        assertFalse(chainsEqual(base, bandChanged))
        assertFalse(chainsEqual(base, base.copy(preamp = base.preamp.copy(gainDb = 1f))))
        assertFalse(chainsEqual(base, base.copy(eq = base.eq.copy(enabled = false))))
        assertFalse(
            chainsEqual(base, base.copy(compressor = base.compressor.copy(enabled = true))),
        )
        assertFalse(chainsEqual(base, base.copy(spatial = base.spatial.copy(strength = 100))))
    }
}
