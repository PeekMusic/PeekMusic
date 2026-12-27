package com.metrolist.shared.ui.ranking

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * PeekMusic: the colors of a ranking image, taken from its cover with the rules of Music Companion's
 * `expressiveExportTheme.tsx`, so an image looks the same wherever it was made.
 */
internal class PeekRankingColors private constructor(
    seed: Hsl,
    second: Hsl?,
) {
    private val mono = seed.s < 0.12f
    private val hue = seed.h
    private val vivid = if (mono) 0.06f else seed.s.coerceIn(0.55f, 0.9f)
    private val muted = if (mono) 0.04f else (seed.s * 0.45f).coerceIn(0.18f, 0.4f)

    // Without a second hue on the cover the second accent is a pale tint of the first
    private val secondHue = second?.h ?: hue
    private val secondVivid = second?.s?.coerceIn(0.5f, 0.88f) ?: if (mono) vivid else vivid * 0.75f
    private val primaryTone = containerTone(hue, vivid, mono)
    private val tertiaryTone =
        if (second != null || mono) {
            containerTone(secondHue, secondVivid, mono)
        } else {
            Color.hsl(hue, secondVivid, 0.8f) to Color.hsl(hue, 0.6f, 0.12f)
        }

    val canvas = Color.hsl(hue, muted, 0.1f)
    val surfaceLow = Color.hsl(hue, muted, 0.145f)
    val surface = Color.hsl(hue, muted, 0.18f)
    val surfaceHigh = Color.hsl(hue, muted, 0.23f)
    val onSurface = Color.hsl(hue, muted * 0.5f, 0.94f)
    val onSurfaceVariant = Color.hsl(hue, muted * 0.6f, 0.8f)
    val primary = readable(hue, vivid, canvas)
    val primaryContainer = primaryTone.first
    val onPrimaryContainer = primaryTone.second
    val secondaryContainer = Color.hsl(hue, if (mono) 0.04f else (vivid * 0.45f).coerceIn(0.16f, 0.4f), 0.26f)
    val onSecondaryContainer = Color.hsl(hue, if (mono) 0.04f else 0.4f, 0.92f)
    val tertiaryContainer = tertiaryTone.first
    val onTertiaryContainer = tertiaryTone.second
    val accent = Color.hsl(hue, vivid, if (mono) 0.88f else 0.62f)
    val onAccent = Color.hsl(hue, if (mono) 0.04f else 0.55f, 0.11f)
    val accent2 =
        Color.hsl(
            secondHue,
            secondVivid,
            when {
                second != null -> 0.66f
                mono -> 0.72f
                else -> 0.84f
            },
        )
    val onAccent2 = Color.hsl(secondHue, if (mono) 0.04f else 0.55f, 0.11f)

    companion object {
        private const val HUE_BINS = 12
        private val DefaultSeed = Color(0xFF4A48A8)

        fun rating(rating: Double): Color =
            when {
                rating >= 9 -> Color(0xFFC3C0FF)
                rating >= 7 -> Color(0xFF81C784)
                rating >= 5 -> Color(0xFF90CAF9)
                rating >= 3 -> Color(0xFFFFB74D)
                else -> Color(0xFFFFB4AB)
            }

        /** The colors around one the user picked, with the main one of the cover as the second. */
        fun around(
            color: Color,
            artwork: ImageBitmap?,
        ): PeekRankingColors = PeekRankingColors(color.toHsl(), artwork?.let { swatches(sample(it)) }?.first?.toHsl())

        fun from(
            artwork: ImageBitmap?,
            edges: PeekRankingEdges?,
        ): PeekRankingColors {
            if (artwork == null) return PeekRankingColors(DefaultSeed.toHsl(), null)
            swatches(sample(artwork))?.let { (first, second) -> return PeekRankingColors(first.toHsl(), second?.toHsl()) }
            // A cover without color still gives its image a tint from its upper or lower edge
            val seed = edges?.soft()?.let { listOf(it.top, it.bottom) }?.firstOrNull { !it.isNearlyBlack() }
            return PeekRankingColors((seed ?: DefaultSeed).toHsl(), null)
        }

        /** The strongest hue and, if there is one, a clearly different second hue; null for covers without color. */
        private fun swatches(sample: List<Color>): Pair<Color, Color?>? {
            val bins = List(HUE_BINS) { HueBin() }
            val opaque = sample.filter { it.alpha >= 0.78f }
            opaque.forEach { color ->
                val (h, s, l) = color.toHsl()
                if (s >= 0.28f && l in 0.16f..0.9f) {
                    bins[floor(h / (360f / HUE_BINS)).toInt() % HUE_BINS].add(color, s * (1 - abs(l - 0.5f)))
                }
            }
            if (opaque.isEmpty() || bins.sumOf { it.weight.toDouble() } < opaque.size * 0.02) return null
            val sorted = bins.sortedByDescending { it.weight }
            val top = sorted.first()
            val topHue = top.color.toHsl().h
            val second =
                sorted.drop(1).firstOrNull { bin ->
                    bin.weight > 0 && bin.weight >= top.weight * 0.12f && hueDistance(bin.color.toHsl().h, topHue) >= 50
                }
            return top.color to second?.color
        }

        private fun Color.isNearlyBlack(): Boolean {
            val channels = listOf(red, green, blue).map { (it * 255).roundToInt() }
            return channels.max() < 42 && channels.max() - channels.min() < 14
        }

        /** Orange and yellow turn brown in the dark tone of a container, so they get a brighter one with dark text. */
        private fun containerTone(
            hue: Float,
            saturation: Float,
            mono: Boolean,
        ): Pair<Color, Color> =
            when {
                mono -> {
                    Color.hsl(hue, 0.05f, 0.34f) to Color.hsl(hue, 0.04f, 0.95f)
                }

                hue in 18f..<100f -> {
                    Color.hsl(hue, saturation.coerceIn(0.6f, 0.9f), 0.55f) to Color.hsl(hue, 0.6f, 0.1f)
                }

                else -> {
                    val red = hue < 18f || hue >= 335f
                    Color.hsl(hue, saturation.coerceIn(0.5f, 0.8f), if (red) 0.46f else 0.36f) to Color.hsl(hue, 0.6f, 0.95f)
                }
            }

        private fun readable(
            hue: Float,
            saturation: Float,
            background: Color,
        ): Color =
            generateSequence(0.74f) { it + 0.03f }
                .takeWhile { it <= 0.96f }
                .map { Color.hsl(hue, saturation, it) }
                .firstOrNull { (it.luminance() + 0.05f) / (background.luminance() + 0.05f) >= 4.8f }
                ?: Color(0xFFF5F2FA)

        private fun hueDistance(
            a: Float,
            b: Float,
        ): Float = abs(a - b).let { if (it > 180) 360 - it else it }
    }
}

