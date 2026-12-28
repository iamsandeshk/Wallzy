package com.the1ux.wallzy

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.the1ux.wallzy.common.ScenePreview
import com.the1ux.wallzy.common.releaseClocks
import com.the1ux.wallzy.domain.ClockSpec
import com.the1ux.wallzy.domain.SceneSpec
import com.the1ux.wallzy.engine.scene.SceneLayers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Clocks are drawn in the background, so make sure that they do turn up. */
class SmoothSceneTest : ScreenTest() {
    private val layers = SceneLayers(Bitmap.createBitmap(90, 195, Bitmap.Config.ARGB_8888).apply { eraseColor(BLUE) }, null)
    private var scene by mutableStateOf(SceneSpec(ClockSpec(color = WHITE)))

    private fun white(name: String): Int {
        shot(name)
        val image = BitmapFactory.decodeFile("build/screens/$name.png")
        return IntArray(image.width * image.height)
            .also { image.getPixels(it, 0, image.width, 0, 0, image.width, image.height) }
            .count { it == WHITE }
    }

    @Test
    fun clockAppearsFollowsChangesAndOutlivesTheCache() {
        show { ScenePreview(layers, scene, Modifier.fillMaxSize()) }
        val first = white("50_clock")
        assertTrue("no clock", first > 1000)

        scene = scene.copy(clock = scene.clock.copy(styleId = "cracked"))
        val changed = white("51_clock_changed")
        assertTrue("clock vanished", changed > 1000)
        assertNotEquals(first, changed)

        compose.runOnUiThread { releaseClocks() }
        assertEquals(changed, white("52_clock_after_release"))
    }

    private companion object {
        const val BLUE = 0xFF0000FF.toInt()
        const val WHITE = 0xFFFFFFFF.toInt()
    }
}
