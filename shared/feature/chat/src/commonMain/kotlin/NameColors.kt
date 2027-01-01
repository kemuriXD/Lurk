package io.github.kemurixd.lurk.feature.chat

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/** Puts right the colours people pick for their names, which were often made for only one of the two themes. */
@Suppress("MagicNumber")
internal object NameColors {
    /** The lightest thing chat stands on in the dark theme and the darkest in the light one. */
    const val DARK_GROUND = 0xFF26292F.toInt()
    const val LIGHT_GROUND = 0xFFE6E9ED.toInt()

    /** What text of this size needs to be read comfortably (WCAG AA). */
    const val CONTRAST = 4.5

    private const val OPAQUE = 0xFF shl 24
    private const val HEX_DIGITS = 6

    /** Halving the range this often leaves less than one step of a colour channel. */
    private const val HALVINGS = 10

    /** Those Twitch gives to people who picked none. */
    private val DEFAULTS =
        listOf(
            0xFF0000,
            0x0000FF,
            0x00FF00,
            0xB22222,
            0xFF7F50,
            0x9ACD32,
            0xFF4500,
            0x2E8B57,
            0xDAA520,
            0xD2691E,
            0x5F9EA0,
            0x1E90FF,
            0xFF69B4,
            0x8A2BE2,
            0x00FF7F,
        )

    /** [hex] as "#RRGGBB". Anything else, or none, gets one of Twitch's own colours, always the same for a [login]. */
    fun of(
        hex: String?,
        login: String,
    ): ChatColor {
        val rgb = parse(hex) ?: DEFAULTS[login.sumOf { it.code } % DEFAULTS.size]
        val color = rgb or OPAQUE
        return ChatColor(
            onDark = readable(color, DARK_GROUND, lighter = true),
            onLight = readable(color, LIGHT_GROUND, lighter = false),
        )
    }

    private fun parse(hex: String?): Int? =
        hex
            ?.takeIf { it.length == HEX_DIGITS + 1 && it[0] == '#' }
            ?.substring(1)
            ?.takeIf { digits -> digits.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' } }
            ?.toIntOrNull(radix = 16)

    /** [color], or the nearest [lighter] or darker one of the same hue that can be read on [ground]. */
    private fun readable(
        color: Int,
        ground: Int,
        lighter: Boolean,
    ): Int {
        if (contrast(color, ground) >= CONTRAST) return color
        val (hue, saturation, lightness) = toHsl(color)
        var bad = lightness
        var good = if (lighter) 1.0 else 0.0
        repeat(HALVINGS) {
            val middle = (bad + good) / 2
            if (contrast(fromHsl(hue, saturation, middle), ground) >= CONTRAST) good = middle else bad = middle
        }
        return fromHsl(hue, saturation, good)
    }

    /** The contrast ratio as WCAG defines it, from 1 to 21. */
    fun contrast(
        a: Int,
        b: Int,
    ): Double {
        val first = luminance(a)
        val second = luminance(b)
        return (maxOf(first, second) + 0.05) / (minOf(first, second) + 0.05)
    }

    private fun luminance(color: Int): Double {
        val (r, g, b) = channels(color).map { if (it <= 0.04045) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private fun channels(color: Int): List<Double> = listOf(16, 8, 0).map { (color shr it and 0xFF) / 255.0 }

    /** Hue from 0 to 6, saturation and lightness from 0 to 1. */
    private fun toHsl(color: Int): Triple<Double, Double, Double> {
        val (r, g, b) = channels(color)
        val most = maxOf(r, g, b)
        val spread = most - minOf(r, g, b)
        val lightness = most - spread / 2
        if (spread == 0.0) return Triple(0.0, 0.0, lightness)
        val hue =
            when (most) {
                r -> (g - b) / spread + 6
                g -> (b - r) / spread + 2
                else -> (r - g) / spread + 4
            }
        return Triple(hue % 6, spread / (1 - abs(2 * lightness - 1)), lightness)
    }

    private fun fromHsl(
        hue: Double,
        saturation: Double,
        lightness: Double,
    ): Int {
        val spread = (1 - abs(2 * lightness - 1)) * saturation
        val middle = spread * (1 - abs(hue % 2 - 1))
        val (r, g, b) =
            when (hue.toInt()) {
                0 -> listOf(spread, middle, 0.0)
                1 -> listOf(middle, spread, 0.0)
                2 -> listOf(0.0, spread, middle)
                3 -> listOf(0.0, middle, spread)
                4 -> listOf(middle, 0.0, spread)
                else -> listOf(spread, 0.0, middle)
            }.map { ((it + lightness - spread / 2) * 255).roundToInt().coerceIn(0, 255) }
        return OPAQUE or (r shl 16) or (g shl 8) or b
    }
}
