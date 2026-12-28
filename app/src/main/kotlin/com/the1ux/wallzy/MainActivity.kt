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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.the1ux.wallzy.common.LocalWallpaperImages
import com.the1ux.wallzy.common.WallpaperSetter
import com.the1ux.wallzy.common.wallpaperIsActive
import com.the1ux.wallzy.detail.DetailRoute
import com.the1ux.wallzy.detail.DetailViewModel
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
import com.the1ux.wallzy.paywall.PaywallScreen
import com.the1ux.wallzy.studio.StudioRoute
import com.the1ux.wallzy.studio.StudioViewModel
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var images: WallpaperImages

    override fun onCreate(savedInstanceState: Bundle?) {
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        super.onCreate(savedInstanceState)
        setContent {
            val library = hiltViewModel<LibraryViewModel>()
            val state by library.state.collectAsStateWithLifecycle()
            CompositionLocalProvider(
                LocalWallpaperImages provides images,
                LocalGlassStyle provides GlassStyle(state.settings.glassTint, state.settings.haptics),
            ) {
                WallzyNavigation(rememberNavController(), state, library)
            }
        }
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
        openPaywall = { go("paywall") },
        openLicences = { go("licences") },
        choosePhoto = { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
        chooseScreens = { WallpaperSetter.openPicker(context) },
        retry = library::retry,
        update = library::update,
    )

    NavHost(
        nav,
        startDestination = "main",
        Modifier.fillMaxSize().background(Palette.Background),
        enterTransition = { fadeIn() + scaleIn(initialScale = 0.94f) },
        exitTransition = { fadeOut() },
        popEnterTransition = { fadeIn() },
        popExitTransition = { fadeOut() + scaleOut(targetScale = 0.94f) },
    ) {
        composable("main") { MainScreen(state, wallpaperIsActive(), actions) }
        composable("category/{name}") {
            CategoryScreen(it.arguments?.getString("name").orEmpty(), state, actions.openWallpaper, back)
        }
        composable("search") { SearchScreen(state, actions.openWallpaper, back) }
        composable("licences") { LicencesScreen(back) }
        composable("paywall") { PaywallScreen(back) }
        composable("wallpaper/{${DetailViewModel.ARG_ID}}") {
            DetailRoute(back, { go("studio?wallpaper=${Uri.encode(it)}") }, actions.openPaywall)
        }
        composable(
            "studio?photo={photo}&wallpaper={wallpaper}&style={style}",
            arguments = listOf(StudioViewModel.ARG_PHOTO, StudioViewModel.ARG_WALLPAPER, StudioViewModel.ARG_STYLE).map {
                navArgument(it) {
                    type = NavType.StringType
                    nullable = true
                }
            },
        ) { StudioRoute(back, actions.openPaywall) }
    }
}
