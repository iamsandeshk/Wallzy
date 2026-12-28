package com.the1ux.wallzy.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.the1ux.wallzy.R
import com.the1ux.wallzy.common.ClockThumb
import com.the1ux.wallzy.common.currentMoment
import com.the1ux.wallzy.domain.ClockPreset
import com.the1ux.wallzy.domain.ClockSpec
import com.the1ux.wallzy.engine.clock.ClockAssets
import com.the1ux.wallzy.engine.scene.SceneLayers
import com.the1ux.wallzy.engine.scene.WallpaperPalette
import com.the1ux.wallzy.glass.GlassButton
import com.the1ux.wallzy.glass.GlassChip
import com.the1ux.wallzy.glass.GlassIconButton
import com.the1ux.wallzy.glass.Icon
import com.the1ux.wallzy.glass.Label
import com.the1ux.wallzy.glass.Lucide
import com.the1ux.wallzy.glass.Palette
import com.the1ux.wallzy.glass.Segments
import com.the1ux.wallzy.glass.SliderRow
import com.the1ux.wallzy.glass.ToggleRow
import com.the1ux.wallzy.glass.Type
import com.the1ux.wallzy.glass.rememberGlassHaptics
import com.the1ux.wallzy.main.LockHint
import com.the1ux.wallzy.main.VisibilitySegments
import com.the1ux.wallzy.main.usesLockScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private typealias OnClock = ((ClockSpec) -> ClockSpec) -> Unit

private val SIDE = PaddingValues(horizontal = 16.dp)

@Composable
private fun Chips(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    LazyRow(contentPadding = SIDE, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(options, key = { it }) { GlassChip(it, it == selected, { onSelect(it) }) }
    }
}

/** A selectable tile holding a clock face and its name. */
@Composable
private fun Tile(
    name: String,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    isPro: Boolean = false,
    content: @Composable () -> Unit,
) {
    val haptics = rememberGlassHaptics()
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier
            .clip(shape)
            .background(Color(0x40000000))
            .then(if (selected) Modifier.border(2.dp, Color.White, shape) else Modifier)
            .selectable(selected, remember { MutableInteractionSource() }, null, role = Role.RadioButton) {
                if (!selected) haptics.tick()
                onSelect()
            }
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            content()
            if (isPro) Icon(Lucide.Crown, stringResource(R.string.pro), Modifier.align(Alignment.TopEnd), Palette.Pro, 13.dp)
        }
        Label(name, type = Type.Tab, align = TextAlign.Center, maxLines = 1)
    }
}

@Composable
fun StylePanel(clock: ClockSpec, isPro: Boolean, onClock: OnClock) {
    val assets = ClockAssets.get(LocalContext.current)
    val all = stringResource(R.string.all)
    val moment by currentMoment()
    val groups = remember { listOf(all) + assets.styles.map { it.group }.distinct() }
    var group by rememberSaveable { mutableStateOf(all) }
    val styles = remember(group) { assets.styles.filter { group == all || it.group == group } }
    val grid = rememberLazyGridState((styles.indexOfFirst { it.id == clock.styleId } - 2).coerceAtLeast(0))
    LaunchedEffect(group) { if (group != all) grid.scrollToItem(0) }
    Column(Modifier.fillMaxSize().padding(vertical = 8.dp)) {
        Chips(groups, group) { group = it }
        LazyHorizontalGrid(
            GridCells.Fixed(2), Modifier.weight(1f), grid, SIDE,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(styles, key = { it.id }) { style ->
                Tile(
                    style.name, style.id == clock.styleId,
                    // A new style brings its own font and colours; position and size stay.
                    { onClock { it.copy(styleId = style.id, fontId = null, weight = null, color = null, accent = null) } },
                    Modifier.width(104.dp),
                    isPro = style.isPro && !isPro,
                ) { ClockThumb(ClockSpec(styleId = style.id), moment, Modifier.fillMaxSize(), 200) }
            }
        }
    }
}

