package com.the1ux.wallzy

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The real activity with its real injection, storage and navigation. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = WallzyApp::class, qualifiers = "w411dp-h891dp-xhdpi")
class AppFlowTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun awaitText(text: String) =
        compose.waitUntil(15_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun awaitDescription(text: String) =
        compose.waitUntil(15_000) { compose.onAllNodesWithContentDescription(text).fetchSemanticsNodes().isNotEmpty() }

    private fun back() = compose.onNodeWithContentDescription("Back").performClick()

    @Test
    fun aFreshInstallCanBrowseFavouriteAndCustomise() {
        awaitDescription("Event Horizon")
        compose.onAllNodesWithContentDescription("Event Horizon").onFirst().performClick()
        awaitText("Customise")
        compose.onNodeWithContentDescription("Add to favourites").performClick()
        awaitDescription("Remove from favourites")
        compose.onNodeWithText("Customise").performClick()
        awaitDescription("Presets")
        awaitText("Set wallpaper")
        back()
        awaitText("Customise")
        back()
        awaitDescription("Favourites")
        compose.onNodeWithContentDescription("Favourites").performClick()
        compose.onNodeWithContentDescription("Favourites").assertIsSelected()
        awaitDescription("Event Horizon")
    }

    @Test
    fun everyOtherScreenOpens() {
        awaitDescription("Search")
        compose.onNodeWithContentDescription("Search").performClick()
        awaitText("Abstract")
        compose.onNodeWithText("Abstract").performClick()
        compose.waitUntil(15_000) { compose.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasContentDescription("Terracotta"))
        back()
        awaitDescription("Categories")
        compose.onNodeWithContentDescription("Categories").performClick()
        awaitDescription("Categories")
        compose.waitUntil(15_000) { compose.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("City"))
        compose.onNodeWithText("City").performClick()
        awaitDescription("Blue Hour")
        compose.onNodeWithContentDescription("Blue Hour").performClick()
        awaitText("Unlock Pro")
        compose.onNodeWithText("Unlock Pro").performClick()
        awaitText("Restore purchase")
        compose.onNodeWithContentDescription("Close").performClick()
        awaitText("Customise")
        back()
        awaitDescription("Blue Hour")
        back()
        compose.onNodeWithContentDescription("Home").performClick()
        awaitDescription("Settings")
        compose.onNodeWithContentDescription("Settings").performClick()
        awaitText("Appearance")
        compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Licences"))
        compose.onNodeWithText("Licences").performClick()
        awaitText("Icons are from Lucide:")
    }

    @Test
    fun aStyleFromHomeOpensInStudio() {
        awaitDescription("Event Horizon")
        compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Clock styles"))
        compose.onNodeWithContentDescription("Liquid Stack").performClick()
        awaitText("Set wallpaper")
        compose.onNode(hasText("Liquid Stack").and(isSelected())).assertExists()
    }
}
