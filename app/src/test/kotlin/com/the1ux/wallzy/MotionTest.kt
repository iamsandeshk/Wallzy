package com.the1ux.wallzy

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Freezes page transitions part of the way through, and saves what they look like. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = WallzyApp::class, qualifiers = "w411dp-h891dp-xhdpi")
class MotionTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun await(description: String) = compose.waitUntil(15_000) {
        compose.onAllNodesWithContentDescription(description).fetchSemanticsNodes().isNotEmpty()
    }

    private fun shot(name: String) = compose.onRoot().captureRoboImage("build/screens/$name.png", RoborazziOptions())

    /** Runs [action], captures the frames at [times] milliseconds, then lets everything finish. */
    private fun during(name: String, vararg times: Long, action: () -> Unit) {
        compose.mainClock.autoAdvance = false
        action()
        var now = 0L
        for (time in times) {
            Thread.sleep(150)
            compose.mainClock.advanceTimeBy(time - now)
            now = time
            shot("${name}_$time")
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
    }

    private fun press(description: String) =
        compose.onAllNodesWithContentDescription(description).onFirst().performSemanticsAction(SemanticsActions.OnClick)

    /** Holds a back swipe at [progress] and captures it: the page has to stay where the finger is. */
    private fun holdBack(name: String, edge: Int, progress: Float) {
        val dispatcher = compose.activity.onBackPressedDispatcher
        fun event(p: Float) = androidx.activity.BackEventCompat(0f, 900f, p, edge)
        compose.runOnUiThread { dispatcher.dispatchOnBackStarted(event(0f)) }
        for (step in 1..4) {
            compose.waitForIdle()
            compose.runOnUiThread { dispatcher.dispatchOnBackProgressed(event(progress * step / 4)) }
        }
        compose.waitForIdle()
        shot(name)
    }

    @Test
    fun pagesMoveAsOnePiece() {
        await("Event Horizon")
        Thread.sleep(500)
        during("40_open", 80, 160, 300) { press("Event Horizon") }
        await("Add to favourites")
        Thread.sleep(500)
        during("41_studio", 80, 200) {
            compose.onNodeWithText("Customise").performSemanticsAction(SemanticsActions.OnClick)
        }
        await("Presets")
        Thread.sleep(500)
        holdBack("42_studio_swipe", edge = 0, progress = 0.4f)
        assertEquals("both pages show during the swipe", 1, compose.onAllNodesWithText("Customise").fetchSemanticsNodes().size)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.dispatchOnBackCancelled() }
        await("Presets")
        press("Back")
        await("Add to favourites")
        compose.waitUntil(15_000) { compose.onAllNodesWithContentDescription("Presets").fetchSemanticsNodes().isEmpty() }
        holdBack("43_detail_swipe", edge = 1, progress = 0.4f)
        assertEquals("both pages show during the swipe", 1, compose.onAllNodesWithText("Clock styles").fetchSemanticsNodes().size)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        await("Categories")
        compose.waitUntil(15_000) { compose.onAllNodesWithText("Customise").fetchSemanticsNodes().isEmpty() }
        during("44_tab", 60, 140) { press("Favourites") }
        during("45_push", 80, 160) { press("Search") }
        compose.waitForIdle()
        assertEquals(0, compose.onAllNodesWithContentDescription("Presets").fetchSemanticsNodes().size)
    }
}
