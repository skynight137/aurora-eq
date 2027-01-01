package com.auroraeq.app.domain.model

import kotlin.math.abs

/**
 * True when two chains match within float tolerance — the dirty-check behind the Active preset
 * marker: any manual band/preamp/stage change away from the applied preset's snapshot makes the
 * chains unequal and the marker clears. Tolerance absorbs float round-trips through persistence.
 */
fun chainsEqual(a: SignalChainState, b: SignalChainState, epsilon: Float = 0.001f): Boolean {
    fun close(x: Float, y: Float) = abs(x - y) <= epsilon
    fun gainsClose(x: List<Float>, y: List<Float>) =
        x.size == y.size && x.zip(y).all { (u, v) -> close(u, v) }
    return a.preamp.enabled == b.preamp.enabled &&
        close(a.preamp.gainDb, b.preamp.gainDb) &&
        a.hpf.enabled == b.hpf.enabled &&
        close(a.hpf.cutoffHz, b.hpf.cutoffHz) &&
        a.hpf.slope == b.hpf.slope &&
        a.subShelf.enabled == b.subShelf.enabled &&
        a.subShelf.linked == b.subShelf.linked &&
        close(a.subShelf.freqHz, b.subShelf.freqHz) &&
        close(a.subShelf.leftGainDb, b.subShelf.leftGainDb) &&
        close(a.subShelf.rightGainDb, b.subShelf.rightGainDb) &&
        a.eq.enabled == b.eq.enabled &&
        a.eq.linked == b.eq.linked &&
        gainsClose(a.eq.left.bandGainsDb, b.eq.left.bandGainsDb) &&
        gainsClose(a.eq.right.bandGainsDb, b.eq.right.bandGainsDb) &&
        a.airShelf.enabled == b.airShelf.enabled &&
        a.airShelf.linked == b.airShelf.linked &&
        close(a.airShelf.freqHz, b.airShelf.freqHz) &&
        close(a.airShelf.leftGainDb, b.airShelf.leftGainDb) &&
        close(a.airShelf.rightGainDb, b.airShelf.rightGainDb) &&
        a.lpf.enabled == b.lpf.enabled &&
        close(a.lpf.cutoffHz, b.lpf.cutoffHz) &&
        a.lpf.slope == b.lpf.slope &&
        a.compressor.enabled == b.compressor.enabled &&
        close(a.compressor.thresholdDb, b.compressor.thresholdDb) &&
        close(a.compressor.ratio, b.compressor.ratio) &&
        close(a.compressor.attackMs, b.compressor.attackMs) &&
        close(a.compressor.releaseMs, b.compressor.releaseMs) &&
        a.limiter.enabled == b.limiter.enabled &&
        close(a.limiter.ceilingDb, b.limiter.ceilingDb) &&
        close(a.limiter.attackMs, b.limiter.attackMs) &&
        close(a.limiter.releaseMs, b.limiter.releaseMs) &&
        a.outputGain.enabled == b.outputGain.enabled &&
        close(a.outputGain.gainDb, b.outputGain.gainDb) &&
        a.spatial.enabled == b.spatial.enabled &&
        a.spatial.strength == b.spatial.strength
}
