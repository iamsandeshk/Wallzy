package com.the1ux.wallzy.engine.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.the1ux.wallzy.engine.scene.SceneLayers
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Keeps image layers in private app storage. */
class LayerStore @Inject constructor(@ApplicationContext context: Context) {
    enum class Shelf(internal val folder: String) {
        /** What the live wallpaper shows. Emptied whenever a new wallpaper is applied. */
        APPLIED("wallpapers"),

        /** Saved looks, kept until the user removes them. */
        LOOKS("looks"),
    }

    private val files = context.filesDir

    private fun root(shelf: Shelf) = File(files, shelf.folder)

    /** Writes a complete new set of layers and returns its id. A failed save leaves nothing behind. */
    suspend fun save(layers: SceneLayers, shelf: Shelf = Shelf.APPLIED): String = withContext(Dispatchers.IO) {
        val root = root(shelf)
        val id = UUID.randomUUID().toString()
        val partial = File(root, "$id$PARTIAL")
        if (!partial.mkdirs()) throw IOException("Could not create wallpaper folder")
        try {
            write(layers.background, File(partial, BACKGROUND), Bitmap.CompressFormat.JPEG, 95)
            layers.subject?.let { write(it, File(partial, SUBJECT), Bitmap.CompressFormat.PNG, 100) }
            if (!partial.renameTo(File(root, id))) throw IOException("Could not finish saving wallpaper")
        } finally {
            partial.deleteRecursively()
        }
        id
    }

    /** Null when the files are missing or damaged. */
    suspend fun load(
        id: String,
        hasSubject: Boolean,
        shelf: Shelf = Shelf.APPLIED,
        sample: Int = 1,
    ): SceneLayers? = withContext(Dispatchers.IO) {
        val folder = File(root(shelf), id)
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val background = BitmapFactory.decodeFile(File(folder, BACKGROUND).path, options) ?: return@withContext null
        val subject = if (hasSubject) {
            BitmapFactory.decodeFile(File(folder, SUBJECT).path, options) ?: return@withContext null
        } else {
            null
        }
        SceneLayers(background, subject)
    }

    suspend fun delete(id: String, shelf: Shelf) = withContext(Dispatchers.IO) {
        File(root(shelf), id).deleteRecursively()
        Unit
    }

    suspend fun deleteAllExcept(id: String) = withContext(Dispatchers.IO) {
        root(Shelf.APPLIED).listFiles()?.filter { it.name != id }?.forEach { it.deleteRecursively() }
        Unit
    }

    private fun write(bitmap: Bitmap, file: File, format: Bitmap.CompressFormat, quality: Int) {
        file.outputStream().use {
            if (!bitmap.compress(format, quality, it)) throw IOException("Could not encode ${file.name}")
        }
    }

    private companion object {
        const val BACKGROUND = "background.jpg"
        const val SUBJECT = "subject.png"
        const val PARTIAL = ".partial"
    }
}
