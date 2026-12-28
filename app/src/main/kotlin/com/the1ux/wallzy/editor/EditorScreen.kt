package com.the1ux.wallzy.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.the1ux.wallzy.R
import com.the1ux.wallzy.domain.ClockVisibility
import com.the1ux.wallzy.domain.SceneSpec
import com.the1ux.wallzy.ui.Label
import com.the1ux.wallzy.ui.Palette
import com.the1ux.wallzy.ui.PillButton
import com.the1ux.wallzy.ui.Segments
import com.the1ux.wallzy.ui.SliderRow
import com.the1ux.wallzy.ui.ToggleRow
import com.the1ux.wallzy.ui.Type
import kotlinx.coroutines.delay

@Composable
fun EditorRoute(onBack: () -> Unit, viewModel: EditorViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var isActive by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Int?>(null) }

    LifecycleResumeEffect(Unit) {
        isActive = WallpaperSetter.isActive(context) // May have changed in Android's picker.
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            message = when (event) {
                EditorEvent.SaveFailed -> R.string.save_failed
                is EditorEvent.Saved -> when {
                    !event.chooseScreens -> R.string.wallpaper_updated
                    WallpaperSetter.openPicker(context) -> null
                    else -> R.string.picker_missing
                }
            }
        }
    }
    LaunchedEffect(message) {
        if (message != null) {
            delay(3500)
            message = null
        }
    }

    val photo = viewModel.source
    val history = viewModel.history
    if (state.stage == EditorStage.EditingMask && photo != null && history != null) {
        MaskEditor(photo, history, viewModel::cancelMaskEditing, viewModel::finishMaskEditing)
    } else {
        EditorScreen(
            state, isActive, message, onBack,
            onScene = viewModel::updateScene,
            onEditMask = viewModel::startMaskEditing,
            onSave = viewModel::save,
        )
    }
}

@Composable
fun EditorScreen(
    state: EditorState,
    isActive: Boolean,
    message: Int?,
    onBack: () -> Unit,
    onScene: ((SceneSpec) -> SceneSpec) -> Unit,
    onEditMask: () -> Unit,
    onSave: (chooseScreens: Boolean) -> Unit,
) {
    Box(Modifier.fillMaxSize().background(Palette.Background)) {
        state.layers?.let { layers ->
            ScenePreview(
                layers,
                state.scene,
                onMoveClock = { x, y -> onScene { it.copy(clock = it.clock.copy(centerX = x, centerY = y)) } },
                modifier = Modifier.fillMaxSize(),
            )
        }
        when (val stage = state.stage) {
            is EditorStage.Loading -> StatusCard(stringResource(stage.message))
            is EditorStage.Failed -> StatusCard(stringResource(stage.message))
            EditorStage.EditingMask -> Unit
            EditorStage.Ready -> Panel(
                state, isActive, onScene, onEditMask, onSave,
                Modifier.align(Alignment.BottomCenter),
            )
        }
        Column(
            Modifier.safeDrawingPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PillButton(stringResource(R.string.back), onBack, overImage = true)
            message?.let { Banner(stringResource(it)) }
        }
    }
}

@Composable
private fun Banner(text: String) {
    Label(
        text,
        Modifier
            .semantics { liveRegion = LiveRegionMode.Polite }
            .clip(RoundedCornerShape(20.dp))
            .background(Palette.Panel)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

@Composable
private fun StatusCard(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Label(
            text,
            Modifier
                .semantics { liveRegion = LiveRegionMode.Polite }
                .clip(RoundedCornerShape(26.dp))
                .background(Palette.Panel)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            align = TextAlign.Center,
        )
    }
}

@Composable
private fun Panel(
    state: EditorState,
    isActive: Boolean,
    onScene: ((SceneSpec) -> SceneSpec) -> Unit,
    onEditMask: () -> Unit,
    onSave: (Boolean) -> Unit,
    modifier: Modifier,
) {
    val scene = state.scene
    val hasSubject = state.layers?.subject != null
    Column(
        modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(12.dp)
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(34.dp))
            .background(Palette.Panel)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Only the settings scroll, so the main actions are always in reach.
        Column(
            Modifier.weight(1f, fill = false).heightIn(max = 345.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Settings(scene, hasSubject, state.notice, onScene)
        }
        Actions(isActive, hasSubject, state.saving, onEditMask, onSave)
    }
}

@Composable
private fun Settings(
    scene: SceneSpec,
    hasSubject: Boolean,
    notice: Int?,
    onScene: ((SceneSpec) -> SceneSpec) -> Unit,
) {
    notice?.let {
        Label(stringResource(it), Modifier.padding(bottom = 6.dp), color = Palette.SecondaryText)
    }
    ToggleRow(
        stringResource(R.string.depth),
        hasSubject && scene.depth,
        { on -> onScene { it.copy(depth = on) } },
        enabled = hasSubject,
    )
    ToggleRow(
        stringResource(R.string.tilt),
        scene.tilt.enabled,
        { on -> onScene { it.copy(tilt = it.tilt.copy(enabled = on)) } },
    )
    SliderRow(
        stringResource(R.string.tilt_strength),
        scene.tilt.strength,
        { v -> onScene { it.copy(tilt = it.tilt.copy(strength = v)) } },
        enabled = scene.tilt.enabled,
    )
    SliderRow(
        stringResource(R.string.clock_size),
        (scene.clock.width - MIN_CLOCK) / (MAX_CLOCK - MIN_CLOCK),
        { v -> onScene { it.copy(clock = it.clock.copy(width = MIN_CLOCK + v * (MAX_CLOCK - MIN_CLOCK))) } },
    )
    Label(stringResource(R.string.show_clock), Modifier.padding(top = 6.dp, bottom = 4.dp))
    Segments(
        listOf(
            ClockVisibility.HOME to stringResource(R.string.show_home),
            ClockVisibility.LOCK to stringResource(R.string.show_lock),
            ClockVisibility.BOTH to stringResource(R.string.show_both),
            ClockVisibility.HIDDEN to stringResource(R.string.show_never),
        ),
        scene.clock.visibility,
        { v -> onScene { it.copy(clock = it.clock.copy(visibility = v)) } },
    )
    if (scene.clock.visibility == ClockVisibility.LOCK || scene.clock.visibility == ClockVisibility.BOTH) {
        Label(stringResource(R.string.lock_hint), type = Type.Caption, color = Palette.SecondaryText)
    }
}

@Composable
private fun Actions(
    isActive: Boolean,
    hasSubject: Boolean,
    saving: Boolean,
    onEditMask: () -> Unit,
    onSave: (chooseScreens: Boolean) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PillButton(
            stringResource(if (hasSubject) R.string.fix_cutout else R.string.paint_subject),
            onEditMask,
            Modifier.weight(1f),
            enabled = !saving,
        )
        val action = when {
            saving -> R.string.saving
            isActive -> R.string.update_wallpaper
            else -> R.string.set_wallpaper
        }
        PillButton(
            stringResource(action),
            { onSave(!isActive) },
            Modifier.weight(1f),
            prominent = true,
            enabled = !saving,
        )
    }
    if (isActive) {
        PillButton(
            stringResource(R.string.choose_screens),
            { onSave(true) },
            Modifier.fillMaxWidth(),
            enabled = !saving,
        )
    }
}

private const val MIN_CLOCK = 0.4f
private const val MAX_CLOCK = 0.96f
