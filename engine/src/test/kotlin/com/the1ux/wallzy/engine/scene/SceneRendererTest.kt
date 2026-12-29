package com.the1ux.wallzy.engine.scene

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import com.the1ux.wallzy.domain.SceneSpec
import com.the1ux.wallzy.domain.ClockSpec
import com.the1ux.wallzy.engine.clock.ClockMoment
import com.the1ux.wallzy.engine.image.DemoWallpapers
import com.the1ux.wallzy.engine.image.LayerBuilder
import com.the1ux.wallzy.engine.image.LayerStore
import com.the1ux.wallzy.engine.image.maskFromAlpha
import com.the1ux.wallzy.engine.mask.Mask
import java.io.File
import java.time.LocalDateTime
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
    private val moment = ClockMoment(LocalDateTime.of(2026, 1, 5, 9, 41), true, Locale.UK)

    private fun render(layers: SceneLayers, scene: SceneSpec, tiltX: Float = 0f, name: String? = null, alpha: Float = 1f): Bitmap {
        val out = Bitmap.createBitmap(540, 1200, Bitmap.Config.ARGB_8888)
        renderer.draw(Canvas(out), 540, 1200, layers, scene, moment, tiltX, 0f, alpha)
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
        val clock = ClockSpec(color = WHITE)
        val deep = render(blockLayers(), SceneSpec(clock, depth = true))
        val flat = render(blockLayers(), SceneSpec(clock, depth = false))
        val white = { b: Bitmap ->
            IntArray(540 * 1200).also { b.getPixels(it, 0, 540, 0, 0, 540, 1200) }.count { it == WHITE }
        }
        assertEquals(0, white(deep))
        assertNotEquals(0, white(flat))
        assertEquals(0, white(render(blockLayers(), SceneSpec(clock, depth = false), alpha = 0f)))

        val hoursOnly = white(render(blockLayers(), SceneSpec(clock.copy(hoursInFront = true))))
        val both = white(render(blockLayers(), SceneSpec(clock.copy(hoursInFront = true, minutesInFront = true))))
        assertTrue(hoursOnly in 1 until both)
    }

    @Test
    fun `a prepared clock is ready for every renderer, wherever it is moved`() {
        val cache = SceneCache()
        val layers = blockLayers()
        val scene = SceneSpec(ClockSpec(styleId = "cracked", centerY = 0.3f))
        val first = SceneRenderer(context, cache)
        fun SceneRenderer.ready(scene: SceneSpec) = isReady(540, 1200, layers, scene, moment)
        assertTrue(!first.ready(scene))
        first.prepare(540, 1200, layers, scene, moment)
        assertTrue(first.ready(scene) && SceneRenderer(context, cache).ready(scene))
        assertTrue(first.ready(scene.copy(clock = scene.clock.copy(centerX = 0.2f))))
        assertTrue(!first.ready(scene.copy(clock = scene.clock.copy(styleId = "duo"))))

        // What is on screen must outlive the shared cache, or the clock would vanish.
        first.draw(Canvas(Bitmap.createBitmap(540, 1200, Bitmap.Config.ARGB_8888)), 540, 1200, layers, scene, moment)
        cache.clear()
        assertTrue(first.ready(scene))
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
    fun `every demo has a subject in front of its clock, and leaves the time readable`() = runBlocking {
        val demos = DemoWallpapers(context)
        val clear = Bitmap.createBitmap(4, 8, Bitmap.Config.ARGB_8888)
        fun visible(layers: SceneLayers, clock: ClockSpec): Int {
            fun draw(alpha: Float) = IntArray(180 * 400).also { out ->
                val b = Bitmap.createBitmap(180, 400, Bitmap.Config.ARGB_8888)
                renderer.draw(Canvas(b), 180, 400, layers, SceneSpec(clock), moment, 0f, 0f, alpha)
                b.getPixels(out, 0, 180, 0, 0, 180, 400)
            }
            val with = draw(1f)
            val without = draw(0f)
            return with.indices.count { with[it] != without[it] }
        }
        val wrong = demos.all.mapNotNull { demo ->
            val layers = demos.thumbnail(demo.id)
            val clock = demo.clock
            val share = visible(layers, clock) / visible(SceneLayers(layers.background, clear), clock).toFloat()
            "${demo.id} $share".takeIf { share !in 0.45f..0.985f }
        }
        assertEquals(emptyList<String>(), wrong)
    }

    @Test
    fun `demo wallpapers render`() = runBlocking {
        val demos = DemoWallpapers(context)
        for (demo in demos.all) {
            val layers = demos.layers(demo.id)
            assertEquals(layers.background.width, layers.subject!!.width)
            render(layers, SceneSpec(demo.clock), name = demo.id)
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
