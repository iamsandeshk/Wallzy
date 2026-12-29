package com.the1ux.wallzy.domain

import kotlinx.coroutines.flow.Flow

/** The wallpaper the live wallpaper service should be showing. */
interface WallpaperRepository {
    val applied: Flow<AppliedWallpaper?>

    suspend fun setApplied(wallpaper: AppliedWallpaper)
}

interface FavouritesRepository {
    /** Most recently added first. */
    val ids: Flow<List<String>>

    suspend fun toggle(id: String)
}

/**
 * A wallpaper saved together with its clock. The picture comes from the catalogue, unless
 * [layersId] says that it is kept on this phone: the user's photo, or a cutout they repaired.
 */
data class FavouriteLook(
    val id: Long,
    val wallpaperId: String?,
    val layersId: String?,
    val hasSubject: Boolean,
    val scene: SceneSpec,
)

interface LooksRepository {
    /** Newest first. */
    val looks: Flow<List<FavouriteLook>>

    /** Ignores the look's id and returns the new one. */
    suspend fun add(look: FavouriteLook): Long

    suspend fun remove(id: Long)
}

data class ClockPreset(val id: Long, val name: String, val clock: ClockSpec)

interface PresetRepository {
    /** Newest first. */
    val presets: Flow<List<ClockPreset>>

    suspend fun save(name: String, clock: ClockSpec)

    suspend fun delete(id: Long)
}

data class AppSettings(
    /** 0 = clear glass, 1 = fully tinted. */
    val glassTint: Float = 0.4f,
    val haptics: Boolean = true,
    val clockVisibility: ClockVisibility = ClockVisibility.HOME,
    val tilt: Boolean = true,
    /** Debug builds only: treats Pro as bought until Play Billing is connected. */
    val previewPro: Boolean = false,
)

interface SettingsRepository {
    val settings: Flow<AppSettings>

    suspend fun update(change: (AppSettings) -> AppSettings)
}

/** Whether Pro is unlocked. Play Billing takes this over when it is connected. */
interface Entitlements {
    val isPro: Flow<Boolean>
}
