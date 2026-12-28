package com.the1ux.wallzy.studio

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.the1ux.wallzy.R
import com.the1ux.wallzy.common.LocalPageSettled
import com.the1ux.wallzy.common.ScenePreview
import com.the1ux.wallzy.common.WallpaperThumb
import com.the1ux.wallzy.common.applyMessages
import com.the1ux.wallzy.common.wallpaperIsActive
import com.the1ux.wallzy.domain.ClockPreset
import com.the1ux.wallzy.domain.SceneSpec
import com.the1ux.wallzy.engine.clock.ClockAssets
import com.the1ux.wallzy.glass.GlassButton
import com.the1ux.wallzy.glass.GlassDialog
import com.the1ux.wallzy.glass.GlassIconButton
import com.the1ux.wallzy.glass.GlassScaffold
import com.the1ux.wallzy.glass.GlassTab
import com.the1ux.wallzy.glass.GlassTabBar
import com.the1ux.wallzy.glass.GlassToast
import com.the1ux.wallzy.glass.Label
import com.the1ux.wallzy.glass.Lucide
import com.the1ux.wallzy.glass.OnGlass
import com.the1ux.wallzy.glass.Palette
import com.the1ux.wallzy.glass.Type
import com.the1ux.wallzy.glass.glass
import com.the1ux.wallzy.glass.textStyle

data class StudioActions(
    val onBack: () -> Unit = {},
    val onScene: ((SceneSpec) -> SceneSpec) -> Unit = {},
    val onEditMask: () -> Unit = {},
    val onSave: (chooseScreens: Boolean) -> Unit = {},
    val onPaywall: () -> Unit = {},
    val onSavePreset: (String) -> Unit = {},
    val onDeletePreset: (Long) -> Unit = {},
    val onFavourite: () -> Unit = {},
)

@Composable
fun StudioRoute(onBack: () -> Unit, onPaywall: () -> Unit, viewModel: StudioViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val presets by viewModel.presets.collectAsStateWithLifecycle()
    val isFavourite by viewModel.isFavourite.collectAsStateWithLifecycle()
    val isPro by viewModel.isPro.collectAsStateWithLifecycle()
    val message by applyMessages(viewModel.events)
    val photo = viewModel.source
    val history = viewModel.history
    if (state.stage == StudioStage.EditingMask && photo != null && history != null) {
        MaskEditor(photo, history, viewModel::cancelMaskEditing, viewModel::finishMaskEditing)
    } else {
        StudioScreen(
            state, presets, isPro, wallpaperIsActive(), message,
            StudioActions(
                onBack, viewModel::updateScene, viewModel::startMaskEditing, viewModel::save, onPaywall,
                viewModel::savePreset, viewModel::deletePreset, viewModel::toggleFavourite,
            ),
            isFavourite = isFavourite,
        )
    }
}

@Composable
fun StudioScreen(
    state: StudioState,
    presets: List<ClockPreset>,
    isPro: Boolean,
    isActive: Boolean,
    message: Int?,
    actions: StudioActions,
    initialTab: Int = 0,
    isFavourite: Boolean = false,
) {
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }
    // Tapping the wallpaper hides the controls for a clean look at it.
    var controlsShown by rememberSaveable { mutableStateOf(true) }
    var namingPreset by rememberSaveable { mutableStateOf(false) }
    var presetToDelete by remember { mutableStateOf<ClockPreset?>(null) }

    val settled = LocalPageSettled.current
    val style = ClockAssets.get(LocalContext.current).style(state.scene.clock.styleId)
    val locked = !isPro && (state.isProWallpaper || style.isPro)

    GlassScaffold(
        content = {
            // Stands in until the full picture is ready, so the wallpaper never blinks.
            if (state.layers == null) state.wallpaperId?.let { WallpaperThumb(it, Modifier.fillMaxSize()) }
            state.layers?.let { layers ->
                ScenePreview(
                    layers, state.scene, Modifier.fillMaxSize(),
                    onTap = { controlsShown = !controlsShown },
                    onMoveClock = { x, y -> actions.onScene { it.copy(clock = it.clock.copy(centerX = x, centerY = y)) } },
                )
            }
        },
        controls = {
            val shown = controlsShown || state.stage != StudioStage.Ready
            AnimatedVisibility(shown, enter = fadeIn(), exit = fadeOut()) {
                TopBar(state, isActive, locked, isFavourite, actions)
            }
            when (val stage = state.stage) {
                is StudioStage.Loading -> Status(stringResource(stage.message))
                is StudioStage.Failed -> Status(stringResource(stage.message))
                StudioStage.EditingMask, StudioStage.Opening -> Unit
                StudioStage.Ready -> AnimatedVisibility(
                    remember { MutableTransitionState(false) }.apply { targetState = controlsShown && settled },
                    Modifier.align(Alignment.BottomCenter),
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                ) {
                    Panel(tab, { tab = it }) {
                        val clock = state.scene.clock
                        val onClock = { change: (com.the1ux.wallzy.domain.ClockSpec) -> com.the1ux.wallzy.domain.ClockSpec ->
                            actions.onScene { it.copy(clock = change(it.clock)) }
                        }
                        when (tab) {
                            0 -> StylePanel(clock, isPro, onClock)
                            1 -> FontPanel(clock, onClock)
                            2 -> ColorPanel(clock, state.layers, onClock)
                            3 -> LayoutPanel(clock, onClock)
                            4 -> DepthPanel(state, actions)
                            else -> PresetPanel(presets, onClock, { namingPreset = true }, { presetToDelete = it })
                        }
                    }
                }
            }
            GlassToast(
                message?.let { stringResource(it) },
                Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 80.dp),
            )
            Box(Modifier.fillMaxSize().imePadding()) {
                NamePreset(namingPreset, style.name, { namingPreset = false }) {
                    actions.onSavePreset(it)
                    namingPreset = false
                }
                GlassDialog(
                    presetToDelete != null,
                    stringResource(R.string.delete_preset_title),
                    stringResource(R.string.delete_preset_message, presetToDelete?.name.orEmpty()),
                    stringResource(R.string.delete), stringResource(R.string.cancel),
                    onConfirm = {
                        presetToDelete?.let { actions.onDeletePreset(it.id) }
                        presetToDelete = null
                    },
                    onDismiss = { presetToDelete = null },
                    destructive = true,
                )
            }
        },
    )
}