@Composable
fun FontPanel(clock: ClockSpec, onClock: OnClock) {
    val assets = ClockAssets.get(LocalContext.current)
    val all = stringResource(R.string.all)
    val moment by currentMoment()
    val style = assets.style(clock.styleId)
    val fontId = clock.fontId ?: style.font
    val font = assets.font(fontId)
    val categories = remember { listOf(all) + assets.fonts.map { it.category }.distinct() }
    var category by rememberSaveable { mutableStateOf(all) }
    val fonts = remember(category) { assets.fonts.filter { category == all || it.category == category } }
    val grid = rememberLazyGridState((fonts.indexOfFirst { it.id == fontId } - 2).coerceAtLeast(0))
    LaunchedEffect(category) { if (category != all) grid.scrollToItem(0) }
    Column(Modifier.fillMaxSize().padding(vertical = 8.dp)) {
        Chips(categories, category) { category = it }
        LazyHorizontalGrid(
            GridCells.Fixed(2), Modifier.weight(1f), grid, SIDE,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(fonts, key = { it.id }) { item ->
                Tile(item.name, item.id == fontId, { onClock { it.copy(fontId = item.id) } }, Modifier.width(112.dp)) {
                    val sample = ClockSpec(fontId = item.id, showDate = false)
                    ClockThumb(sample, moment, Modifier.fillMaxSize().padding(horizontal = 4.dp), 200)
                }
            }
        }
        val range = (font.maxWeight - font.minWeight).coerceAtLeast(1).toFloat()
        val weight = (clock.weight ?: style.weight).coerceIn(font.minWeight, font.maxWeight)
        SliderRow(
            stringResource(R.string.font_weight),
            if (font.hasWeights) (weight - font.minWeight) / range else 0.5f,
            { v -> onClock { it.copy(weight = (font.minWeight + v * range).toInt()) } },
            Modifier.padding(horizontal = 20.dp),
            enabled = font.hasWeights,
        )
    }
}

@Composable
private fun Settings(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().clip(RoundedCornerShape(34.dp)).verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        content = content,
    )
}

private val SWATCHES = listOf(
    "White" to 0xFFFFFFFF, "Cream" to 0xFFFFF1D6, "Silver" to 0xFFC9D1DC, "Black" to 0xFF111318,
    "Butter" to 0xFFFFE27A, "Amber" to 0xFFFFB03A, "Coral" to 0xFFFF7A5C, "Red" to 0xFFF0433A,
    "Pink" to 0xFFFF8FB8, "Magenta" to 0xFFE94FC1, "Lilac" to 0xFFC5A8FF, "Violet" to 0xFF7C5CFF,
    "Blue" to 0xFF3F7BFF, "Sky" to 0xFF8AD0FF, "Teal" to 0xFF36C9BE, "Mint" to 0xFFA6F2CF,
    "Green" to 0xFF45C46B, "Lime" to 0xFFC9F25A,
)

