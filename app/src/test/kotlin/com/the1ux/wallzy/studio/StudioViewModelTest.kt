package com.the1ux.wallzy.studio

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import com.the1ux.wallzy.R
import com.the1ux.wallzy.FakeLooks
import com.the1ux.wallzy.FakePresets
import com.the1ux.wallzy.FakeSettings
import com.the1ux.wallzy.common.ApplyResult
import com.the1ux.wallzy.common.ApplyWallpaper
import com.the1ux.wallzy.domain.AppSettings
import com.the1ux.wallzy.domain.AppliedWallpaper
import com.the1ux.wallzy.domain.ClockVisibility
import com.the1ux.wallzy.domain.WallpaperRepository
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import android.app.Application
import android.os.Looper

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class)
class StudioViewModelTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val store = LayerStore(context)
    private val repository = object : WallpaperRepository {
        override val applied = MutableStateFlow<AppliedWallpaper?>(null)

        override suspend fun setApplied(wallpaper: AppliedWallpaper) {
            applied.value = wallpaper
        }
    }
    private val settings = FakeSettings(AppSettings(clockVisibility = ClockVisibility.BOTH, tilt = false))
    private val presets = FakePresets()
    private val saved = FakeLooks()
    private val looks = FavouriteLooks(saved, store, DemoWallpapers(context))
    private lateinit var photo: File

    @Before
    fun writePhoto() {
        photo = File(context.cacheDir, "photo.png")
        val bitmap = Bitmap.createBitmap(300, 600, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF336699.toInt()) }
        photo.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun editor(result: SegmentationResult, args: Map<String, String> = mapOf(StudioViewModel.ARG_PHOTO to Uri.fromFile(photo).toString())) = StudioViewModel(
        SavedStateHandle(args),
        PhotoLoader(context),
        DemoWallpapers(context),
        DemoWallpapers(context),
        object : SubjectSegmenter {
            override suspend fun segment(photo: Bitmap, onDownloadingModel: () -> Unit) = result
        },
        ApplyWallpaper(WallpaperApplier(store, repository)),
        presets,
        looks,
        settings,
        settings,
    )

    /** Main-thread coroutines only advance while the Robolectric looper is being run. */
    private fun StudioViewModel.await(condition: (StudioState) -> Boolean): StudioState {
        val end = System.currentTimeMillis() + 20_000
        while (!condition(state.value)) {
            check(System.currentTimeMillis() < end) { "Timed out in ${state.value}" }
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
        return state.value
    }

    private val ready = { s: StudioState -> s.stage == StudioStage.Ready }

    @Test
    fun `a photo with no subject falls back to a flat clock`() {
        val state = editor(SegmentationResult.NoSubject).await(ready)
        assertNull(state.layers!!.subject)
        assertEquals(R.string.notice_no_subject, state.notice)
    }

    @Test
    fun `painting a subject after a failed cutout adds depth and saves`() {
        val editor = editor(SegmentationResult.Unavailable)
        assertEquals(R.string.notice_unavailable, editor.await(ready).notice)

        editor.startMaskEditing()
        val history = editor.history!!
        history.beginStroke()
        history.current.paint(150f, 300f, 150f, 600f, 60f, erase = false)
        editor.finishMaskEditing()
        val state = editor.await { it.stage == StudioStage.Ready }
        assertNotNull(state.layers!!.subject)
        assertNull(state.notice)

        editor.save(chooseScreens = true)
        editor.await { !it.saving }
        val applied = repository.applied.value!!
        assertTrue(applied.hasSubject)
        assertEquals(state.scene, applied.scene)
        runBlocking {
            assertNotNull(store.load(applied.id, hasSubject = true))
            assertEquals(ApplyResult.Saved(true), withTimeout(5000) { editor.events.first() })
        }
    }

    @Test
    fun `erasing the whole subject returns to a flat clock`() {
        val editor = editor(SegmentationResult.Found(Mask(300, 600).apply { paint(150f, 400f, 150f, 400f, 50f, false) }))
        assertNotNull(editor.await(ready).layers!!.subject)
        editor.startMaskEditing()
        editor.history!!.beginStroke()
        editor.history!!.current.paint(150f, 400f, 150f, 400f, 200f, erase = true)
        editor.finishMaskEditing()
        assertNull(editor.await(ready).layers!!.subject)
    }

    @Test
    fun `cancelling a mask edit changes nothing`() {
        val editor = editor(SegmentationResult.Found(Mask(300, 600).apply { paint(150f, 400f, 150f, 400f, 50f, false) }))
        val before = editor.await(ready).layers
        editor.startMaskEditing()
        editor.history!!.beginStroke()
        editor.history!!.current.data.fill(0)
        editor.cancelMaskEditing()
        assertEquals(before, editor.state.value.layers)
    }

    @Test
    fun `an unreadable photo is reported`() {
        val state = editor(SegmentationResult.NoSubject, mapOf(StudioViewModel.ARG_PHOTO to Uri.fromFile(File("/nope.jpg")).toString()))
            .await { it.stage is StudioStage.Failed }
        assertEquals(StudioStage.Failed(R.string.error_photo), state.stage)
    }

    @Test
    fun `a catalogue wallpaper opens with the chosen style and the user's defaults`() {
        val args = mapOf(StudioViewModel.ARG_WALLPAPER to "sail", StudioViewModel.ARG_STYLE to "duo")
        val state = editor(SegmentationResult.NoSubject, args).await(ready)
        assertNotNull(state.layers!!.subject)
        assertTrue(state.isProWallpaper)
        assertEquals("duo", state.scene.clock.styleId)
        assertEquals(0.28f, state.scene.clock.centerY, 0f)
        assertEquals(ClockVisibility.BOTH, state.scene.clock.visibility)
        assertTrue(!state.scene.tilt.enabled)
    }

    @Test
    fun `an unknown wallpaper is reported`() {
        val state = editor(SegmentationResult.NoSubject, mapOf(StudioViewModel.ARG_WALLPAPER to "gone"))
            .await { it.stage is StudioStage.Failed }
        assertEquals(StudioStage.Failed(R.string.error_wallpaper), state.stage)
    }

    private fun StudioViewModel.awaitFavourite(expected: Boolean) = await { isFavourite.value == expected }

    @Test
    fun `a customised catalogue wallpaper is saved without copying its picture`() {
        val editor = editor(SegmentationResult.NoSubject, mapOf(StudioViewModel.ARG_WALLPAPER to "wave"))
        editor.await(ready)
        editor.updateScene { it.copy(clock = it.clock.copy(styleId = "duo")) }
        editor.toggleFavourite()
        editor.awaitFavourite(true)
        val look = saved.looks.value.single()
        assertEquals("wave" to null, look.wallpaperId to look.layersId)
        assertEquals("duo", look.scene.clock.styleId)

        editor.updateScene { it.copy(clock = it.clock.copy(width = 0.5f)) }
        editor.awaitFavourite(false)
        editor.updateScene { look.scene }
        editor.awaitFavourite(true)
        editor.toggleFavourite()
        editor.awaitFavourite(false)
        assertTrue(saved.looks.value.isEmpty())
    }

    @Test
    fun `a photo favourite keeps its cutout and opens again as it was`() {
        val editor = editor(SegmentationResult.Found(Mask(300, 600).apply { paint(150f, 400f, 150f, 400f, 50f, false) }))
        editor.await(ready)
        editor.updateScene { it.copy(clock = it.clock.copy(styleId = "duo")) }
        editor.toggleFavourite()
        editor.awaitFavourite(true)
        val look = saved.looks.value.single()
        // Applying a wallpaper clears out the previous one's files, which must not touch favourites.
        editor.save(chooseScreens = false)
        editor.await { !it.saving }

        val again = editor(SegmentationResult.Unavailable, mapOf(StudioViewModel.ARG_LOOK to look.id.toString()))
        val state = again.await(ready)
        assertNotNull(state.layers!!.subject)
        assertEquals(look.scene, state.scene)
        again.awaitFavourite(true)
        again.toggleFavourite()
        again.awaitFavourite(false)
        again.await { File(context.filesDir, "looks").list().isNullOrEmpty() }
    }
}