@Composable
private fun TopBar(state: StudioState, isActive: Boolean, locked: Boolean, isFavourite: Boolean, actions: StudioActions) {
    Row(
        Modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .fillMaxWidth()
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassIconButton(Lucide.ChevronLeft, stringResource(R.string.back), actions.onBack, size = 50.dp)
        Box(Modifier.weight(1f))
        if (state.stage != StudioStage.Ready) return@Row
        if (isActive && !locked) {
            GlassIconButton(
                Lucide.Smartphone, stringResource(R.string.choose_screens), { actions.onSave(true) },
                size = 50.dp, enabled = !state.saving,
            )
        }
        GlassIconButton(
            Lucide.Heart,
            stringResource(if (isFavourite) R.string.look_remove else R.string.look_add),
            actions.onFavourite,
            size = 50.dp,
            tint = if (isFavourite) Palette.Danger else Palette.Text,
        )
        GlassButton(
            stringResource(
                when {
                    state.saving -> R.string.saving
                    locked -> R.string.unlock_pro
                    isActive -> R.string.update_wallpaper
                    else -> R.string.set_wallpaper
                },
            ),
            { if (locked) actions.onPaywall() else actions.onSave(!isActive) },
            icon = if (locked) Lucide.Crown else null,
            color = Palette.Accent,
            enabled = !state.saving,
        )
    }
}

@Composable
private fun Panel(tab: Int, onTab: (Int) -> Unit, content: @Composable () -> Unit) {
    Column(
        Modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .widthIn(max = 560.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(PANEL_HEIGHT).glass(RoundedCornerShape(34.dp), refraction = 24.dp)) {
            OnGlass(content)
        }
        GlassTabBar(
            listOf(
                GlassTab(Lucide.Clock, stringResource(R.string.studio_style)),
                GlassTab(Lucide.Type, stringResource(R.string.studio_font)),
                GlassTab(Lucide.Palette, stringResource(R.string.studio_color)),
                GlassTab(Lucide.Move, stringResource(R.string.studio_layout)),
                GlassTab(Lucide.Layers, stringResource(R.string.studio_depth)),
                GlassTab(Lucide.Bookmark, stringResource(R.string.studio_presets)),
            ),
            tab, onTab, Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun Status(text: String) {
    Box(Modifier.fillMaxSize().padding(36.dp), contentAlignment = Alignment.Center) {
        Label(
            text,
            Modifier
                .glass(RoundedCornerShape(28.dp))
                .semantics { liveRegion = LiveRegionMode.Polite }
                .padding(horizontal = 24.dp, vertical = 20.dp),
            align = TextAlign.Center,
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.NamePreset(
    visible: Boolean,
    suggestion: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var name by rememberSaveable(visible) { mutableStateOf(suggestion) }
    GlassDialog(
        visible, stringResource(R.string.save_preset), stringResource(R.string.save_preset_message),
        stringResource(R.string.save), stringResource(R.string.cancel),
        onConfirm = { onSave(name.trim().ifEmpty { suggestion }) },
        onDismiss = onDismiss,
    ) {
        val label = stringResource(R.string.preset_name)
        BasicTextField(
            name, { name = it.take(30) },
            Modifier.fillMaxWidth().background(Palette.Fill, CircleShape).padding(horizontal = 18.dp, vertical = 13.dp)
                .semantics { contentDescription = label },
            singleLine = true,
            textStyle = textStyle(Type.Body),
            cursorBrush = SolidColor(Palette.Accent),
        )
    }
}

private val PANEL_HEIGHT = 252.dp
