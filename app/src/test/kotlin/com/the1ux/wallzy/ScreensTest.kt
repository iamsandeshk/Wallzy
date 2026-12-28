package com.the1ux.wallzy

import android.app.Application
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.the1ux.wallzy.editor.EditorScreen
import com.the1ux.wallzy.editor.EditorStage
import com.the1ux.wallzy.editor.EditorState
import com.the1ux.wallzy.editor.MaskEditor
import com.the1ux.wallzy.engine.image.DemoWallpapers
import com.the1ux.wallzy.engine.image.flatten
import com.the1ux.wallzy.engine.image.maskFromAlpha
import com.the1ux.wallzy.engine.mask.Mask
import com.the1ux.wallzy.engine.mask.MaskHistory
import com.the1ux.wallzy.engine.scene.SceneLayers
import com.the1ux.wallzy.home.DemoItem
import com.the1ux.wallzy.home.HomeScreen
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h891dp-xhdpi")
class ScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val demos by lazy { DemoWallpapers(context) }

    private fun shot(name: String) =
        compose.onRoot().captureRoboImage("build/screens/$name.png", RoborazziOptions())

    @Test
    fun home() {
        val items = runBlocking { demos.all.map { DemoItem(it, demos.thumbnail(it.id)) } }
        var opened: String? = null
        compose.setContent { HomeScreen(items, {}, { opened = it }) }
        shot("home")
        compose.onNodeWithText("Ringed World").performClick()
        assertEquals("planet", opened)
    }

    @Composable
    private fun Editor(initial: EditorState, isActive: Boolean = false, onChange: (EditorState) -> Unit = {}) {
        var state by remember { mutableStateOf(initial) }
        EditorScreen(state, isActive, null, {}, { change ->
            state = state.copy(scene = change(state.scene))
            onChange(state)
        }, {}, {})
    }

    @Test
    fun editorControlsAndClockDrag() {
        val layers = runBlocking { demos.layers("cactus") }
        var latest = EditorState(stage = EditorStage.Ready, layers = layers)
        val start = latest.scene.clock
        compose.setContent { Editor(latest) { latest = it } }
        shot("editor")

        compose.onNodeWithText("Clock behind subject").performClick()
        assertTrue(!latest.scene.depth)
        compose.onNodeWithText("Both").performClick()
        compose.onNodeWithText("Tilt effect").performClick()
        assertTrue(!latest.scene.tilt.enabled)
        compose.onNodeWithContentDescription("Clock size").performTouchInput { click(Offset(width * 0.9f, centerY)) }
        assertTrue(latest.scene.clock.width > start.width)
        compose.onNodeWithContentDescription("Wallpaper preview. Drag to move the clock.").performTouchInput {
            swipe(Offset(width * 0.5f, height * 0.25f), Offset(width * 0.5f, height * 0.4f))
        }
        assertTrue(latest.scene.clock.centerY > start.centerY + 0.08f)
        assertEquals(0.5f, latest.scene.clock.centerX, 0f)
        shot("editor_changed")
    }

    @Test
    fun editorWithoutSubject() {
        val photo = runBlocking { demos.layers("wave") }.flatten()
        compose.setContent {
            Editor(EditorState(EditorStage.Ready, SceneLayers(photo, null), notice = R.string.notice_no_subject), isActive = true)
        }
        compose.onNodeWithText("Clock behind subject").assertIsNotEnabled().assertIsOff()
        compose.onNodeWithText("Paint subject").assertExists()
        shot("editor_flat")
    }

    @Test
    fun loadingState() {
        compose.setContent { Editor(EditorState()) }
        compose.onNodeWithText("Opening photo…").assertExists()
        shot("loading")
    }

    @Test
    fun maskPaintAndUndo() {
        val layers = runBlocking { demos.layers("lighthouse") }
        val history = MaskHistory(maskFromAlpha(layers.subject!!, 709, 1536))
        val before = history.current.coverage()
        compose.setContent { MaskEditor(layers.flatten(), history, {}, {}) }
        compose.onNodeWithText("Undo").assertIsNotEnabled()
        compose.onRoot().performTouchInput {
            swipe(Offset(width * 0.42f, height * 0.3f), Offset(width * 0.42f, height * 0.5f))
        }
        compose.waitForIdle()
        assertTrue(history.current.coverage() > before)
        shot("mask")
        compose.onNodeWithText("Undo").assertIsEnabled().performClick()
        assertEquals(before, history.current.coverage(), 0f)
    }

    @Test
    fun pinchDoesNotPaint() {
        val photo = runBlocking { demos.layers("peak") }.flatten()
        val history = MaskHistory(Mask(709, 1536))
        compose.setContent { MaskEditor(photo, history, {}, {}) }
        compose.onRoot().performTouchInput {
            down(0, Offset(width * 0.4f, height * 0.4f))
            moveBy(0, Offset(30f, 0f))
            down(1, Offset(width * 0.6f, height * 0.4f))
            repeat(5) {
                updatePointerBy(0, Offset(-15f, 0f))
                updatePointerBy(1, Offset(15f, 0f))
                move()
            }
            up(0)
            up(1)
        }
        assertEquals(0f, history.current.coverage(), 0f)
    }
}
