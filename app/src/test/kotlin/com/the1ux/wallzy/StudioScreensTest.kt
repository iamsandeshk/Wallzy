package com.the1ux.wallzy

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.the1ux.wallzy.domain.ClockPreset
import com.the1ux.wallzy.domain.ClockSpec
import com.the1ux.wallzy.domain.ClockVisibility
import com.the1ux.wallzy.domain.SceneSpec
import com.the1ux.wallzy.engine.image.flatten
import com.the1ux.wallzy.engine.image.maskFromAlpha
import com.the1ux.wallzy.engine.mask.Mask
import com.the1ux.wallzy.engine.mask.MaskHistory
import com.the1ux.wallzy.engine.scene.SceneLayers
import com.the1ux.wallzy.studio.MaskEditor
import com.the1ux.wallzy.studio.StudioActions
import com.the1ux.wallzy.studio.StudioScreen
import com.the1ux.wallzy.studio.StudioStage
import com.the1ux.wallzy.studio.StudioState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioScreensTest : ScreenTest() {
    private var state by mutableStateOf(StudioState())
    private var presets by mutableStateOf(emptyList<ClockPreset>())
    private var paywall = false
    private var saved = false

    private fun studio(wallpaper: String, clock: ClockSpec = ClockSpec(), tab: Int = 0, isActive: Boolean = false) {
        val entry = demos.all.first { it.id == wallpaper }
        state = StudioState(
            StudioStage.Ready, runBlocking { demos.layers(wallpaper) },
            SceneSpec(clock.copy(centerY = entry.clockY)),
        )
        show {
            StudioScreen(
                state, presets, false, isActive, null,
                StudioActions(
                    onScene = { state = state.copy(scene = it(state.scene)) },
                    onSave = { saved = true },
                    onPaywall = { paywall = true },
                    onSavePreset = { presets = listOf(ClockPreset(1, it, state.scene.clock)) },
                    onDeletePreset = { id -> presets = presets.filter { it.id != id } },
                ),
                tab,
            )
        }
    }

    @Test
    fun styles() {
        studio("flower", ClockSpec(color = 0xFFFF0000.toInt(), fontId = "bungee", width = 0.6f))
        compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Stacked"))
        compose.onNodeWithText("Stacked").performClick()
        settle()
        compose.onNodeWithText("Duo").performClick()
        shot("20_studio_style")
        val clock = state.scene.clock
        assertEquals("duo", clock.styleId)
        assertNull(clock.fontId)
        assertNull(clock.color)
        assertTrue(clock.matchWallpaper)
        assertEquals(0.6f, clock.width, 0f)
        compose.onNodeWithText("Set wallpaper").performClick()
        assertTrue(saved)
    }

    @Test
    fun reshapedStyles() {
        studio("pines", ClockSpec(styleId = "cracked", width = 0.88f))
        compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Electric"))
        compose.onNodeWithText("Electric").performClick()
        settle()
        compose.onNodeWithText("Lightning").performClick()
        assertEquals("lightning", state.scene.clock.styleId)
        shot("20b_studio_reshaped")
    }

    @Test
    fun aProStyleLeadsToThePaywall() {
        studio("city", ClockSpec(styleId = "clear-stack"))
        shot("21_studio_pro_style")
        compose.onNodeWithText("Unlock Pro").performClick()
        assertTrue(paywall && !saved)
    }

    @Test
    fun fonts() {
        studio("pines", ClockSpec(styleId = "novel"), tab = 1)
        compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Script"))
        compose.onNodeWithText("Script").performClick()
        shot("22_studio_font")
    }

    @Test
    fun colours() {
        studio("orbs", ClockSpec(styleId = "duo"), tab = 2)
        compose.onNodeWithContentDescription("Wallpaper colours 1").performClick()
        assertTrue(state.scene.clock.color != null && state.scene.clock.accent != null)
        val swatches = compose.onAllNodes(hasScrollToNodeAction())[1]
        swatches.performScrollToNode(hasContentDescription("Colour Violet"))
        compose.onNodeWithContentDescription("Colour Violet").performClick()
        assertEquals(0xFF7C5CFF.toInt(), state.scene.clock.color)
        compose.onNodeWithText("Minutes").performClick()
        compose.onNodeWithContentDescription("Hue").performTouchInput { click(Offset(width * 0.5f, centerY)) }
        assertTrue(state.scene.clock.accent != null)
        shot("23_studio_colour")
        val first = compose.onAllNodes(hasScrollToNodeAction()).onFirst()
        first.performScrollToNode(hasText("Style's own"))
        compose.onNodeWithText("Style's own").performClick()
        assertNull(state.scene.clock.accent)
        assertTrue(!state.scene.clock.matchWallpaper)
        first.performScrollToNode(hasText("Match wallpaper"))
        compose.onNodeWithText("Match wallpaper").performClick()
        assertTrue(state.scene.clock.matchWallpaper)
    }

    @Test
    fun layoutAndDrag() {
        studio("cactus", ClockSpec(styleId = "skyline"), tab = 3)
        val before = state.scene.clock
        compose.onNodeWithContentDescription("Clock size").performTouchInput { click(Offset(width * 0.9f, centerY)) }
        assertTrue(state.scene.clock.width > before.width)
        compose.onNodeWithContentDescription("Wallpaper preview. Drag to move the clock.").performTouchInput {
            swipe(Offset(width * 0.5f, height * 0.25f), Offset(width * 0.5f, height * 0.4f))
        }
        assertTrue(state.scene.clock.centerY > before.centerY + 0.08f)
        assertEquals(0.5f, state.scene.clock.centerX, 0f)
        shot("24_studio_layout")
        compose.onNodeWithText("Both").performScrollTo().performClick()
        assertEquals(ClockVisibility.BOTH, state.scene.clock.visibility)
    }

    @Test
    fun depth() {
        studio("lighthouse", ClockSpec(styleId = "wallzy"), tab = 4, isActive = true)
        compose.onNodeWithText("Minutes in front").performClick()
        assertTrue(state.scene.clock.minutesInFront)
        shot("25_studio_depth")
        compose.onNodeWithText("Clock behind subject").performClick()
        compose.onNodeWithText("Minutes in front").assertIsNotEnabled()
    }

    @Test
    fun depthWithoutSubject() {
        studio("wave", tab = 4)
        state = state.copy(layers = SceneLayers(state.layers!!.flatten(), null), notice = R.string.notice_no_subject)
        settle()
        compose.onNodeWithText("Clock behind subject").assertIsNotEnabled().assertIsOff()
        compose.onNodeWithText("Paint subject").assertExists()
        shot("26_studio_flat")
    }

    @Test
    fun presetsAreSavedAndDeleted() {
        studio("arches", ClockSpec(styleId = "novel"), tab = 5)
        compose.onNodeWithText("Save this look").performClick()
        shot("27_preset_dialog")
        compose.onNodeWithText("Save").performClick()
        assertEquals("Novel", presets.single().name)
        shot("28_studio_presets")
        compose.onNodeWithContentDescription("Delete Novel").performClick()
        settle()
        compose.onNodeWithText("Delete").performClick()
        assertTrue(presets.isEmpty())
    }

    @Test
    fun tappingTheWallpaperHidesTheControls() {
        studio("balloon", ClockSpec(styleId = "bubble"))
        compose.onNodeWithContentDescription("Wallpaper preview. Drag to move the clock.").performTouchInput {
            click(Offset(width * 0.5f, height * 0.4f))
        }
        shot("29_studio_clean")
        compose.onNodeWithText("Set wallpaper").assertDoesNotExist()
    }

    @Test
    fun controlsAppearAfterLoadingAndWhenSwitchingTabs() {
        show { StudioScreen(state, emptyList(), false, false, null, StudioActions()) }
        compose.onNodeWithText("Opening photo…").assertExists()
        shot("31_studio_loading")
        state = StudioState(StudioStage.Ready, runBlocking { demos.layers("planet") })
        settle()
        compose.onNodeWithContentDescription("Depth").performClick()
        shot("32_studio_switched")
        compose.onNodeWithContentDescription("Layout").performClick()
        settle()
        compose.onNodeWithContentDescription("Clock size").performTouchInput {
            down(center)
            moveBy(Offset(width * 0.1f, 0f))
            moveBy(Offset(width * 0.1f, 0f))
        }
        compose.mainClock.advanceTimeBy(400)
        shot("33_slider_held")
    }

    @Test
    fun maskPaintAndUndo() {
        val layers = runBlocking { demos.layers("lighthouse") }
        val history = MaskHistory(maskFromAlpha(layers.subject!!, 709, 1536))
        val before = history.current.coverage()
        show { MaskEditor(layers.flatten(), history, {}, {}) }
        compose.onNodeWithText("Undo").assertIsNotEnabled()
        compose.onRoot().performTouchInput {
            swipe(Offset(width * 0.42f, height * 0.3f), Offset(width * 0.42f, height * 0.5f))
        }
        compose.waitForIdle()
        assertTrue(history.current.coverage() > before)
        shot("30_mask")
        compose.onNodeWithText("Undo").assertIsEnabled().performClick()
        assertEquals(before, history.current.coverage(), 0f)
    }

    @Test
    fun pinchDoesNotPaint() {
        val photo = runBlocking { demos.layers("peak") }.flatten()
        val history = MaskHistory(Mask(709, 1536))
        show { MaskEditor(photo, history, {}, {}) }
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
