package com.the1ux.wallzy

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.the1ux.wallzy.common.LocalLookImages
import com.the1ux.wallzy.common.LocalWallpaperImages
import com.the1ux.wallzy.domain.CatalogState
import com.the1ux.wallzy.engine.image.DemoWallpapers
import com.the1ux.wallzy.engine.image.FavouriteLooks
import com.the1ux.wallzy.engine.image.LayerStore
import com.the1ux.wallzy.glass.GlassStyle
import com.the1ux.wallzy.glass.LocalGlassStyle
import com.the1ux.wallzy.main.LibraryState
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Renders whole screens and saves each one to app/build/screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h891dp-xhdpi")
abstract class ScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    protected val demos by lazy { DemoWallpapers(RuntimeEnvironment.getApplication()) }
    protected val lookStore by lazy { FavouriteLooks(FakeLooks(), LayerStore(RuntimeEnvironment.getApplication()), demos) }
    protected val library by lazy { LibraryState(CatalogState.Ready(demos.all), listOf("wave", "pines", "sail")) }

    protected fun show(style: GlassStyle = GlassStyle(), content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalWallpaperImages provides demos, LocalLookImages provides lookStore, LocalGlassStyle provides style) { content() }
        }
        settle()
    }

    /** Pictures and clock faces load on background threads that Compose's idle check can't see. */
    protected fun settle() = repeat(12) {
        Thread.sleep(60)
        compose.waitForIdle()
    }

    protected fun shot(name: String) {
        settle()
        compose.onRoot().captureRoboImage("build/screens/$name.png", RoborazziOptions())
    }
}