@Composable
fun ColorPanel(clock: ClockSpec, layers: SceneLayers?, onClock: OnClock) {
    val style = ClockAssets.get(LocalContext.current).style(clock.styleId)
    var accent by rememberSaveable { mutableStateOf(false) }
    val chosen = if (accent) clock.accent else clock.color
    val palette by produceState<WallpaperPalette?>(null, layers) {
        value = layers?.let { withContext(Dispatchers.Default) { WallpaperPalette(it) } }
    }
    val colors = remember(palette, (clock.centerY * 10).toInt()) { palette?.at(clock.centerY) }
    val matched = colors.takeIf { clock.matchWallpaper }
    val shown = if (accent) style.accent(clock, matched) else style.primary(clock, matched)
    val ownColors = clock.color == null && clock.accent == null
    fun set(color: Int) = onClock { if (accent) it.copy(accent = color) else it.copy(color = color) }

    val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(shown, it) }
    // White and black have no hue of their own, so the last one picked is remembered.
    var lastHue by remember { mutableFloatStateOf(hsv[0]) }
    val hue = if (hsv[1] > 0.02f && hsv[2] > 0.02f) hsv[0] else lastHue
    fun setHsv(h: Float = hue, s: Float = hsv[1], v: Float = hsv[2]) =
        set(android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)))

    Settings {
        LazyRow(
            Modifier.height(48.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item {
                GlassChip(stringResource(R.string.color_match), ownColors && clock.matchWallpaper, {
                    onClock { it.copy(matchWallpaper = true, color = null, accent = null) }
                })
            }
            itemsIndexed(colors?.pairs.orEmpty()) { i, (first, second) ->
                val description = stringResource(R.string.color_pair, i + 1)
                val selected = clock.color == first && clock.accent == second
                Box(
                    Modifier
                        .size(44.dp)
                        .selectable(selected, remember { MutableInteractionSource() }, null, role = Role.RadioButton) {
                            onClock { it.copy(color = first, accent = second) }
                        }
                        .semantics { contentDescription = description },
                    contentAlignment = Alignment.Center,
                ) {
                    val halves = Brush.horizontalGradient(0.5f to Color(first), 0.5f to Color(second))
                    Box(
                        Modifier.size(34.dp).background(halves, CircleShape)
                            .border(if (selected) 3.dp else 1.dp, if (selected) Palette.Accent else Color(0x4DFFFFFF), CircleShape),
                    )
                }
            }
            item {
                GlassChip(stringResource(R.string.style_default), ownColors && !clock.matchWallpaper, {
                    onClock { it.copy(matchWallpaper = false, color = null, accent = null) }
                })
            }
        }
        Segments(
            listOf(
                false to stringResource(if (style.isTwoTone) R.string.color_hours else R.string.color_clock),
                true to stringResource(if (style.isTwoTone) R.string.color_minutes else R.string.color_accent),
            ),
            accent, { accent = it },
        )
        LazyRow(
            Modifier.padding(vertical = 4.dp).height(48.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(SWATCHES, key = { it.first }) { (name, value) ->
                val color = Color(value)
                val description = stringResource(R.string.color_swatch, name)
                Box(
                    Modifier
                        .size(44.dp)
                        .selectable(
                            chosen == color.toArgb(), remember { MutableInteractionSource() }, null, role = Role.RadioButton,
                        ) { set(color.toArgb()) }
                        .semantics { contentDescription = description },
                    contentAlignment = Alignment.Center,
                ) {
                    val ring = if (chosen == color.toArgb()) 3.dp else 1.dp
                    Box(
                        Modifier.size(34.dp).background(color, CircleShape)
                            .border(ring, if (ring > 1.dp) Palette.Accent else Color(0x4DFFFFFF), CircleShape),
                    )
                }
            }
        }
        SliderRow(
            stringResource(R.string.color_hue), hue / 360f,
            { v ->
                // 360 would wrap to 0 and throw the thumb to the other end.
                lastHue = (v * 360f).coerceAtMost(359.5f)
                setHsv(lastHue, if (hsv[1] < 0.1f) 0.6f else hsv[1], hsv[2].coerceAtLeast(0.4f))
            },
            trackBrush = Brush.horizontalGradient((0..6).map { Color.hsv((it * 60f) % 360f, 0.75f, 1f) }),
        )
        SliderRow(
            stringResource(R.string.color_saturation), hsv[1], { setHsv(s = it) },
            trackBrush = Brush.horizontalGradient(listOf(Color.White, Color.hsv(hue.coerceIn(0f, 360f), 1f, 1f))),
        )
        SliderRow(
            stringResource(R.string.color_brightness), hsv[2], { setHsv(v = it) },
            trackBrush = Brush.horizontalGradient(listOf(Color.Black, Color.hsv(hue.coerceIn(0f, 360f), hsv[1], 1f))),
        )
    }
}

private fun unit(value: Float, range: ClosedFloatingPointRange<Float>) =
    ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)

private fun ClosedFloatingPointRange<Float>.at(fraction: Float) = start + (endInclusive - start) * fraction

private val WIDTH = 0.3f..1f
private val HEIGHT = 0.6f..2f
private const val MAX_ROTATION = 20f
private val SPACING = -0.08f..0.4f
private val ACROSS = 0.1f..0.9f
private val DOWN = 0.08f..0.92f

