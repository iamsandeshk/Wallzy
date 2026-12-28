package com.the1ux.wallzy.main

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.the1ux.wallzy.R
import com.the1ux.wallzy.common.Notice
import com.the1ux.wallzy.common.screenPadding
import com.the1ux.wallzy.common.tabTransition
import com.the1ux.wallzy.domain.AppSettings
import com.the1ux.wallzy.domain.CatalogState
import com.the1ux.wallzy.domain.FavouriteLook
import com.the1ux.wallzy.domain.Wallpaper
import com.the1ux.wallzy.glass.GlassIconButton
import com.the1ux.wallzy.glass.GlassScaffold
import com.the1ux.wallzy.glass.GlassTab
import com.the1ux.wallzy.glass.GlassTabBar
import com.the1ux.wallzy.glass.Lucide
import com.the1ux.wallzy.glass.TabBarHeight

/** Everything the main tabs can ask the app to do. */
data class MainActions(
    val openWallpaper: (Wallpaper) -> Unit = {},
    val openCategory: (String) -> Unit = {},
    val openLook: (FavouriteLook) -> Unit = {},
    val openAutoChange: () -> Unit = {},
    val openSettings: () -> Unit = {},
    val openStyle: (styleId: String) -> Unit = {},
    val openSearch: () -> Unit = {},
    val openPaywall: () -> Unit = {},
    val openLicences: () -> Unit = {},
    val choosePhoto: () -> Unit = {},
    val chooseScreens: () -> Unit = {},
    val retry: () -> Unit = {},
    val update: ((AppSettings) -> AppSettings) -> Unit = {},
)

@Composable
fun MainScreen(state: LibraryState, actions: MainActions, initialTab: Int = 0) {
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }
    val saved = rememberSaveableStateHolder()
    GlassScaffold(
        content = {
            AnimatedContent(tab, transitionSpec = { tabTransition(targetState > initialState).let { (enter, exit) -> enter togetherWith exit } }, label = "tab") { shown ->
                saved.SaveableStateProvider(shown) {
                    val padding = screenPadding(bottom = 100.dp)
                    if (state.catalog == CatalogState.Failed) {
                        Notice(
                            Lucide.CircleAlert,
                            stringResource(R.string.error_catalog_title),
                            stringResource(R.string.error_catalog),
                            Modifier.fillMaxSize().padding(padding),
                            stringResource(R.string.try_again),
                            actions.retry,
                        )
                    } else {
                        when (shown) {
                            HOME -> HomeTab(state, actions, padding)
                            CATEGORIES -> CategoriesTab(state, actions, padding)
                            else -> FavouritesTab(state, actions, padding) { tab = HOME }
                        }
                    }
                }
            }
        },
        controls = {
            AnimatedVisibility(
                tab == HOME,
                Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .padding(top = 14.dp, end = 20.dp),
                enter = fadeIn() + scaleIn(initialScale = 0.8f),
                exit = fadeOut() + scaleOut(targetScale = 0.8f),
            ) {
                GlassIconButton(Lucide.Settings, stringResource(R.string.tab_settings), actions.openSettings, size = 44.dp)
            }
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .widthIn(max = 520.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassTabBar(
                    listOf(
                        GlassTab(Lucide.House, stringResource(R.string.tab_home)),
                        GlassTab(Lucide.LayoutGrid, stringResource(R.string.tab_categories)),
                        GlassTab(Lucide.Heart, stringResource(R.string.tab_favourites)),
                    ),
                    tab,
                    { tab = it },
                    Modifier.weight(1f),
                )
                GlassIconButton(Lucide.Search, stringResource(R.string.search), actions.openSearch, size = TabBarHeight)
            }
        },
    )
}

const val HOME = 0
const val CATEGORIES = 1
const val FAVOURITES = 2
