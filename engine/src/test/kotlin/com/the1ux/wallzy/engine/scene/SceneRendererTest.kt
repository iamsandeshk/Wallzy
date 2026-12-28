package com.the1ux.wallzy.engine.scene

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import com.the1ux.wallzy.domain.SceneSpec
import com.the1ux.wallzy.domain.ClockSpec
import com.the1ux.wallzy.engine.image.DemoWallpapers
import com.the1ux.wallzy.engine.image.LayerBuilder
import com.the1ux.wallzy.engine.image.LayerStore
import com.the1ux.wallzy.engine.image.maskFromAlpha
import com.the1ux.wallzy.engine.mask.Mask
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class SceneRendererTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val renderer = SceneRenderer(context)
    private val moment = ZonedDateTime.of(2026, 1, 5, 9, 41, 0, 0, ZoneId.of("UTC"))
    private val text = ClockText("09:41", "Monday, 5 January")

    private fun render(layers: SceneLayers, scene: SceneSpec, tiltX: Float = 0f, name: String? = null, alpha: Float = 1f): Bitmap {
        val out = Bitmap.createBitmap(540, 1200, Bitmap.Config.ARGB_8888)
        renderer.draw(Canvas(out), 540, 1200, layers, scene, text, tiltX, 0f, alpha)
        name?.let {
            val file = File("build/renders/$it.png").apply { parentFile!!.mkdirs() }
            file.outputStream().use { s -> out.compress(Bitmap.CompressFormat.PNG, 100, s) }
        }
        return out
    }

    /** A blue background with a red block covering the whole lower part of the clock's area. */
    private fun blockLayers() = SceneLayers(
        Bitmap.createBitmap(600, 1300, Bitmap.Config.ARGB_8888).apply { eraseColor(BLUE) },
        Bitmap.createBitmap(600, 1300, Bitmap.Config.ARGB_8888).apply { eraseColor(RED) },
    )

    @Test
    fun `subject covers the clock only when depth is on`() {
        val deep = render(blockLayers(), SceneSpec(depth = true))
        val flat = render(blockLayers(), SceneSpec(depth = false))
        val white = { b: Bitmap ->
            IntArray(540 * 1200).also { b.getPixels(it, 0, 540, 0, 0, 540, 1200) }.count { it == WHITE }
        }
        assertEquals(0, white(deep))
        assertNotEquals(0, white(flat))
        assertEquals(0, white(render(blockLayers(), SceneSpec(depth = false), alpha = 0f)))
    }

    @Test
    fun `rebuilding layers replaces the subject behind the clock`() {
        val source = Bitmap.createBitmap(600, 1300, Bitmap.Config.ARGB_8888).apply {
            eraseColor(BLUE)
            for (y in 500 until 900) for (x in 200 until 400) setPixel(x, y, RED)
        }
        val mask = Mask(300, 650).apply {
            for (y in 250 until 450) for (x in 100 until 200) data[y * 300 + x] = -1
        }
        val layers = LayerBuilder.build(source, mask)
        assertEquals(BLUE, layers.background.getPixel(300, 700))
        assertEquals(RED, layers.subject!!.getPixel(300, 700))
        assertEquals(0, layers.subject!!.getPixel(20, 20) ushr 24)
    }

    @Test
    fun `layers survive saving and a missing folder reads as null`() = runBlocking {
        val store = LayerStore(context)
        val id = store.save(blockLayers())
        assertEquals(600, store.load(id, hasSubject = true)!!.background.width)
        val second = store.save(SceneLayers(blockLayers().background, null))
        store.deleteAllExcept(second)
        assertNull(store.load(id, hasSubject = true))
        assertNotNull(store.load(second, hasSubject = false))
        assertNull("subject expected but absent", store.load(second, hasSubject = true))
    }

    @Test
    fun `clock text follows 12 and 24 hour settings`() {
        val evening = moment.withHour(21)
        assertEquals("21:41", ClockText.at(evening, true, Locale.UK).time)
        assertEquals("9:41", ClockText.at(evening, false, Locale.UK).time)
    }

    @Test
    fun `demo wallpapers render`() = runBlocking {
        val demos = DemoWallpapers(context)
        for (demo in demos.all) {
            val layers = demos.layers(demo.id)
            assertEquals(layers.background.width, layers.subject!!.width)
            render(layers, SceneSpec(ClockSpec(centerY = demo.clockCenterY)), name = demo.id)
        }
        // The automatic path on the same picture, at full tilt, where a bad fill would show.
        val layers = demos.layers("balloon")
        val source = layers.background.copy(Bitmap.Config.ARGB_8888, true)
        Canvas(source).drawBitmap(layers.subject!!, 0f, 0f, null)
        val auto = LayerBuilder.build(source, maskFromAlpha(layers.subject!!, 709, 1536))
        render(auto, SceneSpec(ClockSpec(centerY = 0.2f)), tiltX = 1f, name = "auto_tilted")
        render(SceneLayers(auto.background, null), SceneSpec(), alpha = 0f, name = "auto_fill")
        Unit
    }

    private companion object {
        const val RED = 0xFFFF0000.toInt()
        const val BLUE = 0xFF0000FF.toInt()
        const val WHITE = 0xFFFFFFFF.toInt()
    }
}
