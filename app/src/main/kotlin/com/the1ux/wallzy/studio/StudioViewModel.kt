package com.the1ux.wallzy.studio

import android.graphics.Bitmap
import androidx.annotation.StringRes
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.the1ux.wallzy.R
import com.the1ux.wallzy.common.ApplyResult
import com.the1ux.wallzy.common.ApplyWallpaper
import com.the1ux.wallzy.domain.CatalogState
import com.the1ux.wallzy.domain.Entitlements
import com.the1ux.wallzy.domain.PresetRepository
import com.the1ux.wallzy.domain.SceneSpec
import com.the1ux.wallzy.domain.SettingsRepository
import com.the1ux.wallzy.domain.WallpaperCatalog
import com.the1ux.wallzy.engine.change.WallpaperRotator.Companion.PHOTO_CLOCK_WIDTH
import com.the1ux.wallzy.engine.change.WallpaperRotator.Companion.PHOTO_STYLE
import com.the1ux.wallzy.engine.change.WallpaperRotator.Companion.TYPICAL_HEIGHT
import com.the1ux.wallzy.engine.change.WallpaperRotator.Companion.TYPICAL_WIDTH
import com.the1ux.wallzy.engine.image.FavouriteLooks
import com.the1ux.wallzy.engine.image.LayerBuilder
import com.the1ux.wallzy.engine.image.PhotoLoader
import com.the1ux.wallzy.engine.image.SegmentationResult
import com.the1ux.wallzy.engine.image.SubjectSegmenter
import com.the1ux.wallzy.engine.image.WallpaperImages
import com.the1ux.wallzy.engine.image.fitted
import com.the1ux.wallzy.engine.image.flatten
import com.the1ux.wallzy.engine.image.maskFromAlpha
import com.the1ux.wallzy.engine.mask.Mask
import com.the1ux.wallzy.engine.mask.MaskHistory
import com.the1ux.wallzy.engine.scene.ClockPlacement
import com.the1ux.wallzy.engine.scene.SceneLayers
import com.the1ux.wallzy.engine.scene.SceneTransform
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface StudioStage {
    /** Opening something that is already on the phone, which is too quick to be worth a message. */
    data object Opening : StudioStage

    data class Loading(@param:StringRes val message: Int) : StudioStage

    data class Failed(@param:StringRes val message: Int) : StudioStage

    data object Ready : StudioStage

    data object EditingMask : StudioStage
}

data class StudioState(
    val stage: StudioStage = StudioStage.Loading(R.string.loading_photo),
    val layers: SceneLayers? = null,
    val scene: SceneSpec = SceneSpec(),
    @param:StringRes val notice: Int? = null,
    val saving: Boolean = false,
    /** The catalogue wallpaper being customised, or null for a photo. */
    val wallpaperId: String? = null,
    /** Where a saved look keeps this exact cutout, when it is not the catalogue's own. */
    val layersId: String? = null,
    /** True for photos and repaired cutouts, whose layers must be stored to be kept. */
    val ownLayers: Boolean = false,
    /** A Pro wallpaper that has not been unlocked. */
    val isProWallpaper: Boolean = false,
)


