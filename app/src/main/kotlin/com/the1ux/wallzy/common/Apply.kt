package com.the1ux.wallzy.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.the1ux.wallzy.R
import com.the1ux.wallzy.domain.AppliedWallpaper
import com.the1ux.wallzy.domain.SceneSpec
import com.the1ux.wallzy.domain.WallpaperRepository
import com.the1ux.wallzy.engine.image.LayerStore
import com.the1ux.wallzy.engine.scene.SceneLayers
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow

sealed interface ApplyResult {
    /** Stored and ready for the live wallpaper service. */
    data class Saved(val chooseScreens: Boolean) : ApplyResult

    data object Failed : ApplyResult
}

class ApplyWallpaper @Inject constructor(
    private val store: LayerStore,
    private val repository: WallpaperRepository,
) {
    suspend operator fun invoke(layers: SceneLayers, scene: SceneSpec, chooseScreens: Boolean): ApplyResult = try {
        val id = store.save(layers)
        repository.setApplied(AppliedWallpaper(id, layers.subject != null, scene))
        store.deleteAllExcept(id)
        ApplyResult.Saved(chooseScreens)
    } catch (_: IOException) {
        ApplyResult.Failed
    }
}

/** Opens Android's picker when needed, and returns the message to show, if any. */
@Composable
fun applyMessages(results: Flow<ApplyResult>): State<Int?> {
    val context = LocalContext.current
    val message = remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(results) {
        results.collect { result ->
            message.value = when (result) {
                ApplyResult.Failed -> R.string.save_failed
                is ApplyResult.Saved -> when {
                    !result.chooseScreens -> R.string.wallpaper_updated
                    WallpaperSetter.openPicker(context) -> null
                    else -> R.string.picker_missing
                }
            }
        }
    }
    LaunchedEffect(message.value) {
        if (message.value != null) {
            delay(3500)
            message.value = null
        }
    }
    return message
}

/** Whether Wallzy is already the live wallpaper. Rechecked on return from Android's picker. */
@Composable
fun wallpaperIsActive(): Boolean {
    val context = LocalContext.current
    var active by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        active = WallpaperSetter.isActive(context)
        onPauseOrDispose { }
    }
    return active
}
