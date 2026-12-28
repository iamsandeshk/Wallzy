package com.the1ux.wallzy.engine.clock

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import com.the1ux.wallzy.domain.ClockSpec
import java.io.File
import java.time.LocalDateTime
import java.util.Locale
import org.junit.Assert.assertEquals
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
class ClockFaceTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val assets = ClockAssets.get(context)
    private val builder = ClockFaceBuilder(assets)

    private fun at(hour: Int, minute: Int, is24: Boolean = true, locale: Locale = Locale.UK) =
        ClockMoment(LocalDateTime.of(2026, 1, 5, hour, minute), is24, locale)

    private fun pixels(b: Bitmap) = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }

    private fun Bitmap.isClearAtEdges(): Boolean {
        val p = pixels(this)
        return (0 until width).all { p[it] ushr 24 == 0 && p[(height - 1) * width + it] ushr 24 == 0 } &&
            (0 until height).all { p[it * width] ushr 24 == 0 && p[it * width + width - 1] ushr 24 == 0 }
    }

    @Test
    fun `catalogue is large and consistent`() {
        assertTrue(assets.styles.size >= 100)
        assertTrue(assets.fonts.size >= 100)
        assertEquals(assets.styles.size, assets.styles.map { it.id }.toSet().size)
        val fonts = assets.fonts.map { it.id }.toSet()
        for (style in assets.styles) {
            assertTrue(style.id, style.font in fonts && style.layout in assets.layouts)
        }
        assertEquals("the default style exists", ClockSpec.DEFAULT_STYLE, assets.style(ClockSpec.DEFAULT_STYLE).id)
    }

    @Test
    fun `every style draws, fits its bitmap and has its own look`() {
        val moment = at(10, 28)
        val seen = HashMap<Int, String>()
        val cell = 200
        val columns = 13
        val sheet = Bitmap.createBitmap(columns * cell, (assets.styles.size + columns - 1) / columns * 250, Bitmap.Config.ARGB_8888)
        sheet.eraseColor(0xFF3B4A6B.toInt())
        val canvas = Canvas(sheet)
        assets.styles.forEachIndexed { i, style ->
            val face = builder.build(ClockSpec(styleId = style.id), moment, 150)
            val bitmap = face.behind!!
            assertNull(face.front)
            assertTrue("${style.id} is clipped", bitmap.isClearAtEdges())
            val same = seen.put(pixels(bitmap).contentHashCode(), style.id)
            assertNull("${style.id} looks like $same", same)
            canvas.drawBitmap(bitmap, i % columns * cell + 8f, i / columns * 250 + (250f - bitmap.height) / 2f, null)
        }
        File("build/renders").mkdirs()
        File("build/renders/styles.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun `every effect is used and every effect style is known`() {
        val used = assets.styles.map { it.effect }.filter { it.isNotEmpty() }.toSet()
        assertEquals(EffectScope.ALL.keys, used)
    }

    @Test
    fun `every font loads and fits`() {
        val blank = pixels(builder.build(ClockSpec(fontId = "inter"), at(10, 28), 160).behind!!).contentHashCode()
        for (font in assets.fonts - ClockAssets.INTER) {
            for (weight in setOf(font.minWeight, font.maxWeight)) {
                val face = builder.build(ClockSpec(fontId = font.id, weight = weight), at(10, 28), 160).behind!!
                assertTrue("${font.id} $weight is clipped", face.isClearAtEdges())
                assertTrue("${font.id} fell back to Inter", pixels(face).contentHashCode() != blank)
            }
        }
    }

    @Test
    fun `hours and minutes split between layers`() {
        for (id in listOf("wallzy", "duo", "flip", "station", "spoken", "cracked", "lightning")) {
            val split = builder.build(ClockSpec(styleId = id, hoursInFront = true), at(10, 28), 200)
            assertNotNull(split.behind)
            assertNotNull(split.front)
            assertNull(builder.build(ClockSpec(styleId = id, hoursInFront = true, minutesInFront = true), at(10, 28), 200).behind)
        }
    }

    @Test
    fun `extreme settings stay inside the bitmap`() {
        for (style in assets.styles.distinctBy { it.layout to it.effect }) {
            for (height in listOf(0.6f, 2f)) {
                val spec = ClockSpec(styleId = style.id, height = height, spacing = 0.2f, rotation = if (height > 1) 20f else -20f)
                assertTrue("${style.id} x$height", builder.build(spec, at(20, 58), 160).behind!!.isClearAtEdges())
            }
        }
    }

    @Test
    fun `wording follows clock format and language`() {
        assertEquals("21:41", at(21, 41).run { hours(false) + ":" + minutes() })
        assertEquals("9:41", at(21, 41, is24 = false).run { hours(false) + ":" + minutes() })
        assertEquals("12", at(0, 5, is24 = false).hours(false))
        assertEquals("Oh five", at(0, 5).text("minuteWords").replaceFirstChar { 'O' })
        assertEquals("o’clock", at(9, 0).text("minuteWords"))
        assertEquals("Forty-one", at(9, 41).text("minuteWords").replaceFirstChar { it.uppercase() })
        assertEquals("Neun", at(9, 41, locale = Locale.GERMANY).text("hourWords"))
        assertEquals(0, at(9, 0).week().second) // 5 January 2026 is a Monday, first day of the week in the UK.
        assertEquals(1, at(9, 0, locale = Locale.US).week().second)
    }
}
