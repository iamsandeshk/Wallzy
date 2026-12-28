package com.the1ux.wallzy.engine.clock

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import com.the1ux.wallzy.domain.ClockSpec
import com.the1ux.wallzy.domain.SceneSpec
import com.the1ux.wallzy.engine.image.DemoWallpapers
import com.the1ux.wallzy.engine.scene.SceneRenderer
import com.the1ux.wallzy.engine.scene.WallpaperColors
import java.io.File
import java.time.LocalDateTime
import java.util.Locale
import org.junit.Assert.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class ReshapedClockTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val assets = ClockAssets.get(context)
    private val builder = ClockFaceBuilder(assets)

    private fun at(hour: Int, minute: Int) = ClockMoment(LocalDateTime.of(2026, 1, 5, hour, minute), is24Hour = true, locale = Locale.UK)

    /** Renders the reshaped clocks on real wallpapers for review. */
    @Test
    fun `reshaped styles on wallpapers`() {
        val demos = DemoWallpapers(context)
        val layers = runBlocking { demos.all.map { it to demos.thumbnail(it.id) } }
        val renderer = SceneRenderer(context)
        val styles = assets.styles.takeWhile { it.id != ClockSpec.DEFAULT_STYLE }
        val w = 230
        val h = 330
        styles.chunked(24).forEachIndexed { page, chunk ->
            val sheet = Bitmap.createBitmap(8 * w, 3 * h, Bitmap.Config.ARGB_8888)
            chunk.forEachIndexed { i, style ->
                val (wall, pictures) = layers[(i * 5 + page * 7) % layers.size]
                val cell = Bitmap.createBitmap(w - 6, 480, Bitmap.Config.ARGB_8888)
                val scene = SceneSpec(clock = ClockSpec(styleId = style.id, centerY = wall.clockY, width = 0.88f), depth = i % 3 == 0)
                renderer.draw(Canvas(cell), cell.width, cell.height, pictures, scene, at(12, 45))
                Canvas(sheet).drawBitmap(cell, (i % 8 * w).toFloat(), (i / 8 * h).toFloat(), null)
                Canvas(sheet).drawText(style.id, i % 8 * w + 6f, i / 8 * h + h - 8f, Paint().apply { textSize = 15f; color = -1; setShadowLayer(3f, 0f, 0f, 0xFF000000.toInt()) })
                val start = System.nanoTime()
                builder.build(ClockSpec(styleId = style.id), at(12, 45), 950)
                val took = (System.nanoTime() - start) / 1_000_000
                println("TIME $took ${style.id}")
            }
            File("build/renders").mkdirs()
            File("build/renders/reshaped$page.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test
    fun `matched colours can be read on every wallpaper`() {
        val demos = DemoWallpapers(context)
        val hard = ArrayList<String>()
        for (wall in demos.all) {
            val colors = WallpaperColors.of(runBlocking { demos.thumbnail(wall.id) }, wall.clockY)
            val neutral = WallpaperColors.contrast(colors.neutral, colors.background)
            if (neutral < 2.4f) hard += "${wall.id} neutral $neutral"
            // The strong colour may lean on its hue to stand out, but not entirely.
            val vivid = WallpaperColors.contrast(colors.vivid, colors.background)
            if (vivid < 1.5f) hard += "${wall.id} vivid $vivid"
        }
        assertEquals(emptyList<String>(), hard)
    }
}