@HiltViewModel
class StudioViewModel @Inject constructor(
    private val args: SavedStateHandle,
    private val photos: PhotoLoader,
    private val catalog: WallpaperCatalog,
    private val images: WallpaperImages,
    private val segmenter: SubjectSegmenter,
    private val applyWallpaper: ApplyWallpaper,
    private val presetStore: PresetRepository,
    private val looks: FavouriteLooks,
    private val settings: SettingsRepository,
    entitlements: Entitlements,
) : ViewModel() {
    private val _state = MutableStateFlow(
        if (args.get<String>(ARG_PHOTO) != null) StudioState(ownLayers = true)
        else StudioState(StudioStage.Opening, wallpaperId = args[ARG_WALLPAPER]),
    )
    val state = _state.asStateFlow()

    private val _events = Channel<ApplyResult>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    val presets = presetStore.presets.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val isPro = entitlements.isPro.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** The favourite that looks exactly like what is on screen, if there is one. */
    private val saved = combine(_state, looks.looks) { now, all ->
        all.find {
            it.scene == now.scene && it.wallpaperId == now.wallpaperId && it.layersId == now.layersId &&
                (now.layersId != null || !now.ownLayers)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val isFavourite = saved.map { it != null }.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    private var savingLook = false

    private var mask: Mask? = null

    /** The upright photo. Only read while the stage is past loading. */
    var source: Bitmap? = null
        private set

    /** Non-null only while the mask is being edited. */
    var history: MaskHistory? = null
        private set

    init {
        viewModelScope.launch {
            try {
                val defaults = settings.settings.first()
                updateScene {
                    val clock = it.clock.copy(
                        styleId = args[ARG_STYLE] ?: PHOTO_STYLE,
                        width = PHOTO_CLOCK_WIDTH,
                        visibility = defaults.clockVisibility,
                    )
                    it.copy(clock = clock, tilt = it.tilt.copy(enabled = defaults.tilt))
                }
                val wallpaper = args.get<String>(ARG_WALLPAPER)
                val look = args.get<String>(ARG_LOOK)?.toLongOrNull()
                when {
                    look != null -> loadLook(look)
                    wallpaper != null -> loadWallpaper(wallpaper)
                    else -> loadPhoto(checkNotNull(args[ARG_PHOTO]))
                }
            } catch (_: IOException) {
                fail(if (args.get<String>(ARG_PHOTO) != null) R.string.error_photo else R.string.error_wallpaper)
            } catch (_: OutOfMemoryError) {
                fail(R.string.error_memory)
            }
        }
    }

    private suspend fun loadWallpaper(id: String) {
        val wallpaper = find(id) ?: return fail(R.string.error_wallpaper)
        val layers = images.layers(id)
        _state.update {
            it.copy(
                layers = layers,
                scene = it.scene.copy(clock = wallpaper.clock.copy(
                    styleId = args[ARG_STYLE] ?: wallpaper.clockStyle, visibility = it.scene.clock.visibility,
                )),
                isProWallpaper = wallpaper.isPro,
            )
        }
        finishOpening(layers)
    }

    private suspend fun loadLook(id: Long) {
        val look = looks.looks.first().find { it.id == id } ?: return fail(R.string.error_wallpaper)
        val layers = looks.layers(look)
        val isPro = look.wallpaperId?.let { find(it) }?.isPro == true
        _state.update {
            it.copy(
                layers = layers, scene = look.scene, isProWallpaper = isPro,
                wallpaperId = look.wallpaperId, layersId = look.layersId, ownLayers = look.layersId != null,
            )
        }
        finishOpening(layers)
    }

    private suspend fun find(wallpaperId: String) =
        (catalog.state.first { it != CatalogState.Loading } as? CatalogState.Ready)?.wallpapers?.find { it.id == wallpaperId }

    /** The wallpaper is on screen by now; this prepares what editing its cutout needs. */
    private suspend fun finishOpening(layers: SceneLayers) {
        withContext(Dispatchers.Default) {
            source = layers.flatten()
            val (w, h) = maskSize(layers.background)
            mask = layers.subject?.let { maskFromAlpha(it, w, h) }
        }
        _state.update { it.copy(stage = StudioStage.Ready) }
    }

    private suspend fun loadPhoto(uri: String) {
        val photo = photos.load(uri.toUri())
        source = photo
        loading(R.string.loading_subject)
        when (val result = segmenter.segment(photo) { loading(R.string.loading_model) }) {
            is SegmentationResult.Found -> useMask(result.mask, placeClock = true)
            SegmentationResult.NoSubject -> showFlat(photo, R.string.notice_no_subject)
            SegmentationResult.Unavailable -> showFlat(photo, R.string.notice_unavailable)
        }
    }

    private fun showFlat(photo: Bitmap, @StringRes notice: Int?) {
        mask = null
        _state.update {
            it.copy(
                stage = StudioStage.Ready, layers = SceneLayers(photo, null), notice = notice,
                layersId = null, ownLayers = true,
            )
        }
    }

    private suspend fun useMask(newMask: Mask, placeClock: Boolean) {
        val photo = checkNotNull(source)
        loading(R.string.loading_layers)
        val layers = withContext(Dispatchers.Default) { LayerBuilder.build(photo, newMask) }
        mask = newMask
        _state.update {
            val clock = if (placeClock) {
                // The exact screen is not known yet; a tall phone is close enough for a suggestion.
                val transform = SceneTransform(photo.width, photo.height, TYPICAL_WIDTH, TYPICAL_HEIGHT)
                it.scene.clock.copy(
                    centerY = ClockPlacement.suggestCenterY(newMask, transform, it.scene.clock.width),
                )
            } else {
                it.scene.clock
            }
            it.copy(
                stage = StudioStage.Ready,
                layers = layers,
                notice = null,
                layersId = null,
                ownLayers = true,
                scene = it.scene.copy(clock = clock, depth = true),
            )
        }
    }

    fun updateScene(change: (SceneSpec) -> SceneSpec) = _state.update { it.copy(scene = change(it.scene)) }

    fun startMaskEditing() {
        val photo = source ?: return
        if (_state.value.stage != StudioStage.Ready || _state.value.saving) return
        val (w, h) = maskSize(photo)
        history = MaskHistory(mask?.copy() ?: Mask(w, h))
        _state.update { it.copy(stage = StudioStage.EditingMask) }
    }

    fun cancelMaskEditing() {
        history = null
        _state.update { it.copy(stage = StudioStage.Ready) }
    }

    fun finishMaskEditing() {
        val session = history ?: return
        history = null
        if (!session.canUndo) return cancelMaskEditing()
        val edited = session.current
        val previous = _state.value
        val firstSubject = previous.layers?.subject == null
        if (edited.coverage() < EMPTY_COVERAGE) {
            showFlat(checkNotNull(source), null)
            return
        }
        loading(R.string.loading_layers)
        viewModelScope.launch {
            try {
                useMask(edited, placeClock = firstSubject)
            } catch (_: OutOfMemoryError) {
                _state.value = previous.copy(stage = StudioStage.Ready, notice = R.string.error_memory)
            }
        }
    }

    fun save(chooseScreens: Boolean) {
        val current = _state.value
        val layers = current.layers ?: return
        if (current.saving) return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            val result = applyWallpaper(layers, current.scene, chooseScreens)
            _state.update { it.copy(saving = false) }
            _events.send(result)
        }
    }

    /** Keeps the wallpaper together with its clock, or lets go of it again. */
    fun toggleFavourite() {
        val current = _state.value
        val layers = current.layers ?: return
        if (savingLook) return
        savingLook = true
        viewModelScope.launch {
            try {
                val existing = saved.value
                if (existing != null) {
                    looks.remove(existing)
                    _state.update { if (it.layersId == existing.layersId) it.copy(layersId = null) else it }
                } else {
                    val id = looks.add(current.wallpaperId, layers.takeIf { current.ownLayers }, current.scene)
                    val layersId = looks.looks.first().find { it.id == id }?.layersId
                    _state.update { if (it.layers === layers) it.copy(layersId = layersId) else it }
                }
            } catch (_: IOException) {
                _events.send(ApplyResult.Failed)
            } finally {
                savingLook = false
            }
        }
    }

    fun savePreset(name: String) {
        viewModelScope.launch { presetStore.save(name, _state.value.scene.clock) }
    }

    fun deletePreset(id: Long) {
        viewModelScope.launch { presetStore.delete(id) }
    }

    private fun loading(@StringRes message: Int) = _state.update { it.copy(stage = StudioStage.Loading(message)) }

    private fun fail(@StringRes message: Int) = _state.update { it.copy(stage = StudioStage.Failed(message)) }

    private fun maskSize(photo: Bitmap) = fitted(photo.width, photo.height, LayerBuilder.MASK_LONG_SIDE)

    companion object {
        const val ARG_PHOTO = "photo"
        const val ARG_WALLPAPER = "wallpaper"
        const val ARG_STYLE = "style"
        const val ARG_LOOK = "look"
        val ARGS = listOf(ARG_PHOTO, ARG_WALLPAPER, ARG_STYLE, ARG_LOOK)
        private const val EMPTY_COVERAGE = 0.0005f
    }
}
