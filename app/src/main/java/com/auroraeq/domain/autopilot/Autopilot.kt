package com.auroraeq.app.domain.autopilot

import com.auroraeq.app.domain.model.EQ_BAND_COUNT
import com.auroraeq.app.domain.model.EQ_BAND_FREQUENCIES_HZ
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Autopilot EQ: small adaptive band offsets that follow the live output spectrum.
 *
 * Signal path: [android.media.audiofx.Visualizer] on audio session 0 (the output mix — the same
 * session Aurora's DynamicsProcessing attaches to) delivers FFT captures. That needs the
 * RECORD_AUDIO runtime permission plus MODIFY_AUDIO_SETTINGS. Whether session 0 actually yields
 * non-silent data depends on the device/OEM (Android 12 MIUI included); when captures stay silent
 * the offsets decay to zero and the UI reports no signal instead of pretending to adapt.
 *
 * Safety bounds: offsets are clamped to ±[MAX_OFFSET_DB] dB, derived from each band's energy
 * relative to the mean band energy (so overall volume does not pump the EQ), scaled down by
 * [RESPONSE], and smoothed per capture so the curve moves slowly. Turning autopilot off reapplies
 * the user's own chain untouched — offsets are never persisted into the user curve.
 */
const val AUTOPILOT_MAX_OFFSET_DB = 3f
private const val RESPONSE = 0.15f
private const val SMOOTHING = 0.2f

/** Mean band level (dBFS-ish) below which the capture counts as silence. */
const val AUTOPILOT_SILENCE_DB = -70f

/**
 * Per-band energy in dB from a Visualizer FFT capture. Visualizer FFT layout: byte 0 = DC real,
 * byte 1 = Nyquist real, then (real, imaginary) byte pairs per bin. Bin k center frequency is k *
 * sampleRate / captureSize. Each EQ band averages the magnitude of bins within its 1/3-octave span
 * (center / 2^(1/6) .. center * 2^(1/6)); bands with no bin take the nearest bin.
 */
fun bandEnergiesDb(fft: ByteArray, samplingRateMilliHz: Int): List<Float> {
    val captureSize = fft.size
    if (captureSize < 4 || samplingRateMilliHz <= 0)
        return List(EQ_BAND_COUNT) { AUTOPILOT_SILENCE_DB }
    val sampleRateHz = samplingRateMilliHz / 1000f
    val binCount = captureSize / 2
    val magnitudes =
        FloatArray(binCount) { k ->
            when (k) {
                0 -> kotlin.math.abs(fft[0].toFloat())
                binCount - 1 -> kotlin.math.abs(fft[1].toFloat())
                else -> hypot(fft[2 * k].toFloat(), fft[2 * k + 1].toFloat())
            }
        }
    val binHz = sampleRateHz / captureSize
    return EQ_BAND_FREQUENCIES_HZ.map { center ->
        val low = center / 1.122f
        val high = center * 1.122f
        var sumSquares = 0f
        var count = 0
        for (k in 1 until binCount) {
            val freq = k * binHz
            if (freq in low..high) {
                sumSquares += magnitudes[k] * magnitudes[k]
                count++
            }
        }
        val magnitude =
            if (count > 0) {
                sqrt(sumSquares / count)
            } else {
                val nearest = (center / binHz).toInt().coerceIn(1, binCount - 1)
                magnitudes[nearest]
            }
        // Full-scale byte magnitude is ~128; dB relative to that.
        if (magnitude <= 0f) AUTOPILOT_SILENCE_DB
        else (20f * log10(magnitude / 128f)).coerceAtLeast(AUTOPILOT_SILENCE_DB)
    }
}

/** True when the capture carries audible signal rather than digital silence. */
fun hasSignal(bandEnergiesDb: List<Float>): Boolean =
    bandEnergiesDb.average() > AUTOPILOT_SILENCE_DB + 5f

/**
 * Next smoothed offsets from the current [previous] offsets and one capture's [bandEnergiesDb].
 * Bands stronger than the mean get a small boost, weaker bands a small cut (following the
 * spectrum), clamped to ±[AUTOPILOT_MAX_OFFSET_DB]. Silence decays offsets back toward zero.
 */
fun nextAutopilotOffsets(previous: List<Float>, bandEnergiesDb: List<Float>): List<Float> {
    val targets =
        if (!hasSignal(bandEnergiesDb)) {
            List(EQ_BAND_COUNT) { 0f }
        } else {
            val mean = bandEnergiesDb.average().toFloat()
            bandEnergiesDb.map { energy ->
                ((energy - mean) * RESPONSE).coerceIn(
                    -AUTOPILOT_MAX_OFFSET_DB,
                    AUTOPILOT_MAX_OFFSET_DB,
                )
            }
        }
    return List(EQ_BAND_COUNT) { i ->
        val prev = previous.getOrElse(i) { 0f }
        prev + SMOOTHING * (targets[i] - prev)
    }
}

/** Gain actually applied to a band: the user's own gain plus the autopilot offset, clamped. */
fun effectiveBandGainDb(userGainDb: Float, offsetDb: Float): Float =
    (userGainDb + offsetDb).coerceIn(-12f, 12f)
