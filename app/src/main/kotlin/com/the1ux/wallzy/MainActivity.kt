package com.the1ux.wallzy

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.the1ux.wallzy.editor.EditorRoute
import com.the1ux.wallzy.editor.EditorViewModel
import com.the1ux.wallzy.home.HomeRoute
import com.the1ux.wallzy.ui.Palette
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        super.onCreate(savedInstanceState)
        setContent {
            val nav = rememberNavController()
            NavHost(nav, startDestination = "home", Modifier.fillMaxSize().background(Palette.Background)) {
                composable("home") {
                    HomeRoute(
                        onPhoto = { nav.navigate("editor?photo=${Uri.encode(it.toString())}") { launchSingleTop = true } },
                        onDemo = { nav.navigate("editor?demo=$it") { launchSingleTop = true } },
                    )
                }
                composable(
                    "editor?photo={photo}&demo={demo}",
                    arguments = listOf(EditorViewModel.ARG_PHOTO, EditorViewModel.ARG_DEMO).map {
                        navArgument(it) {
                            type = NavType.StringType
                            nullable = true
                        }
                    },
                ) {
                    EditorRoute(onBack = { nav.popBackStack("home", inclusive = false) })
                }
            }
        }
    }
}
