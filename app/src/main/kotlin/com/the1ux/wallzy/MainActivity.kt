package com.the1ux.wallzy

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigationevent.NavigationEvent
import com.the1ux.wallzy.auto.AutoChangeRoute
import com.the1ux.wallzy.common.Hero
import com.the1ux.wallzy.common.LocalHero
import com.the1ux.wallzy.common.LocalLookImages
import com.the1ux.wallzy.common.LocalWallpaperImages
import com.the1ux.wallzy.common.Page
import com.the1ux.wallzy.common.PageMotion
import com.the1ux.wallzy.common.PageTransitions
import com.the1ux.wallzy.common.WallpaperSetter
import com.the1ux.wallzy.common.releaseClocks
import com.the1ux.wallzy.common.wallpaperIsActive
import com.the1ux.wallzy.detail.DetailRoute
import com.the1ux.wallzy.detail.DetailViewModel
import com.the1ux.wallzy.engine.image.LookImages
import com.the1ux.wallzy.engine.image.WallpaperImages
import com.the1ux.wallzy.glass.GlassStyle
import com.the1ux.wallzy.glass.LocalGlassStyle
import com.the1ux.wallzy.glass.Palette
import com.the1ux.wallzy.main.CategoryScreen
import com.the1ux.wallzy.main.LibraryState
import com.the1ux.wallzy.main.LibraryViewModel
import com.the1ux.wallzy.main.LicencesScreen
import com.the1ux.wallzy.main.MainActions
import com.the1ux.wallzy.main.MainScreen
import com.the1ux.wallzy.main.SearchScreen
import com.the1ux.wallzy.main.SettingsScreen
import com.the1ux.wallzy.paywall.PaywallScreen
import com.the1ux.wallzy.studio.StudioRoute
import com.the1ux.wallzy.studio.StudioViewModel
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var images: WallpaperImages

    @Inject lateinit var looks: LookImages

    override fun onCreate(savedInstanceState: Bundle?) {
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        super.onCreate(savedInstanceState)
        setContent {
            val library = hiltViewModel<LibraryViewModel>()
            val state by library.state.collectAsStateWithLifecycle()
            CompositionLocalProvider(
                LocalWallpaperImages provides images,
                LocalLookImages provides looks,
                LocalHero provides remember { Hero() },
                LocalGlassStyle provides GlassStyle(state.settings.glassTint, state.settings.haptics),
            ) {
                WallzyNavigation(rememberNavController(), state, library)
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN) releaseClocks()
    }
}

@Composable
private fun WallzyNavigation(nav: NavHostController, state: LibraryState, library: LibraryViewModel) {
    val context = LocalContext.current
    val back: () -> Unit = { nav.navigateUp() }
    fun go(route: String) = nav.navigate(route) { launchSingleTop = true }

    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) go("studio?photo=${Uri.encode(uri.toString())}")
    }
    val actions = MainActions(
        openWallpaper = { go("wallpaper/${Uri.encode(it.id)}") },
        openCategory = { go("category/${Uri.encode(it)}") },
        openStyle = { style ->
            val wallpaper = state.wallpapers.firstOrNull { !it.isPro }
            if (wallpaper != null) go("studio?wallpaper=${Uri.encode(wallpaper.id)}&style=${Uri.encode(style)}")
        },
        openSearch = { go("search") },
        openLook = { go("studio?look=${it.id}") },
        openSettings = { go("settings") },
        openAutoChange = { go("auto") },
        openPaywall = { go("paywall") },
        openLicences = { go("licences") },
        choosePhoto = { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
        chooseScreens = { WallpaperSetter.openPicker(context) },
        retry = library::retry,
        update = library::update,
    )

    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    val pages = remember(direction) { PageTransitions(direction) }
    // Android lets you swipe back from either edge; the page follows the finger.
    fun held(edge: Int) = PageTransitions(if (edge == NavigationEvent.EDGE_RIGHT) -1 else 1, PageTransitions.HeldEasing)

    NavHost(
        nav,
        startDestination = "main",
        Modifier.fillMaxSize().background(Palette.Background),
        enterTransition = { pages.arrive(motion(targetState, initialState)) },
        exitTransition = { pages.recede(motion(targetState, initialState)) },
        popEnterTransition = { pages.reveal(motion(initialState, targetState)) },
        popExitTransition = { pages.leave(motion(initialState, targetState)) },
        predictivePopEnterTransition = { edge -> held(edge).reveal(motion(initialState, targetState).whenHeld()) },
        predictivePopExitTransition = { edge -> held(edge).leave(motion(initialState, targetState).whenHeld()) },
    ) {
        fun page(route: String, zoom: Boolean = false, content: @Composable (NavBackStackEntry) -> Unit) = composable(
            route,
            arguments = StudioViewModel.ARGS.filter { "{$it}" in route }.map {
                navArgument(it) {
                    type = NavType.StringType
                    nullable = true
                }
            },
        ) { entry -> Page(zoom, { nav.previousBackStackEntry?.id == entry.id }) { content(entry) } }

        page("main") { MainScreen(state, actions) }
        page("category/{name}") {
            CategoryScreen(it.arguments?.getString("name").orEmpty(), state, actions.openWallpaper, back)
        }
        page("search") { SearchScreen(state, actions.openWallpaper, back) }
        page("licences") { LicencesScreen(back) }
        page("settings") { SettingsScreen(state, wallpaperIsActive(), actions, back) }
        page("auto") { AutoChangeRoute(back) }
        page(PAYWALL) { PaywallScreen(back) }
        page("$WALLPAPER/{${DetailViewModel.ARG_ID}}", zoom = true) {
            DetailRoute(back, { go("studio?wallpaper=${Uri.encode(it)}") }, actions.openPaywall)
        }
        page(StudioViewModel.ARGS.joinToString("&", "studio?") { "$it={$it}" }) { StudioRoute(back, actions.openPaywall) }
    }
}

private const val WALLPAPER = "wallpaper"
private const val PAYWALL = "paywall"

/** How [top] moves when it opens over, or closes to reveal, [below]. */
private fun motion(top: NavBackStackEntry, below: NavBackStackEntry): PageMotion {
    val route = top.destination.route.orEmpty()
    return when {
        route == PAYWALL -> PageMotion.RISE
        route.startsWith(WALLPAPER) -> PageMotion.ZOOM
        below.destination.route.orEmpty().startsWith(WALLPAPER) -> PageMotion.BLEND
        else -> PageMotion.SLIDE
    }
}

/** A blend has nothing to hold on to, so under a finger the page slides instead. */
private fun PageMotion.whenHeld() = if (this == PageMotion.BLEND) PageMotion.SLIDE else this
