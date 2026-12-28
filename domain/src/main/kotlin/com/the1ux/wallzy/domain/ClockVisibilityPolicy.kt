package com.the1ux.wallzy.domain

/** The surface a wallpaper engine is currently showing on. */
enum class WallpaperSurface { HOME, LOCK, PREVIEW }

fun ClockVisibility.isVisibleOn(surface: WallpaperSurface): Boolean = when (this) {
    ClockVisibility.HIDDEN -> false
    ClockVisibility.BOTH -> true
    ClockVisibility.HOME -> surface != WallpaperSurface.LOCK
    ClockVisibility.LOCK -> surface != WallpaperSurface.HOME
}

/**
 * Android 14+ can run one engine per screen, and then [homeFlag]/[lockFlag] settle the question.
 * Otherwise a single engine serves both screens and the keyguard decides.
 */
fun resolveSurface(
    isPreview: Boolean,
    homeFlag: Boolean,
    lockFlag: Boolean,
    keyguardLocked: Boolean,
): WallpaperSurface = when {
    isPreview -> WallpaperSurface.PREVIEW
    homeFlag && !lockFlag -> WallpaperSurface.HOME
    lockFlag && !homeFlag -> WallpaperSurface.LOCK
    keyguardLocked -> WallpaperSurface.LOCK
    else -> WallpaperSurface.HOME
}
