package com.the1ux.wallzy

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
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
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.the1ux.wallzy.auto.AutoChangeActions
import com.the1ux.wallzy.auto.AutoChangeScreen
import com.the1ux.wallzy.auto.AutoChangeState
import com.the1ux.wallzy.auto.FolderInfo
import com.the1ux.wallzy.domain.ClockVisibility
import com.the1ux.wallzy.domain.AutoChange
import com.the1ux.wallzy.domain.AutoChangeStatus
import com.the1ux.wallzy.domain.FavouriteLook
import java.time.DayOfWeek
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
import com.the1ux.wallzy.main.SettingsScreen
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
        show { MainScreen(library, MainActions(openWallpaper = { opened = it.id })) }
        shot("01_home")
        compose.onNodeWithContentDescription("Settings").assertExists()
        compose.onAllNodesWithContentDescription("Event Horizon").onFirst().performClick()
        assertEquals("event-horizon", opened)
        compose.onNodeWithContentDescription("Categories").performClick()
        shot("03_categories")
        compose.onNodeWithContentDescription("Settings").assertExists()
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Ocean"))
        compose.onNodeWithContentDescription("Favourites").performClick()
        shot("04_favourites")
        compose.onNodeWithContentDescription("Homeward").assertExists()
    }

    @Test
    fun homeFurtherDown() {
        show { MainScreen(library, MainActions()) }
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Space"))
        shot("02_home_scrolled")
        // The title stays as a pill, and tapping it goes back up.
        compose.onNodeWithText("Wallzy").performTouchInput { click(Offset(20f, centerY)) }
        shot("20_home_back_up")
        compose.onNodeWithText("Choose a photo").assertExists()
    }

    @Test
    fun switchesAndChoicesCanBeDragged() {
        var state by mutableStateOf(library)
        show { SettingsScreen(state, true, MainActions(update = { state = state.copy(settings = it(state.settings)) }), {}) }
        val haptics = compose.onNodeWithText("Haptics")
        val end = 30f
        haptics.performTouchInput {
            down(Offset(width - end, centerY))
            repeat(8) { moveBy(Offset(-9f, 0f)) }
        }
        compose.mainClock.advanceTimeBy(300)
        shot("16_switch_held")
        assertTrue("changes only on release", state.settings.haptics)
        haptics.performTouchInput { up() }
        settle()
        assertTrue(!state.settings.haptics)

        compose.onNodeWithText("Home").performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(width * 0.4f, 0f)) }
        }
        compose.mainClock.advanceTimeBy(300)
        shot("17_choice_held")
        compose.onNodeWithText("Home").performTouchInput { up() }
        shot("18_choice_released")
        assertEquals(ClockVisibility.HIDDEN, state.settings.clockVisibility)
        compose.onNodeWithText("Lock").performClick()
        settle()
        assertEquals(ClockVisibility.LOCK, state.settings.clockVisibility)
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Licences"))
        shot("19_settings_scrolled")
    }

    @Test
    fun tabBarSelectionCanBeDragged() {
        show { MainScreen(library, MainActions()) }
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
            SettingsScreen(state, true, MainActions(update = { state = state.copy(settings = it(state.settings)) }), {})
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
        show { MainScreen(state, MainActions(retry = { retried = true }), FAVOURITES) }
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
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasContentDescription("Ultraviolet"))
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
        show(GlassStyle(quality = GlassQuality.SOLID)) { MainScreen(library, MainActions()) }
        shot("14_home_solid")
    }

    @Test
    fun favouriteLooks() {
        val looks = listOf(
            FavouriteLook(2, "wave", null, true, SceneSpec(ClockSpec(styleId = "duo", centerY = 0.3f))),
            FavouriteLook(1, "pines", null, true, SceneSpec(ClockSpec(styleId = "cracked", width = 0.88f))),
        )
        var opened: FavouriteLook? = null
        show { MainScreen(library.copy(looks = looks), MainActions(openLook = { opened = it }), FAVOURITES) }
        shot("16_favourite_looks")
        compose.onAllNodesWithContentDescription("with your clock", substring = true).onFirst().performClick()
        assertEquals(looks[0], opened)
    }

    @Test
    fun automaticChange() {
        var state by mutableStateOf(
            AutoChangeState(AutoChange(enabled = true), AutoChangeStatus(lastMillis = System.currentTimeMillis()), favourites = 5),
        )
        show {
            AutoChangeScreen(state, false, null, AutoChangeActions(update = { state = state.copy(config = it(state.config)) }))
        }
        compose.onNodeWithText("Every 3 days").performClick()
        assertEquals(3, state.config.days)
        compose.onNodeWithText("Time").performClick()
        shot("17_auto_change")
        compose.onNodeWithContentDescription("Hour").performTouchInput { swipeUp(centerY, centerY - 80.dp.toPx(), 600) }
        settle()
        assertTrue(state.config.minuteOfDay > 8 * 60)

        compose.onNodeWithText("Weekdays").performClick()
        compose.onNodeWithContentDescription("Monday").performClick()
        assertEquals(setOf(DayOfWeek.MONDAY), state.config.weekdays)
        compose.onNodeWithContentDescription("Friday").performClick()
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), state.config.weekdays)
        compose.onNodeWithText("Folder").performClick()
        state = state.copy(folder = FolderInfo("Wallpapers", 24))
        shot("18_auto_change_folder")
        compose.onNodeWithText("24 pictures").assertExists()
    }
}
