package com.auroraeq.app.domain.genre

import com.auroraeq.app.domain.model.EQ_BAND_FREQUENCIES_HZ
import kotlin.math.log10

/**
 * Built-in genre presets — the EQ menu. Each is a 31-band EQ curve defined by anchor points
 * (frequency Hz to gain dB) interpolated in log-frequency onto [EQ_BAND_FREQUENCIES_HZ], so curves
 * stay smooth and the anchors stay readable/tunable. AutoEq import remains supported for headphone
 * correction, but genre presets are the built-in starting points.
 */
data class GenrePreset(val id: String, val name: String, val anchors: List<Pair<Int, Float>>) {

    /** 31-band gains for this genre, clamped to the EQ band range. */
    val bandGainsDb: List<Float> by lazy { interpolateAnchors(anchors) }

    /** Preamp compensation so the biggest boost does not just clip: -60% of max boost. */
    val preampGainDb: Float
        get() =
            ((bandGainsDb.maxOrNull() ?: 0f).coerceAtLeast(0f) * -0.6f).takeIf { it != 0f } ?: 0f
}

/** Active-preset id prefix for genre presets, e.g. "genre:jazz". */
const val GENRE_ID_PREFIX = "genre:"

val GENRE_PRESETS: List<GenrePreset> =
    listOf(
        GenrePreset("flat", "Flat", listOf(20 to 0f, 20000 to 0f)),
        GenrePreset(
            "bass",
            "Bass",
            listOf(
                20 to 5f,
                40 to 6f,
                63 to 5f,
                100 to 4f,
                160 to 2f,
                315 to 0f,
                1000 to -1f,
                8000 to 0f,
                20000 to 0f,
            ),
        ),
        GenrePreset(
            "vocal",
            "Vocal",
            listOf(
                20 to -3f,
                60 to -3f,
                125 to -2f,
                315 to 0f,
                1000 to 3f,
                2500 to 4f,
                4000 to 3f,
                8000 to 1f,
                16000 to 0f,
            ),
        ),
        GenrePreset(
            "jazz",
            "Jazz",
            listOf(
                20 to 2f,
                50 to 3f,
                100 to 2f,
                250 to 1f,
                630 to 0f,
                2000 to 1f,
                5000 to 2f,
                10000 to 3f,
                16000 to 2f,
            ),
        ),
        GenrePreset(
            "classic",
            "Classic",
            listOf(
                20 to 1f,
                40 to 2f,
                100 to 1f,
                400 to 0f,
                1000 to 0f,
                3000 to 1f,
                8000 to 2f,
                16000 to 1f,
            ),
        ),
        GenrePreset(
            "rock",
            "Rock",
            listOf(
                20 to 4f,
                50 to 5f,
                100 to 4f,
                200 to 2f,
                500 to -1f,
                1000 to -2f,
                3000 to 1f,
                6000 to 3f,
                10000 to 4f,
                16000 to 3f,
            ),
        ),
        GenrePreset(
            "pop",
            "Pop",
            listOf(
                20 to 2f,
                60 to 3f,
                125 to 2f,
                400 to 0f,
                1000 to 2f,
                3000 to 3f,
                6000 to 2f,
                12000 to 1f,
                20000 to 0f,
            ),
        ),
    )

fun genrePresetById(id: String): GenrePreset? = GENRE_PRESETS.firstOrNull { it.id == id }

/** Log-frequency linear interpolation of [anchors] onto the 31 EQ band centers. */
internal fun interpolateAnchors(anchors: List<Pair<Int, Float>>): List<Float> {
    val sorted = anchors.sortedBy { it.first }
    return EQ_BAND_FREQUENCIES_HZ.map { freq ->
        val gain =
            when {
                freq <= sorted.first().first -> sorted.first().second
                freq >= sorted.last().first -> sorted.last().second
                else -> {
                    val upper = sorted.first { it.first >= freq }
                    val lower = sorted.last { it.first <= freq }
                    if (upper.first == lower.first) {
                        upper.second
                    } else {
                        val t =
                            (log10(freq.toDouble()) - log10(lower.first.toDouble())) /
                                (log10(upper.first.toDouble()) - log10(lower.first.toDouble()))
                        (lower.second + t * (upper.second - lower.second)).toFloat()
                    }
                }
            }
        gain.coerceIn(-12f, 12f)
    }
}

/**
 * Id of the genre whose curve the live EQ currently matches exactly (both channels + preamp
 * compensation), or null. Derived, not stored: a manual band or preamp edit stops matching, so the
 * active marker clears itself; edits to other stages do not affect it.
 */
fun activeGenreId(
    leftBandsDb: List<Float>,
    rightBandsDb: List<Float>,
    preampGainDb: Float,
    preampEnabled: Boolean = true,
): String? =
    GENRE_PRESETS.firstOrNull { genre ->
            genre.bandGainsDb == leftBandsDb &&
                genre.bandGainsDb == rightBandsDb &&
                preampEnabled &&
                genre.preampGainDb == preampGainDb
        }
        ?.id
