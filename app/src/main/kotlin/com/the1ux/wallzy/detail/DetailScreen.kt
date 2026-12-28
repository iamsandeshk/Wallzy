package com.the1ux.wallzy.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.the1ux.wallzy.R
import com.the1ux.wallzy.common.ApplyResult
import com.the1ux.wallzy.common.ApplyWallpaper
import com.the1ux.wallzy.common.LocalPageSettled
import com.the1ux.wallzy.common.LocalWallpaperImages
import com.the1ux.wallzy.common.Notice
import com.the1ux.wallzy.common.ProBadge
import com.the1ux.wallzy.common.ScenePreview
import com.the1ux.wallzy.common.WallpaperThumb
import com.the1ux.wallzy.common.applyMessages
import com.the1ux.wallzy.common.wallpaperIsActive
import com.the1ux.wallzy.domain.CatalogState
import com.the1ux.wallzy.domain.Entitlements
import com.the1ux.wallzy.domain.FavouritesRepository
import com.the1ux.wallzy.domain.SceneSpec
import com.the1ux.wallzy.domain.SettingsRepository
import com.the1ux.wallzy.domain.TiltSpec
import com.the1ux.wallzy.domain.Wallpaper
import com.the1ux.wallzy.domain.WallpaperCatalog
import com.the1ux.wallzy.engine.image.WallpaperImages
import com.the1ux.wallzy.engine.scene.SceneLayers
import com.the1ux.wallzy.glass.GlassButton
import com.the1ux.wallzy.glass.GlassIconButton
import com.the1ux.wallzy.glass.GlassScaffold
import com.the1ux.wallzy.glass.GlassToast
import com.the1ux.wallzy.glass.Label
import com.the1ux.wallzy.glass.Lucide
import com.the1ux.wallzy.glass.OnGlass
import com.the1ux.wallzy.glass.Palette
import com.the1ux.wallzy.glass.Type
import com.the1ux.wallzy.glass.glass
import com.the1ux.wallzy.main.BackButton
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DetailState(
    val id: String,
    val wallpaper: Wallpaper? = null,
    val layers: SceneLayers? = null,
    val scene: SceneSpec = SceneSpec(),
    val failed: Boolean = false,
    val saving: Boolean = false,
    val favourite: Boolean = false,
    val isPro: Boolean = false,
) {
    val locked: Boolean get() = wallpaper?.isPro == true && !isPro
}

@HiltViewModel
class DetailViewModel @Inject constructor(
    args: SavedStateHandle,
    private val catalog: WallpaperCatalog,
    private val images: WallpaperImages,
    private val favourites: FavouritesRepository,
    private val settings: SettingsRepository,
    private val applyWallpaper: ApplyWallpaper,
    entitlements: Entitlements,
) : ViewModel() {
    private val id: String = checkNotNull(args[ARG_ID])
    private val loaded = MutableStateFlow(DetailState(id))
    val state = combine(loaded, favourites.ids, entitlements.isPro) { state, ids, isPro ->
        state.copy(favourite = id in ids, isPro = isPro)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DetailState(id))

    private val _results = Channel<ApplyResult>(Channel.BUFFERED)
    val results = _results.receiveAsFlow()

    init {
        load()
    }

    fun load() {
        loaded.update { it.copy(failed = false) }
        viewModelScope.launch {
            val list = (catalog.state.first { it != CatalogState.Loading } as? CatalogState.Ready)?.wallpapers
            val wallpaper = list?.find { it.id == id }
            val defaults = settings.settings.first()
            val layers = try {
                wallpaper?.let {
                    val clock = it.clock.copy(visibility = defaults.clockVisibility)
                    loaded.update { state ->
                        state.copy(wallpaper = it, scene = SceneSpec(clock, TiltSpec(enabled = defaults.tilt)))
                    }
                    images.layers(id)
                }
            } catch (_: IOException) {
                null
            }
            loaded.update { it.copy(layers = layers, failed = layers == null) }
        }
    }

    fun toggleFavourite() {
        viewModelScope.launch { favourites.toggle(id) }
    }

    fun apply(chooseScreens: Boolean) {
        val current = state.value
        val layers = current.layers ?: return
        if (current.saving || current.locked) return
        loaded.update { it.copy(saving = true) }
        viewModelScope.launch {
            val result = applyWallpaper(layers, current.scene, chooseScreens)
            loaded.update { it.copy(saving = false) }
            _results.send(result)
        }
    }

    companion object {
        const val ARG_ID = "id"
    }
}

@Composable
fun DetailRoute(
    onBack: () -> Unit,
    onCustomise: (String) -> Unit,
    onPaywall: () -> Unit,
    viewModel: DetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val message by applyMessages(viewModel.results)
    DetailScreen(
        state, wallpaperIsActive(), message, onBack, { onCustomise(state.id) }, onPaywall,
        viewModel::toggleFavourite, viewModel::apply, viewModel::load,
    )
}

@Composable
fun DetailScreen(
    state: DetailState,
    isActive: Boolean,
    message: Int?,
    onBack: () -> Unit,
    onCustomise: () -> Unit,
    onPaywall: () -> Unit,
    onFavourite: () -> Unit,
    onApply: (chooseScreens: Boolean) -> Unit,
    onRetry: () -> Unit,
) {
    GlassScaffold(
        content = {
            if (state.failed) {
                Notice(
                    Lucide.CircleAlert, stringResource(R.string.error_wallpaper), stringResource(R.string.error_catalog),
                    Modifier.align(Alignment.Center), stringResource(R.string.try_again), onRetry,
                )
            } else {
                // The small version stands in until the full one is ready and the page has stopped moving.
                val small = LocalWallpaperImages.current.cachedThumbnail(state.id)
                val layers = if (LocalPageSettled.current) state.layers ?: small else small ?: state.layers
                if (layers == null || state.wallpaper == null) {
                    WallpaperThumb(state.id, Modifier.fillMaxSize())
                } else {
                    ScenePreview(layers, state.scene, Modifier.fillMaxSize())
                }
            }
        },
        controls = {
            BackButton(onBack)
            val wallpaper = state.wallpaper
            if (wallpaper != null && !state.failed) {
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(12.dp)
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                        .glass(RoundedCornerShape(36.dp), refraction = 24.dp)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    OnGlass {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).padding(start = 6.dp)) {
                                Label(wallpaper.name, Modifier.semantics { heading() }, Type.Title)
                                Label(wallpaper.category, color = Palette.SecondaryText)
                            }
                            if (wallpaper.isPro) ProBadge()
                            GlassIconButton(
                                Lucide.Heart,
                                stringResource(if (state.favourite) R.string.favourite_remove else R.string.favourite_add),
                                onFavourite,
                                tint = if (state.favourite) Palette.Danger else Palette.Text,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GlassButton(stringResource(R.string.customise), onCustomise, Modifier.weight(1f))
                            GlassButton(
                                stringResource(
                                    when {
                                        state.saving -> R.string.saving
                                        state.locked -> R.string.unlock_pro
                                        else -> R.string.set_wallpaper
                                    },
                                ),
                                { if (state.locked) onPaywall() else onApply(!isActive) },
                                Modifier.weight(1f),
                                color = Palette.Accent,
                                enabled = !state.saving && (state.locked || state.layers != null),
                            )
                        }
                    }
                }
            }
            GlassToast(
                message?.let { stringResource(it) },
                Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 80.dp),
            )
        },
    )
}