/** The average colors along the upper and lower edge of a cover, which its backgrounds blend between. */
internal class PeekRankingEdges(
    val top: Color,
    val bottom: Color,
) {
    /** Muted, for Expressive and Liquid. */
    fun soft() = PeekRankingEdges(soften(top), soften(bottom))

    /** Stronger and with more contrast, for Glass and Neon. */
    fun vivid() = PeekRankingEdges(top.darken(0.72f), bottom.darken(0.3f))

    private fun soften(color: Color): Color {
        fun mix(
            channel: Float,
            base: Int,
        ) = channel * 0.38f * 0.52f + base / 255f * 0.48f
        return Color(mix(color.red, 24), mix(color.green, 24), mix(color.blue, 32))
    }

    private fun Color.darken(factor: Float) = Color(red * factor, green * factor, blue * factor)

    companion object {
        private const val ROWS = 5

        fun from(artwork: ImageBitmap): PeekRankingEdges {
            val pixels = artwork.toPixelMap()
            val rows = minOf(ROWS, pixels.height)

            fun average(first: Int): Color {
                var red = 0.0
                var green = 0.0
                var blue = 0.0
                for (y in first until first + rows) {
                    for (x in 0 until pixels.width) {
                        val color = pixels[x, y].convert(ColorSpaces.Srgb)
                        red += color.red
                        green += color.green
                        blue += color.blue
                    }
                }
                val count = rows * pixels.width
                return Color((red / count).toFloat(), (green / count).toFloat(), (blue / count).toFloat())
            }
            return PeekRankingEdges(average(0), average(pixels.height - rows))
        }
    }
}

