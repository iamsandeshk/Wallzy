package com.the1ux.wallzy

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import com.the1ux.wallzy.detail.DetailScreen
import com.the1ux.wallzy.detail.DetailState
import com.the1ux.wallzy.domain.CatalogState
import com.the1ux.wallzy.domain.ProPlan
import com.the1ux.wallzy.domain.ClockSpec
import com.the1ux.wallzy.domain.SceneSpec
import com.the1ux.wallzy.glass.GlassQuality
import com.the1ux.wallzy.glass.GlassStyle
import com.the1ux.wallzy.main.CategoryScreen
import com.the1ux.wallzy.main.FAVOURITES
import com.the1ux.wallzy.main.LibraryState
import com.the1ux.wallzy.main.LicencesScreen
import com.the1ux.wallzy.main.MainActions
import com.the1ux.wallzy.main.MainScreen
import com.the1ux.wallzy.main.SETTINGS
import com.the1ux.wallzy.main.SearchScreen
import com.the1ux.wallzy.paywall.PaywallScreen
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryScreensTest : ScreenTest() {
    @Test
    fun homeAndTabs() {
        var opened = ""
        show { MainScreen(library, false, MainActions(openWallpaper = { opened = it.id })) }
        shot("01_home")
        compose.onAllNodesWithContentDescription("First Light").onFirst().performClick()
        assertEquals("peak", opened)
        compose.onNodeWithContentDescription("Categories").performClick()
        shot("03_categories")
        compose.onNodeWithText("Ocean").assertExists()
        compose.onNodeWithContentDescription("Favourites").performClick()
        shot("04_favourites")
        compose.onNodeWithContentDescription("Homeward").assertExists()
    }

    @Test
    fun homeFurtherDown() {
        show { MainScreen(library, false, MainActions()) }
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Space"))
        shot("02_home_scrolled")
    }

    @Test
    fun tabBarSelectionCanBeDragged() {
        show { MainScreen(library, false, MainActions()) }
        compose.onNodeWithContentDescription("Home").performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(width * 0.2f, 0f)) }
        }
        compose.mainClock.advanceTimeBy(300)
        shot("05_tab_dragging")
        compose.onNodeWithContentDescription("Home").performTouchInput { up() }
        settle()
        compose.onNodeWithContentDescription("Favourites").assertIsSelected()
    }

    @Test
    fun settings() {
        var state by mutableStateOf(library)
        show(GlassStyle(tint = 0f)) {
            MainScreen(state, true, MainActions(update = { state = state.copy(settings = it(state.settings)) }), SETTINGS)
        }
        shot("06_settings")
        compose.onNodeWithContentDescription("Glass").performTouchInput { click(Offset(width * 0.95f, centerY)) }
        assertTrue(state.settings.glassTint > 0.9f)
        compose.onNodeWithContentDescription("Glass").performTouchInput {
            down(center)
            moveBy(Offset(-width * 0.1f, 0f))
            moveBy(Offset(-width * 0.1f, 0f))
        }
        compose.mainClock.advanceTimeBy(400)
        shot("15_settings_slider_held")
        compose.onNodeWithContentDescription("Glass").performTouchInput { up() }
        compose.onNodeWithText("Haptics").performClick()
        assertTrue(!state.settings.haptics)
    }

    @Test
    fun emptyAndFailedStates() {
        var state by mutableStateOf(library.copy(favouriteIds = emptyList()))
        var retried = false
        show { MainScreen(state, false, MainActions(retry = { retried = true }), FAVOURITES) }
        shot("07_favourites_empty")
        state = LibraryState(CatalogState.Failed)
        settle()
        compose.onNodeWithText("Try again").performClick()
        assertTrue(retried)
    }

    @Test
    fun search() {
        show { SearchScreen(library, {}, {}) }
        shot("08_search")
        compose.onNodeWithContentDescription("Mountains, city, purple…").performTextReplacement("purple")
        shot("09_search_results")
        compose.onNodeWithContentDescription("Ultraviolet").assertExists()
        compose.onNodeWithContentDescription("Mountains, city, purple…").performTextReplacement("zebra")
        settle()
        compose.onNodeWithText("Nothing for “zebra”").assertExists()
    }

    @Test
    fun category() {
        show { CategoryScreen("Nature", library, {}, {}) }
        shot("10_category")
    }

    @Test
    fun detail() {
        val sail = demos.all.first { it.id == "sail" }
        var paywall = false
        val layers = runBlocking { demos.layers("sail") }
        val state = DetailState("sail", sail, layers, SceneSpec(sail.clock), favourite = true)
        show { DetailScreen(state, false, null, {}, {}, { paywall = true }, {}, { error("Pro must not apply") }, {}) }
        shot("11_detail_pro")
        compose.onNodeWithText("Unlock Pro").performClick()
        assertTrue(paywall)
    }

    @Test
    fun paywall() {
        show { PaywallScreen({}) }
        shot("12_paywall")
        compose.onNodeWithText("Unlock Pro").assertIsNotEnabled()
        compose.onNodeWithText("Restore purchase").assertIsNotEnabled()
    }

    @Test
    fun everyProPlanCanBeBought() {
        val bought = mutableListOf<ProPlan>()
        show { PaywallScreen({}, ProPlan.entries.associateWith { "Price" }, { bought += it }) }
        for (name in listOf("Monthly", "Lifetime", "Yearly")) {
            compose.onNodeWithText(name).performClick()
            compose.onNodeWithText("Unlock Pro").performClick()
        }
        assertEquals(listOf(ProPlan.MONTHLY, ProPlan.LIFETIME, ProPlan.YEARLY), bought)
    }

    @Test
    fun licences() {
        show { LicencesScreen {} }
        compose.onNodeWithText("Backdrop and Shapes", substring = true).assertExists()
        shot("13_licences")
    }

    @Test
    fun solidFallback() {
        show(GlassStyle(quality = GlassQuality.SOLID)) { MainScreen(library, false, MainActions()) }
        shot("14_home_solid")
    }
}
