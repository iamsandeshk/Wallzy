package com.the1ux.wallzy.domain

import kotlinx.serialization.Serializable

/** Where the Wallzy clock is drawn. Android always draws its own clock on the lock screen. */
@Serializable
enum class ClockVisibility { HOME, LOCK, BOTH, HIDDEN }

/**
 * Position and size are fractions of the screen, so a spec looks the same on any display.
 * Null means "whatever suits": the style's own font, and the picture's or the style's colours.
 */
@Serializable
data class ClockSpec(
    val styleId: String = DEFAULT_STYLE,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.26f,
    /** Clock width as a fraction of the screen width. */
    val width: Float = 0.78f,
    /** Stretches the face vertically; 1 is the style's own proportions. */
    val height: Float = 1f,
    /** Degrees clockwise, on top of the style's own angle. */
    val rotation: Float = 0f,
    val fontId: String? = null,
    val weight: Int? = null,
    /** Takes colours from the picture wherever [color] and [accent] are not set. */
    val matchWallpaper: Boolean = true,
    val color: Int? = null,
    val accent: Int? = null,
    /** Extra letter spacing, in ems. */
    val spacing: Float = 0f,
    val showDate: Boolean = true,
    val hoursInFront: Boolean = false,
    val minutesInFront: Boolean = false,
    val visibility: ClockVisibility = ClockVisibility.HOME,
) {
    companion object {
        const val DEFAULT_STYLE = "wallzy"
    }
}

@Serializable
data class TiltSpec(
    val enabled: Boolean = true,
    /** 0 = still, 1 = full travel. */
    val strength: Float = 0.6f,
)

/** The look of a wallpaper, independent of its image files. */
@Serializable
data class SceneSpec(
    val clock: ClockSpec = ClockSpec(),
    val tilt: TiltSpec = TiltSpec(),
    /** When false the subject is drawn as part of the background and the clock sits on top. */
    val depth: Boolean = true,
)

/** An applied wallpaper: its look, and the folder that holds its layers. */
@Serializable
data class AppliedWallpaper(
    val id: String,
    val hasSubject: Boolean,
    val scene: SceneSpec,
)
