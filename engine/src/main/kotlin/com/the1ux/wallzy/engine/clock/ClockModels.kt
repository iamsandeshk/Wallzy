package com.the1ux.wallzy.engine.clock

import com.the1ux.wallzy.domain.ClockSpec
import com.the1ux.wallzy.engine.scene.WallpaperColors
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Which part of the clock something belongs to. Hours and minutes can each go in front of the subject. */
@Serializable
enum class ClockPart { TIME, HOURS, MINUTES, DATE, DECOR }

@Serializable
enum class ElementType {
    @SerialName("text") TEXT,
    @SerialName("line") LINE,
    @SerialName("box") BOX,
    @SerialName("dot") DOT,
    @SerialName("week") WEEK,
    @SerialName("hourDots") HOUR_DOTS,
    @SerialName("minuteBar") MINUTE_BAR,
    @SerialName("ring") RING,
    @SerialName("dial") DIAL,
    @SerialName("hand") HAND,
    @SerialName("pin") PIN,
}

@Serializable
enum class Align { LEFT, CENTER, RIGHT }

/** One thing on a clock face. All lengths are fractions of the clock's width. */
@Serializable
data class ClockElement(
    val type: ElementType,
    val part: ClockPart,
    /** x, y, width, height. Text is scaled to fit inside. */
    val box: List<Float>,
    /**
     * time, poster (the time without a colon, filling its box), hours, hours2, minutes, h1, h2, m1, m2, hourWords, minuteWords, `date:SKELETON`
     * (reordered for the locale), `raw:PATTERN` or `literal:TEXT`.
     */
    val text: String = "",
    val align: Align = Align.CENTER,
    val upper: Boolean = false,
    val spacing: Float = 0f,
    /** Distort the text to fill its box exactly. */
    val stretch: Boolean = false,
    val accent: Boolean = false,
    val stroke: Float = 0f,
    val radius: Float = 0f,
    /** Greater than zero draws a filled shape at this opacity. */
    val fillAlpha: Float = 0f,
    val ticks: Int = 0,
    val major: Int = 0,
    val dots: Boolean = false,
    val numerals: Boolean = false,
    val rim: Float = 0f,
    val of: String = "",
    val length: Float = 0f,
)

@Serializable
data class ClockLayout(
    val height: Float,
    /** The height that sits at the clock's centre position, normally the middle of the digits. */
    val anchor: Float,
    val elements: List<ClockElement>,
)

@Serializable
enum class ClockFill {
    @SerialName("solid") SOLID,
    @SerialName("outline") OUTLINE,
    @SerialName("gradient") GRADIENT,
    @SerialName("glass") GLASS,

    /** Minutes in the accent colour. */
    @SerialName("duo") DUO,

    /** Hours solid, minutes outlined. */
    @SerialName("halfOutline") HALF_OUTLINE,

    /** Two colours, melting into the picture towards the bottom. */
    @SerialName("fade") FADE,

    /** Two colours, shaded like polished metal. */
    @SerialName("metal") METAL,

    /** Clear glass which bends the picture behind it. See [LiquidGlass]. */
    @SerialName("liquid") LIQUID,
}

@Serializable
data class ClockStyle(
    val id: String,
    val name: String,
    val group: String,
    val layout: String,
    val font: String,
    val weight: Int,
    val fill: ClockFill = ClockFill.SOLID,
    /** AARRGGBB */
    val color: String = "FFFFFFFF",
    val accent: String = "",
    @SerialName("pro") val isPro: Boolean = false,
    /** How the digits are reshaped, by name in [EffectScope.ALL]. */
    val effect: String = "",
    /** Leans the clock; negative leans to the right. */
    val skew: Float = 0f,
    /** Degrees clockwise. */
    val rotate: Float = 0f,
    /** Gives the hours, not the minutes, the picture's strong colour. */
    val swap: Boolean = false,
) {
    val colorInt: Int get() = color.toLong(16).toInt()
    val isTwoTone: Boolean get() = accent.isNotEmpty() || effect.isNotEmpty() || fill in TWO_TONE
    val accentInt: Int get() = accent.ifEmpty { color }.toLong(16).toInt()

    private val strongFirst get() = swap || !isTwoTone

    /** The colour of the clock, or of the hours in a two-colour style. [colors] are the wallpaper's. */
    fun primary(spec: ClockSpec, colors: WallpaperColors?): Int =
        spec.color ?: colors?.let { if (strongFirst) it.vivid else it.neutral } ?: colorInt

    /** The second colour, used for the minutes in a two-colour style. */
    fun accent(spec: ClockSpec, colors: WallpaperColors?): Int =
        spec.accent ?: colors?.let { if (strongFirst) it.neutral else it.vivid }
            ?: if (accent.isNotEmpty()) accentInt else primary(spec, null)
}

private val TWO_TONE = setOf(ClockFill.DUO, ClockFill.HALF_OUTLINE, ClockFill.FADE, ClockFill.METAL)

@Serializable
data class ClockFont(
    val id: String,
    val name: String,
    val category: String,
    val minWeight: Int,
    val maxWeight: Int,
) {
    val hasWeights: Boolean get() = maxWeight > minWeight
}
