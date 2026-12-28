package com.the1ux.wallzy.engine.image

import android.util.LruCache
import com.the1ux.wallzy.domain.FavouriteLook
import com.the1ux.wallzy.domain.LooksRepository
import com.the1ux.wallzy.domain.SceneSpec
import com.the1ux.wallzy.engine.scene.SceneLayers
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Small versions of saved looks. */
interface LookImages {
    fun cachedThumbnail(look: FavouriteLook): SceneLayers?

    /** @throws IOException when the picture is gone. */
    suspend fun thumbnail(look: FavouriteLook): SceneLayers
}

/** Saved looks together with their pictures. */
@Singleton
class FavouriteLooks @Inject constructor(
    private val repository: LooksRepository,
    private val store: LayerStore,
    private val images: WallpaperImages,
) : LookImages {
    val looks = repository.looks

    private val thumbnails = object : LruCache<String, SceneLayers>(32 * 1024) {
        override fun sizeOf(key: String, value: SceneLayers) = value.kilobytes
    }

    /** [layers] are stored only when given: a catalogue picture is not copied. */
    suspend fun add(wallpaperId: String?, layers: SceneLayers?, scene: SceneSpec): Long {
        val layersId = layers?.let { store.save(it, LayerStore.Shelf.LOOKS) }
        return repository.add(FavouriteLook(0, wallpaperId, layersId, layers?.subject != null, scene))
    }

    suspend fun remove(look: FavouriteLook) {
        repository.remove(look.id)
        look.layersId?.let { store.delete(it, LayerStore.Shelf.LOOKS) }
    }

    /** @throws IOException when the picture is gone. */
    suspend fun layers(look: FavouriteLook): SceneLayers {
        val id = look.layersId ?: return images.layers(look.wallpaperId ?: throw IOException("Look without a picture"))
        return store.load(id, look.hasSubject, LayerStore.Shelf.LOOKS) ?: throw IOException("Look files are missing")
    }

    override fun cachedThumbnail(look: FavouriteLook): SceneLayers? {
        val id = look.layersId ?: return look.wallpaperId?.let(images::cachedThumbnail)
        return thumbnails.get(id)
    }

    override suspend fun thumbnail(look: FavouriteLook): SceneLayers {
        cachedThumbnail(look)?.let { return it }
        val id = look.layersId ?: return images.thumbnail(look.wallpaperId ?: throw IOException("Look without a picture"))
        val small = store.load(id, look.hasSubject, LayerStore.Shelf.LOOKS, sample = 4) ?: throw IOException("Look files are missing")
        return small.also { thumbnails.put(id, it) }
    }
}
