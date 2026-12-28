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

/** Keeps the image layers of applied wallpapers in private app storage. */
class LayerStore @Inject constructor(@ApplicationContext context: Context) {
    private val root = File(context.filesDir, "wallpapers")

    /** Writes a complete new set of layers and returns its id. A failed save leaves nothing behind. */
    suspend fun save(layers: SceneLayers): String = withContext(Dispatchers.IO) {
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
    suspend fun load(id: String, hasSubject: Boolean): SceneLayers? = withContext(Dispatchers.IO) {
        val folder = File(root, id)
        val background = BitmapFactory.decodeFile(File(folder, BACKGROUND).path) ?: return@withContext null
        val subject = if (hasSubject) {
            BitmapFactory.decodeFile(File(folder, SUBJECT).path) ?: return@withContext null
        } else {
            null
        }
        SceneLayers(background, subject)
    }

    suspend fun deleteAllExcept(id: String) = withContext(Dispatchers.IO) {
        root.listFiles()?.filter { it.name != id }?.forEach { it.deleteRecursively() }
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
