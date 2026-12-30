package com.auroraeq.app.domain.autoeq

import com.auroraeq.app.domain.model.EQ_BAND_FREQUENCIES_HZ
import com.auroraeq.app.domain.model.EqChannelState
import com.auroraeq.app.domain.model.EqLimits
import com.auroraeq.app.domain.model.EqState
import com.auroraeq.app.domain.model.PreampState
import com.auroraeq.app.domain.model.SignalChainState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Import support for AutoEq (https://github.com/jaakkopasanen/AutoEq) headphone correction presets.
 * Two export shapes are accepted:
 *
 * - ParametricEQ text: a `Preamp: -6.5 dB` line plus `Filter N: ON PK Fc 105 Hz Gain -3.2 dB Q
 *   0.70` lines (PK peaking, LSC low shelf, HSC high shelf; OFF filters are skipped).
 * - GraphicEQ text: one `GraphicEQ: 20 -1.2; 25 -0.8; ...` line of frequency/gain pairs.
 *
 * Aurora EQ is a 31-band graphic EQ, not a parametric one, so parametric filters are converted by
 * evaluating each biquad's magnitude response (RBJ cookbook coefficients at 48 kHz) at every band
 * center frequency and summing in dB. Narrow corrections narrower than a 1/3-octave band are
 * therefore approximated, which is inherent to the graphic-EQ surface. GraphicEQ gains are
 * interpolated in log-frequency. Band gains clamp to [EqLimits.BAND_GAIN_DB] and the AutoEq preamp
 * (headroom for boosts, required to avoid clipping) clamps to [EqLimits.PREAMP_GAIN_DB].
 */
data class AutoEqPreset(
    val preampDb: Float,
    val bandGainsDb: List<Float>,
    val filterCount: Int,
) {
    /** Full chain: AutoEq preamp + EQ curve, every other stage at its default. */
    fun toSignalChain(): SignalChainState =
        SignalChainState(
            preamp = PreampState(enabled = true, gainDb = preampDb),
            eq =
                EqState(
                    enabled = true,
                    linked = true,
                    left = EqChannelState(bandGainsDb),
                    right = EqChannelState(bandGainsDb),
                ),
        )
}

private enum class FilterType {
    PEAKING,
    LOW_SHELF,
    HIGH_SHELF,
}

private data class ParametricFilter(
    val type: FilterType,
    val freqHz: Double,
    val gainDb: Double,
    val q: Double,
)

private const val SAMPLE_RATE_HZ = 48000.0

private val PREAMP_REGEX = Regex("""(?im)^\s*Preamp:\s*(-?\d+(?:\.\d+)?)\s*dB""")

private val FILTER_REGEX =
    Regex(
        """(?im)^\s*Filter\s+\d+:\s+(ON|OFF)\s+(PK|LSC|HSC|LP|HP|BP|NOTCH|AP)\s+Fc\s+(\d+(?:\.\d+)?)\s*Hz\s+Gain\s+(-?\d+(?:\.\d+)?)\s*dB\s+Q\s+(\d+(?:\.\d+)?)""",
    )

private val GRAPHIC_EQ_REGEX = Regex("""(?im)^\s*GraphicEQ:\s*(.+)$""")

/** True when [text] looks like an AutoEq export rather than an Aurora EQ preset JSON. */
fun looksLikeAutoEq(text: String): Boolean =
    FILTER_REGEX.containsMatchIn(text) || GRAPHIC_EQ_REGEX.containsMatchIn(text)

/**
 * Parses [text] as an AutoEq preset, or returns null when it contains no usable filters/gains.
 * Malformed individual lines are ignored; a file with zero valid filters is rejected whole.
 */
fun parseAutoEq(text: String): AutoEqPreset? {
    val preampDb =
        PREAMP_REGEX.find(text)
            ?.groupValues
            ?.get(1)
            ?.toFloatOrNull()
            ?.coerceIn(
                EqLimits.PREAMP_GAIN_DB,
            ) ?: 0f

    val filters =
        FILTER_REGEX.findAll(text)
            .filter { it.groupValues[1].equals("ON", ignoreCase = true) }
            .mapNotNull { match ->
                val type =
                    when (match.groupValues[2].uppercase()) {
                        "PK" -> FilterType.PEAKING
                        "LSC" -> FilterType.LOW_SHELF
                        "HSC" -> FilterType.HIGH_SHELF
                        else -> return@mapNotNull null
                    }
                val freq = match.groupValues[3].toDoubleOrNull() ?: return@mapNotNull null
                val gain = match.groupValues[4].toDoubleOrNull() ?: return@mapNotNull null
                val q = match.groupValues[5].toDoubleOrNull() ?: return@mapNotNull null
                if (freq <= 0.0 || freq >= SAMPLE_RATE_HZ / 2 || q <= 0.0) {
                    return@mapNotNull null
                }
                ParametricFilter(type, freq, gain, q)
            }
            .toList()

    if (filters.isNotEmpty()) {
        val gains = EQ_BAND_FREQUENCIES_HZ.map { bandHz ->
            filters
                .sumOf { magnitudeDb(it, bandHz.toDouble()) }
                .toFloat()
                .coerceIn(EqLimits.BAND_GAIN_DB)
        }
        return AutoEqPreset(preampDb, gains, filters.size)
    }

    val graphicLine = GRAPHIC_EQ_REGEX.find(text)?.groupValues?.get(1) ?: return null
    val points =
        graphicLine
            .split(';')
            .mapNotNull { pair ->
                val parts = pair.trim().split(Regex("""\s+"""))
                if (parts.size != 2) return@mapNotNull null
                val freq = parts[0].toDoubleOrNull() ?: return@mapNotNull null
                val gain = parts[1].toDoubleOrNull() ?: return@mapNotNull null
                if (freq <= 0.0) null else freq to gain
            }
            .sortedBy { it.first }
    if (points.isEmpty()) return null

    val gains = EQ_BAND_FREQUENCIES_HZ.map { bandHz ->
        interpolateLogFrequency(points, bandHz.toDouble())
            .toFloat()
            .coerceIn(
                EqLimits.BAND_GAIN_DB,
            )
    }
    return AutoEqPreset(preampDb, gains, points.size)
}

private fun interpolateLogFrequency(points: List<Pair<Double, Double>>, freqHz: Double): Double {
    if (freqHz <= points.first().first) return points.first().second
    if (freqHz >= points.last().first) return points.last().second
    val upper = points.first { it.first >= freqHz }
    val lower = points.last { it.first <= freqHz }
    if (upper.first == lower.first) return upper.second
    val t =
        (kotlin.math.ln(freqHz) - kotlin.math.ln(lower.first)) /
            (kotlin.math.ln(upper.first) - kotlin.math.ln(lower.first))
    return lower.second + t * (upper.second - lower.second)
}

/** Magnitude response in dB of one RBJ biquad at [freqHz]. */
private fun magnitudeDb(filter: ParametricFilter, freqHz: Double): Double {
    val a = 10.0.pow(filter.gainDb / 40.0)
    val w0 = 2.0 * PI * filter.freqHz / SAMPLE_RATE_HZ
    val cosW0 = cos(w0)
    val sinW0 = sin(w0)
    val alpha = sinW0 / (2.0 * filter.q)

    val b0: Double
    val b1: Double
    val b2: Double
    val a0: Double
    val a1: Double
    val a2: Double
    when (filter.type) {
        FilterType.PEAKING -> {
            b0 = 1.0 + alpha * a
            b1 = -2.0 * cosW0
            b2 = 1.0 - alpha * a
            a0 = 1.0 + alpha / a
            a1 = -2.0 * cosW0
            a2 = 1.0 - alpha / a
        }
        FilterType.LOW_SHELF -> {
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
            b0 = a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)
            b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)
            b2 = a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)
            a0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
            a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW0)
            a2 = (a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha
        }
        FilterType.HIGH_SHELF -> {
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
            b0 = a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)
            b1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)
            b2 = a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)
            a0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
            a1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW0)
            a2 = (a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha
        }
    }

    val w = 2.0 * PI * freqHz / SAMPLE_RATE_HZ
    val cosW = cos(w)
    val cos2W = cos(2.0 * w)
    val sinW = sin(w)
    val sin2W = sin(2.0 * w)
    val numRe = b0 + b1 * cosW + b2 * cos2W
    val numIm = -(b1 * sinW + b2 * sin2W)
    val denRe = a0 + a1 * cosW + a2 * cos2W
    val denIm = -(a1 * sinW + a2 * sin2W)
    val magnitude = sqrt(numRe * numRe + numIm * numIm) / sqrt(denRe * denRe + denIm * denIm)
    return 20.0 * log10(magnitude)
}
