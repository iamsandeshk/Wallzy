package com.the1ux.wallzy

import android.app.Application
import android.content.Context
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.the1ux.wallzy.domain.AppliedWallpaper
import com.the1ux.wallzy.domain.AutoChange
import com.the1ux.wallzy.domain.AutoChangeRepository
import com.the1ux.wallzy.domain.AutoChangeStatus
import com.the1ux.wallzy.domain.ChangeEvery
import com.the1ux.wallzy.domain.ChangeProblem
import com.the1ux.wallzy.domain.ChangeSource
import com.the1ux.wallzy.domain.ClockSpec
import com.the1ux.wallzy.domain.SceneSpec
import com.the1ux.wallzy.domain.WallpaperRepository
import com.the1ux.wallzy.domain.nowHere
import com.the1ux.wallzy.engine.change.PhotoFolder
import com.the1ux.wallzy.engine.change.WallpaperRotator
import com.the1ux.wallzy.engine.image.DemoWallpapers
import com.the1ux.wallzy.engine.image.FavouriteLooks
import com.the1ux.wallzy.engine.image.LayerStore
import com.the1ux.wallzy.engine.image.PhotoLoader
import com.the1ux.wallzy.engine.image.SegmentationResult
import com.the1ux.wallzy.engine.image.SubjectSegmenter
import com.the1ux.wallzy.engine.image.WallpaperApplier
import com.the1ux.wallzy.engine.mask.Mask
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class)
class RotatorTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val store = LayerStore(context)
    private val demos = DemoWallpapers(context)
    private val settings = FakeSettings()
    private val saved = FakeLooks()
    private val looks = FavouriteLooks(saved, store, demos)
    private val favourites = FakeFavourites()
    private val current = object : WallpaperRepository {
        override val applied = MutableStateFlow<AppliedWallpaper?>(null)

        override suspend fun setApplied(wallpaper: AppliedWallpaper) {
            applied.value = wallpaper
        }
    }
    private val auto = object : AutoChangeRepository {
        override val config = MutableStateFlow(AutoChange(enabled = true, shuffle = false))
        override val status = MutableStateFlow(AutoChangeStatus())

        override suspend fun update(change: (AutoChange) -> AutoChange) = config.update(change)

        override suspend fun setStatus(change: (AutoChangeStatus) -> AutoChangeStatus) = status.update(change)
    }
    private val segmenter = object : SubjectSegmenter {
        override suspend fun segment(photo: Bitmap, onDownloadingModel: () -> Unit) =
            SegmentationResult.Found(Mask(100, 200).apply { paint(50f, 150f, 50f, 150f, 20f, false) })
    }
    private val rotator = WallpaperRotator(
        context, auto, looks, favourites, demos, demos, PhotoFolder(context), PhotoLoader(context), segmenter,
        WallpaperApplier(store, current), current, settings, settings,
    )

    @Test
    fun `favourites are shown in turn, saved clocks included`() = runBlocking {
        val duo = SceneSpec(ClockSpec(styleId = "duo", centerY = 0.4f))
        saved.add(com.the1ux.wallzy.domain.FavouriteLook(0, "wave", null, true, duo))
        favourites.ids.value = listOf("peak", "sail") // Sail is Pro, so it has to be skipped.
        assertTrue(demos.all.first { it.id == "sail" }.isPro)

        assertNull(rotator.change())
        assertEquals(duo, current.applied.value!!.scene)
        assertNotNull(store.load(current.applied.value!!.id, true))
        assertNull(rotator.change())
        assertEquals("wallpaper:peak", auto.status.value.lastKey)
        assertNull(rotator.change())
        assertEquals("look:1", auto.status.value.lastKey)
    }

    @Test
    fun `nothing happens before it is due`() = runBlocking {
        favourites.ids.value = listOf("peak")
        auto.config.update { it.copy(every = ChangeEvery.HOURS) }
        auto.status.value = AutoChangeStatus(lastMillis = System.currentTimeMillis())
        rotator.changeIfDue()
        assertNull(current.applied.value)
        rotator.changeIfDue(nowHere().plusMinutes(61))
        assertNotNull(current.applied.value)
    }

    @Test
    fun `an empty source is reported and waits for the next turn`() = runBlocking {
        assertEquals(ChangeProblem.EMPTY, rotator.change())
        assertEquals(ChangeProblem.EMPTY, auto.status.value.problem)
        assertTrue(auto.status.value.lastMillis > 0)
    }

    @Test
    fun `pictures from a folder become depth wallpapers`() = runBlocking {
        val files = File(context.cacheDir, "pictures").apply { mkdirs() }
        for ((name, color) in listOf("b.png" to 0xFF336699, "a.png" to 0xFF996633)) {
            val bitmap = Bitmap.createBitmap(300, 600, Bitmap.Config.ARGB_8888).apply { eraseColor(color.toInt()) }
            File(files, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        File(files, "notes.txt").writeText("not a picture")
        FolderProvider.folder = files
        Robolectric.setupContentProvider(FolderProvider::class.java, "test.docs")
        val tree = DocumentsContract.buildTreeDocumentUri("test.docs", "root")
        assertEquals(2, PhotoFolder(context).pictures(tree).size)

        auto.config.update { it.copy(source = ChangeSource.FOLDER, folder = tree.toString(), newClock = true) }
        assertNull(rotator.change())
        val first = current.applied.value!!
        assertTrue(auto.status.value.lastKey!!.endsWith("a.png"))
        assertTrue(first.hasSubject)
        assertNull(rotator.change())
        assertTrue(auto.status.value.lastKey!!.endsWith("b.png"))
        assertNotEquals(first.scene.clock.styleId, current.applied.value!!.scene.clock.styleId)
        assertNull("the previous picture's files are cleaned up", store.load(first.id, true))
    }

    @Test
    fun `a folder that is gone is reported`() = runBlocking {
        auto.config.update { it.copy(source = ChangeSource.FOLDER, folder = "content://gone.docs/tree/root") }
        assertEquals(ChangeProblem.UNREADABLE, rotator.change())
    }
}

/** Stands in for the system file manager. */
class FolderProvider : android.content.ContentProvider() {
    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<String>?, s: String?, a: Array<String>?, o: String?) =
        MatrixCursor(projection).apply {
            for (file in folder.listFiles().orEmpty()) {
                val row = projection!!.map {
                    when (it) {
                        Document.COLUMN_MIME_TYPE -> if (file.extension == "png") "image/png" else "text/plain"
                        else -> file.name
                    }
                }
                addRow(row)
            }
        }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor =
        ParcelFileDescriptor.open(File(folder, DocumentsContract.getDocumentId(uri)), ParcelFileDescriptor.MODE_READ_ONLY)

    override fun getType(uri: Uri) = "image/png"

    override fun insert(uri: Uri, values: android.content.ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0

    override fun update(uri: Uri, values: android.content.ContentValues?, selection: String?, args: Array<String>?) = 0

    companion object {
        lateinit var folder: File
    }
}
