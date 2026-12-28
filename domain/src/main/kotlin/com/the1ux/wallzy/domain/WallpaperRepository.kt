package com.the1ux.wallzy.domain

import kotlinx.coroutines.flow.Flow

/** The wallpaper the live wallpaper service should be showing. */
interface WallpaperRepository {
    val applied: Flow<AppliedWallpaper?>

    suspend fun setApplied(wallpaper: AppliedWallpaper)
}