@Composable
fun LayoutPanel(clock: ClockSpec, onClock: OnClock) = Settings {
    SliderRow(stringResource(R.string.clock_size), unit(clock.width, WIDTH), { v -> onClock { it.copy(width = WIDTH.at(v)) } })
    SliderRow(stringResource(R.string.clock_height), unit(clock.height, HEIGHT), { v -> onClock { it.copy(height = HEIGHT.at(v)) } })
    SliderRow(
        stringResource(R.string.letter_spacing), unit(clock.spacing, SPACING),
        { v -> onClock { it.copy(spacing = SPACING.at(v)) } },
    )
    SliderRow(
        stringResource(R.string.position_horizontal), unit(clock.centerX, ACROSS),
        { v -> onClock { it.copy(centerX = ACROSS.at(v)) } },
    )
    SliderRow(
        stringResource(R.string.position_vertical), unit(clock.centerY, DOWN),
        { v -> onClock { it.copy(centerY = DOWN.at(v)) } },
    )
    SliderRow(
        stringResource(R.string.rotation), (clock.rotation + MAX_ROTATION) / (2 * MAX_ROTATION),
        // Settles on level when close to it.
        { v -> onClock { it.copy(rotation = ((v * 2 - 1) * MAX_ROTATION).let { a -> if (a in -1f..1f) 0f else a }) } },
    )
    ToggleRow(stringResource(R.string.show_date), clock.showDate, { v -> onClock { it.copy(showDate = v) } })
    Label(stringResource(R.string.show_clock), Modifier.padding(vertical = 8.dp))
    VisibilitySegments(clock.visibility) { v -> onClock { it.copy(visibility = v) } }
    if (clock.visibility.usesLockScreen) LockHint()
}

@Composable
fun DepthPanel(state: StudioState, actions: StudioActions) = Settings {
    val scene = state.scene
    val hasSubject = state.layers?.subject != null
    val depth = hasSubject && scene.depth
    state.notice?.let { Label(stringResource(it), Modifier.padding(bottom = 6.dp), color = Palette.SecondaryText) }
    ToggleRow(
        stringResource(R.string.depth), depth,
        { v -> actions.onScene { it.copy(depth = v) } }, enabled = hasSubject,
    )
    ToggleRow(
        stringResource(R.string.hours_in_front), scene.clock.hoursInFront,
        { v -> actions.onScene { it.copy(clock = it.clock.copy(hoursInFront = v)) } }, enabled = depth,
    )
    ToggleRow(
        stringResource(R.string.minutes_in_front), scene.clock.minutesInFront,
        { v -> actions.onScene { it.copy(clock = it.clock.copy(minutesInFront = v)) } }, enabled = depth,
    )
    ToggleRow(
        stringResource(R.string.tilt), scene.tilt.enabled,
        { v -> actions.onScene { it.copy(tilt = it.tilt.copy(enabled = v)) } },
    )
    SliderRow(
        stringResource(R.string.tilt_strength), scene.tilt.strength,
        { v -> actions.onScene { it.copy(tilt = it.tilt.copy(strength = v)) } }, enabled = scene.tilt.enabled,
    )
    GlassButton(
        stringResource(if (hasSubject) R.string.fix_cutout else R.string.paint_subject), actions.onEditMask,
        Modifier.fillMaxWidth().padding(top = 8.dp), icon = Lucide.Brush, enabled = !state.saving,
    )
}

@Composable
fun PresetPanel(
    presets: List<ClockPreset>,
    onClock: OnClock,
    onSave: () -> Unit,
    onDelete: (ClockPreset) -> Unit,
) {
    val moment by currentMoment()
    Column(Modifier.fillMaxSize().padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassButton(
            stringResource(R.string.save_preset), onSave,
            Modifier.fillMaxWidth().padding(horizontal = 16.dp), icon = Lucide.Bookmark,
        )
        if (presets.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Label(stringResource(R.string.presets_empty), color = Palette.SecondaryText)
            }
        } else {
            LazyRow(contentPadding = SIDE, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(presets, key = { it.id }) { preset ->
                    Box(Modifier.size(150.dp, 156.dp)) {
                        Tile(
                            preset.name, false,
                            // Where the clock shows belongs to the wallpaper, not to the look.
                            { onClock { preset.clock.copy(visibility = it.visibility) } },
                            Modifier.fillMaxSize(),
                        ) { ClockThumb(preset.clock, moment, Modifier.fillMaxSize().padding(8.dp)) }
                        GlassIconButton(
                            Lucide.Trash2, stringResource(R.string.delete_preset, preset.name), { onDelete(preset) },
                            Modifier.align(Alignment.TopEnd), size = 44.dp,
                        )
                    }
                }
            }
        }
    }
}
