package com.the1ux.wallzy.domain

import kotlinx.serialization.Serializable

/** Where the Wallzy clock is drawn. Android always draws its own clock on the lock screen. */
@Serializable
enum class ClockVisibility { HOME, LOCK, BOTH, HIDDEN }

/** Position and size are fractions of the screen, so a spec looks the same on any display. */
@Serializable
data class ClockSpec(
    val centerX: Float = 0.5f,
    val centerY: Float = 0.26f,
    /** Clock text width as a fraction of the screen width. */
    val width: Float = 0.78f,
    val color: Int = 0xFFFFFFFF.toInt(),
    val visibility: ClockVisibility = ClockVisibility.HOME,
)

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
