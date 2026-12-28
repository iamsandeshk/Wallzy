package com.the1ux.wallzy.editor

import android.graphics.Bitmap
import androidx.annotation.StringRes
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.the1ux.wallzy.R
import com.the1ux.wallzy.domain.AppliedWallpaper
import com.the1ux.wallzy.domain.SceneSpec
import com.the1ux.wallzy.domain.WallpaperRepository
import com.the1ux.wallzy.engine.image.DemoWallpapers
import com.the1ux.wallzy.engine.image.LayerBuilder
import com.the1ux.wallzy.engine.image.LayerStore
import com.the1ux.wallzy.engine.image.PhotoLoader
import com.the1ux.wallzy.engine.image.SegmentationResult
import com.the1ux.wallzy.engine.image.SubjectSegmenter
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
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface EditorStage {
    data class Loading(@param:StringRes val message: Int) : EditorStage

    data class Failed(@param:StringRes val message: Int) : EditorStage

    data object Ready : EditorStage

    data object EditingMask : EditorStage
}

data class EditorState(
    val stage: EditorStage = EditorStage.Loading(R.string.loading_photo),
    val layers: SceneLayers? = null,
    val scene: SceneSpec = SceneSpec(),
    @param:StringRes val notice: Int? = null,
    val saving: Boolean = false,
)

sealed interface EditorEvent {
    /** The wallpaper is stored and ready for the live wallpaper service. */
    data class Saved(val chooseScreens: Boolean) : EditorEvent

    data object SaveFailed : EditorEvent
}

@HiltViewModel
class EditorViewModel @Inject constructor(
    private val args: SavedStateHandle,
    private val photos: PhotoLoader,
    private val demos: DemoWallpapers,
    private val segmenter: SubjectSegmenter,
    private val store: LayerStore,
    private val repository: WallpaperRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(EditorState())
    val state = _state.asStateFlow()

    private val _events = Channel<EditorEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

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
                val demo = args.get<String>(ARG_DEMO)
                if (demo != null) loadDemo(demo) else loadPhoto(checkNotNull(args[ARG_PHOTO]))
            } catch (_: IOException) {
                fail(R.string.error_photo)
            } catch (_: OutOfMemoryError) {
                fail(R.string.error_memory)
            }
        }
    }

    private suspend fun loadDemo(id: String) {
        val demo = demos.find(id) ?: return fail(R.string.error_photo)
        val layers = demos.layers(id)
        withContext(Dispatchers.Default) {
            source = layers.flatten()
            val (w, h) = maskSize(layers.background)
            mask = maskFromAlpha(checkNotNull(layers.subject), w, h)
        }
        _state.update {
            it.copy(
                stage = EditorStage.Ready,
                layers = layers,
                scene = it.scene.copy(clock = it.scene.clock.copy(centerY = demo.clockCenterY)),
            )
        }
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
        _state.update { it.copy(stage = EditorStage.Ready, layers = SceneLayers(photo, null), notice = notice) }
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
                stage = EditorStage.Ready,
                layers = layers,
                notice = null,
                scene = it.scene.copy(clock = clock, depth = true),
            )
        }
    }

    fun updateScene(change: (SceneSpec) -> SceneSpec) = _state.update { it.copy(scene = change(it.scene)) }

    fun startMaskEditing() {
        val photo = source ?: return
        if (_state.value.stage != EditorStage.Ready || _state.value.saving) return
        val (w, h) = maskSize(photo)
        history = MaskHistory(mask?.copy() ?: Mask(w, h))
        _state.update { it.copy(stage = EditorStage.EditingMask) }
    }

    fun cancelMaskEditing() {
        history = null
        _state.update { it.copy(stage = EditorStage.Ready) }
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
                _state.value = previous.copy(stage = EditorStage.Ready, notice = R.string.error_memory)
            }
        }
    }

    fun save(chooseScreens: Boolean) {
        val current = _state.value
        val layers = current.layers ?: return
        if (current.saving) return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            val event = try {
                val id = store.save(layers)
                repository.setApplied(AppliedWallpaper(id, layers.subject != null, current.scene))
                store.deleteAllExcept(id)
                EditorEvent.Saved(chooseScreens)
            } catch (_: IOException) {
                EditorEvent.SaveFailed
            }
            _state.update { it.copy(saving = false) }
            _events.send(event)
        }
    }

    private fun loading(@StringRes message: Int) = _state.update { it.copy(stage = EditorStage.Loading(message)) }

    private fun fail(@StringRes message: Int) = _state.update { it.copy(stage = EditorStage.Failed(message)) }

    private fun maskSize(photo: Bitmap) = fitted(photo.width, photo.height, LayerBuilder.MASK_LONG_SIDE)

    companion object {
        const val ARG_PHOTO = "photo"
        const val ARG_DEMO = "demo"
        private const val TYPICAL_WIDTH = 1080
        private const val TYPICAL_HEIGHT = 2400
        private const val EMPTY_COVERAGE = 0.0005f
    }
}