private const val SAMPLE_SIZE = 64

private class HueBin {
    var weight = 0f
        private set
    private var red = 0f
    private var green = 0f
    private var blue = 0f

    val color: Color get() = Color(red / weight, green / weight, blue / weight)

    fun add(
        color: Color,
        weight: Float,
    ) {
        this.weight += weight
        red += color.red * weight
        green += color.green * weight
        blue += color.blue * weight
    }
}

internal data class Hsl(
    val h: Float,
    val s: Float,
    val l: Float,
)

internal fun Color.toHsl(): Hsl {
    val max = maxOf(red, green, blue)
    val min = minOf(red, green, blue)
    val lightness = (max + min) / 2
    val delta = max - min
    if (delta == 0f) return Hsl(0f, 0f, lightness)
    val saturation = if (lightness > 0.5f) delta / (2 - max - min) else delta / (max + min)
    val hue =
        when (max) {
            red -> (green - blue) / delta + if (green < blue) 6 else 0
            green -> (blue - red) / delta + 2
            else -> (red - green) / delta + 4
        }
    return Hsl(hue * 60 % 360, saturation.coerceIn(0f, 1f), lightness)
}

/** Colors evenly spread over the cover. */
private fun sample(artwork: ImageBitmap): List<Color> {
    val pixels = artwork.toPixelMap()
    return List(SAMPLE_SIZE * SAMPLE_SIZE) { index ->
        val x = (index % SAMPLE_SIZE * 2 + 1) * pixels.width / (SAMPLE_SIZE * 2)
        val y = (index / SAMPLE_SIZE * 2 + 1) * pixels.height / (SAMPLE_SIZE * 2)
        pixels[x, y].convert(ColorSpaces.Srgb)
    }
}

/** Up to six background colors a cover offers: those of its edges, the most common and the strongest ones. */
internal fun coverPalette(
    artwork: ImageBitmap,
    edges: PeekRankingEdges,
): List<Color> {
    val sample = sample(artwork).filter { it.alpha >= 0.5f }

    fun Color.isNear(other: Color): Boolean {
        val distance = listOf(red - other.red, green - other.green, blue - other.blue).sumOf { (it * it).toDouble() }
        return distance < 0.038
    }

    fun List<Color>.different(count: Int) =
        fold(emptyList<Color>()) { found, color ->
            if (found.size == count || found.any { it.isNear(color) }) found else found + color
        }
    val common =
        sample
            .groupingBy { Triple((it.red * 7.9f).toInt(), (it.green * 7.9f).toInt(), (it.blue * 7.9f).toInt()) }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { (bucket, _) -> Color(bucket.first * 32, bucket.second * 32, bucket.third * 32) }

    fun Color.strength() = maxOf(red, green, blue).let { if (it == 0f) 0f else (it - minOf(red, green, blue)) / it }
    val strong = sample.filter { it.strength() > 0.3f && maxOf(it.red, it.green, it.blue) > 0.2f }.sortedByDescending { it.strength() }
    return (edges.vivid().let { listOf(it.top, it.bottom) } + common.different(2) + strong.different(2)).different(6)
}

/** The colors for an image of several artists, which has no single cover to take them from. */
internal val SharedPalette =
    listOf(
        0xFF1A1A2E,
        0xFF2A2A4E,
        0xFF1E3A5F,
        0xFF2D4A3E,
        0xFF3B2D4A,
        0xFF4A2D2D,
        0xFF2D3B4A,
        0xFF3A2D1E,
        0xFF4A3B2D,
        0xFFF0C6D4,
        0xFFC6D4F0,
        0xFFD4F0C6,
        0xFFF0D4C6,
        0xFFD4C6F0,
        0xFFC6F0D4,
    ).map(::Color)

/** Darkens a light color until white text on it can be read. */
internal fun Color.behindWhiteText(): Color =
    generateSequence(this) { Color(it.red * 0.9f, it.green * 0.9f, it.blue * 0.9f) }.first { it.luminance() <= 0.16f }
