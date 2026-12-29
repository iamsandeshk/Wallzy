package com.the1ux.wallzy.engine.image

import com.the1ux.wallzy.domain.AppliedWallpaper
import com.the1ux.wallzy.domain.SceneSpec
import com.the1ux.wallzy.domain.WallpaperRepository
import com.the1ux.wallzy.engine.scene.SceneLayers
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Hands a finished wallpaper to the live wallpaper service. */
@Singleton
class WallpaperApplier @Inject constructor(
    private val store: LayerStore,
    private val repository: WallpaperRepository,
) {
    // The user and the automatic changer must not clean up each other's files.
    private val lock = Mutex()

    /** @throws java.io.IOException when the layers cannot be stored. */
    suspend fun apply(layers: SceneLayers, scene: SceneSpec): AppliedWallpaper = lock.withLock {
        val id = store.save(layers)
        val applied = AppliedWallpaper(id, layers.subject != null, scene)
        repository.setApplied(applied)
        store.deleteAllExcept(id)
        applied
    }
}
