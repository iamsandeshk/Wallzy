package com.the1ux.wallzy

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.the1ux.wallzy.domain.ClockSpec
import com.the1ux.wallzy.domain.SceneSpec
import com.the1ux.wallzy.engine.clock.ClockMoment
import com.the1ux.wallzy.engine.scene.SceneLayers
import com.the1ux.wallzy.engine.scene.SceneRenderer
import java.io.File
import java.time.LocalDateTime
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment

/** Glass digits bend the wallpaper with a shader, which only a hardware canvas can show. */
class LiquidClockTest : ScreenTest() {
    private val moment = ClockMoment(LocalDateTime.of(2026, 1, 5, 9, 41), true, Locale.UK)

    private fun sheet(name: String, cells: List<Triple<String, String, ClockSpec.() -> ClockSpec>>, columns: Int, tilt: Float = 0f) {
        val renderer = SceneRenderer(RuntimeEnvironment.getApplication())
        val pictures = cells.map { (wall, _, _) -> runBlocking { demos.layers(wall) } }
        show {
            Canvas(Modifier.fillMaxSize()) {
                val rows = (cells.size + columns - 1) / columns
                val w = (size.width / columns).toInt()
                val h = (size.height / rows).toInt()
                drawIntoCanvas {
                    val canvas = it.nativeCanvas
                    assertTrue("needs a hardware canvas", canvas.isHardwareAccelerated)
                    cells.forEachIndexed { i, (_, style, change) ->
                        val spec = ClockSpec(styleId = style, centerY = if (rows > 1) 0.33f else 0.3f, width = 0.86f).change()
                        canvas.save()
                        canvas.translate(i % columns * w.toFloat(), i / columns * h.toFloat())
                        canvas.clipRect(0, 0, w - 3, h - 3)
                        renderer.draw(canvas, w, h, pictures[i], SceneSpec(spec), moment, tilt)
                        canvas.restore()
                    }
                }
            }
        }
        shot(name)
    }

    /** Stripes seen through flat glass keep their place, so any that move were bent. */
    @Test
    fun glassBendsThePicture() {
        val stripes = Bitmap.createBitmap(822, 1782, Bitmap.Config.ARGB_8888)
        for (x in 0 until stripes.width) for (y in 0 until stripes.height) {
            stripes.setPixel(x, y, if (y / 20 % 2 == 0) Color.RED else Color.BLUE)
        }
        val renderer = SceneRenderer(RuntimeEnvironment.getApplication())
        show {
            Canvas(Modifier.fillMaxSize()) {
                drawIntoCanvas {
                    renderer.draw(
                        it.nativeCanvas, size.width.toInt(), size.height.toInt(), SceneLayers(stripes, null),
                        SceneSpec(ClockSpec(styleId = "liquid-poster", centerY = 0.4f, width = 0.86f, showDate = false, color = Color.WHITE)), moment,
                    )
                }
            }
        }
        shot("54_liquid_bend")
        val shown = ImageIO.read(File("build/screens/54_liquid_bend.png"))
        var bent = 0
        for (x in 0 until shown.width) for (y in shown.height / 4 until shown.height / 2) {
            val pixel = shown.getRGB(x, y)
            val red = Color.red(pixel) - Color.blue(pixel)
            val was = Color.red(stripes.getPixel(x, y)) - Color.blue(stripes.getPixel(x, y))
            if (abs(red) > 60 && red > 0 != was > 0) bent++
        }
        assertTrue("only $bent pixels show another part of the picture", bent > 2000)
    }

    @Test
    fun oneClock() = sheet("50_liquid", listOf(Triple("peak", "liquid-glass") { this }), 1)

    @Test
    fun onManyPictures() = sheet(
        "51_liquid_walls",
        listOf("event-horizon", "cherry-hill", "clockwork", "moonwatch", "paper-blob", "half-jove", "water-gate", "flower", "city").map { Triple(it, "liquid-glass") { this } }, 3,
    )

    @Test
    fun everyGlassStyle() = sheet(
        "52_liquid_styles",
        listOf("liquid-glass", "liquid-tall", "liquid-round", "liquid-stack", "liquid-poster", "liquid-bubble").map { Triple("moonwatch", it) { this } }, 3,
    )

    @Test
    fun inFrontOfTheSubject() = sheet(
        "53_liquid_front", listOf(Triple("cherry-hill", "liquid-glass") { copy(hoursInFront = true, minutesInFront = true, centerY = 0.42f) }), 1, tilt = 1f,
    )
}
