package com.the1ux.wallzy.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.the1ux.wallzy.BuildConfig
import com.the1ux.wallzy.R
import com.the1ux.wallzy.common.Card
import com.the1ux.wallzy.common.ClockThumb
import com.the1ux.wallzy.common.CollapsingTitle
import com.the1ux.wallzy.common.LookThumb
import com.the1ux.wallzy.common.Notice
import com.the1ux.wallzy.common.ScreenTitle
import com.the1ux.wallzy.common.TitleScroll
import com.the1ux.wallzy.common.WallpaperCard
import com.the1ux.wallzy.common.WallpaperThumb
import com.the1ux.wallzy.common.currentMoment
import com.the1ux.wallzy.common.forTitle
import com.the1ux.wallzy.common.screenPadding
import com.the1ux.wallzy.domain.ClockSpec
import com.the1ux.wallzy.domain.ClockVisibility
import com.the1ux.wallzy.domain.byCategory
import com.the1ux.wallzy.engine.clock.ClockAssets
import com.the1ux.wallzy.glass.GlassScaffold
import com.the1ux.wallzy.glass.Icon
import com.the1ux.wallzy.glass.Label
import com.the1ux.wallzy.glass.Lucide
import com.the1ux.wallzy.glass.Palette
import com.the1ux.wallzy.glass.Segments
import com.the1ux.wallzy.glass.SliderRow
import com.the1ux.wallzy.glass.ToggleRow
import com.the1ux.wallzy.glass.Type
import com.the1ux.wallzy.glass.pressable

private val FEATURED = listOf(
    "event-horizon", "sentinel", "cherry-hill", "clockwork", "half-jove", "dot-mind", "moonwatch", "peak", "afterglow", "water-gate", "city", "blue-marble",
)
private val HOME_STYLES = listOf(
    "liquid-glass", "liquid-stack", "liquid-bubble", "blockbuster", "eclipse", "led-wall", "orbit-ring", "split-glass", "embers", "noir", "katana-light", "hud", "constellation",
    "slash", "cracked", "lightning", "talon", "shatter", "claw", "melt", "live-wire", "explode", "tiger", "half-half", "wildfire",
    "duo", "clear-stack", "station", "skyline", "loud-words", "flip", "novel", "bubble",
    "lagoon", "halo", "terminal", "signature", "twin-towers", "neon", "masthead", "dots",
)

@Composable
fun HomeTab(state: LibraryState, actions: MainActions, padding: PaddingValues, list: LazyListState, scroll: TitleScroll) {
    val context = LocalContext.current
    val moment by currentMoment()
    val byId = state.wallpapers.associateBy { it.id }
    val inset = PaddingValues(horizontal = 20.dp)
    LazyColumn(
        Modifier.fillMaxSize(),
        list,
        contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { ScreenTitle(scroll, Modifier.padding(inset), stringResource(R.string.home_subtitle)) }
        item {
            LazyRow(contentPadding = inset, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(FEATURED.filter { it in byId }, key = { it }) { id ->
                    val wallpaper = byId.getValue(id)
                    WallpaperCard(
                        wallpaper, id in state.favouriteIds, { actions.openWallpaper(wallpaper) },
                        Modifier.width(236.dp).height(430.dp),
                        clock = wallpaper.clock,
                        corner = 36.dp,
                    )
                }
            }
        }
        item {
            Row(
                Modifier
                    .padding(inset)
                    .pressable(onClick = actions.choosePhoto)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF2B5BD7), Color(0xFF7A4BE0), Color(0xFFD9558E))))
                    .padding(18.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(46.dp).background(Color(0x33FFFFFF), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Lucide.ImagePlus, null)
                }
                Column(Modifier.weight(1f)) {
                    Label(stringResource(R.string.choose_photo), type = Type.Button)
                    Label(stringResource(R.string.choose_photo_hint), type = Type.Caption)
                }
                Icon(Lucide.ChevronRight, null)
            }
        }
        item { Section(stringResource(R.string.clock_styles), Modifier.padding(inset)) }
        item {
            LazyRow(contentPadding = inset, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val assets = ClockAssets.get(context)
                items(HOME_STYLES, key = { it }) { id ->
                    val style = assets.style(id)
                    Box(
                        Modifier
                            .pressable { actions.openStyle(id) }
                            .size(132.dp, 124.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(Palette.Card)
                            .semantics(mergeDescendants = true) { contentDescription = style.name },
                    ) {
                        ClockThumb(ClockSpec(styleId = id), moment, Modifier.fillMaxSize().padding(8.dp))
                        if (style.isPro) {
                            Icon(Lucide.Crown, null, Modifier.align(Alignment.TopEnd).padding(9.dp), Palette.Pro, 14.dp)
                        }
                    }
                }
            }
        }
        for ((category, wallpapers) in state.wallpapers.byCategory()) {
            item(key = category) {
                Section(category, Modifier.padding(inset), stringResource(R.string.see_all)) { actions.openCategory(category) }
            }
            item(key = "$category-row") {
                LazyRow(contentPadding = inset, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(wallpapers, key = { it.id }) {
                        WallpaperCard(it, it.id in state.favouriteIds, { actions.openWallpaper(it) }, Modifier.size(126.dp, 224.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    Row(modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        Label(title, Modifier.weight(1f).semantics { heading() }, Type.Heading)
        action?.let {
            Box(Modifier.height(48.dp).pressable(onClick = onAction), contentAlignment = Alignment.Center) {
                Label(it, color = Color(0xFF6FA8FF), type = Type.Button)
            }
        }
    }
}

@Composable
fun CategoriesTab(state: LibraryState, actions: MainActions, padding: PaddingValues, grid: LazyGridState, scroll: TitleScroll) {
    LazyVerticalGrid(
        GridCells.Adaptive(150.dp),
        Modifier.fillMaxSize(),
        grid,
        contentPadding = padding,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { ScreenTitle(scroll) }
        items(state.wallpapers.byCategory().toList(), key = { it.first }) { (name, wallpapers) ->
            Box(
                Modifier
                    .pressable { actions.openCategory(name) }
                    .fillMaxWidth()
                    .aspectRatio(0.92f)
                    .clip(RoundedCornerShape(30.dp)),
            ) {
                WallpaperThumb(wallpapers.first().id, Modifier.fillMaxSize())
                Column(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xD907080B), Color(0xF007080B))))
                        .padding(start = 16.dp, end = 16.dp, top = 44.dp, bottom = 16.dp),
                ) {
                    Label(name, type = Type.Heading)
                    Label(
                        pluralStringResource(R.plurals.wallpaper_count, wallpapers.size, wallpapers.size),
                        type = Type.Caption,
                        color = Palette.SecondaryText,
                    )
                }
            }
        }
    }
}

@Composable
fun FavouritesTab(
    state: LibraryState,
    actions: MainActions,
    padding: PaddingValues,
    grid: LazyGridState,
    scroll: TitleScroll,
    onBrowse: () -> Unit,
) {
    val whole: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
    val card = Modifier.fillMaxWidth().aspectRatio(0.56f)
    LazyVerticalGrid(
        GridCells.Adaptive(150.dp),
        Modifier.fillMaxSize(),
        grid,
        contentPadding = padding,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = whole) { ScreenTitle(scroll) }
        if (state.looks.isEmpty() && state.favourites.isEmpty()) {
            item(span = whole) {
                Notice(
                    Lucide.Heart,
                    stringResource(R.string.favourites_empty_title),
                    stringResource(R.string.favourites_empty),
                    action = stringResource(R.string.browse),
                    onAction = onBrowse,
                )
            }
        }
        if (state.looks.isNotEmpty()) {
            item(span = whole) { Section(stringResource(R.string.favourites_looks)) }
            items(state.looks, key = { "look-${it.id}" }) { look ->
                val name = state.wallpapers.find { it.id == look.wallpaperId }?.name ?: stringResource(R.string.your_photo)
                val description = stringResource(R.string.look_description, name)
                Box(
                    Modifier.animateItem()
                        .pressable { actions.openLook(look) }
                        .then(card)
                        .clip(RoundedCornerShape(26.dp))
                        .semantics(mergeDescendants = true) { contentDescription = description },
                ) { LookThumb(look, Modifier.fillMaxSize()) }
            }
        }
        if (state.favourites.isNotEmpty()) {
            if (state.looks.isNotEmpty()) item(span = whole) { Section(stringResource(R.string.favourites_wallpapers)) }
            items(state.favourites, key = { it.id }) {
                WallpaperCard(it, false, { actions.openWallpaper(it) }, Modifier.animateItem().then(card))
            }
        }
    }
}

@Composable
fun SettingsScreen(state: LibraryState, wallpaperActive: Boolean, actions: MainActions, onBack: () -> Unit) {
    val list = rememberLazyListState()
    val scroll = remember(list) { list.forTitle() }
    GlassScaffold(
        content = { SettingsList(state, wallpaperActive, actions, screenPadding(top = 76.dp), list, scroll) },
        controls = {
            CollapsingTitle(stringResource(R.string.tab_settings), scroll, besideBack = true)
            BackButton(onBack)
        },
    )
}

@Composable
private fun SettingsList(
    state: LibraryState,
    wallpaperActive: Boolean,
    actions: MainActions,
    padding: PaddingValues,
    list: LazyListState,
    scroll: TitleScroll,
) {
    val settings = state.settings
    LazyColumn(Modifier.fillMaxSize(), list, contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ScreenTitle(scroll) }
        item { ProCard(state.isPro, actions.openPaywall) }
        item { GroupTitle(R.string.settings_appearance) }
        item {
            Card {
                Label(stringResource(R.string.glass), Modifier.padding(top = 8.dp))
                SliderRow(
                    stringResource(R.string.glass),
                    settings.glassTint,
                    { v -> actions.update { it.copy(glassTint = v) } },
                    startLabel = stringResource(R.string.glass_clear),
                    endLabel = stringResource(R.string.glass_tinted),
                )
                Divider()
                ToggleRow(stringResource(R.string.haptics), settings.haptics, { v -> actions.update { it.copy(haptics = v) } })
            }
        }
        item { GroupTitle(R.string.settings_new_wallpapers) }
        item {
            Card {
                Label(stringResource(R.string.show_clock), Modifier.padding(vertical = 8.dp))
                VisibilitySegments(settings.clockVisibility) { v -> actions.update { it.copy(clockVisibility = v) } }
                if (settings.clockVisibility.usesLockScreen) LockHint()
                Divider(Modifier.padding(top = 10.dp))
                ToggleRow(stringResource(R.string.tilt), settings.tilt, { v -> actions.update { it.copy(tilt = v) } })
            }
        }
        item { GroupTitle(R.string.auto_group) }
        item { Card { LinkRow(Lucide.RefreshCw, stringResource(R.string.auto_title), actions.openAutoChange) } }
        item { GroupTitle(R.string.settings_about) }
        item {
            Card {
                if (wallpaperActive) {
                    LinkRow(Lucide.Smartphone, stringResource(R.string.choose_screens), actions.chooseScreens)
                    Divider()
                }
                LinkRow(Lucide.Info, stringResource(R.string.licences), actions.openLicences)
                Divider()
                Row(Modifier.fillMaxWidth().height(50.dp), verticalAlignment = Alignment.CenterVertically) {
                    Label(stringResource(R.string.version), Modifier.weight(1f))
                    Label(BuildConfig.VERSION_NAME, color = Palette.SecondaryText)
                }
            }
        }
        if (BuildConfig.TESTING) {
            item { GroupTitle(R.string.settings_testing) }
            item {
                Card {
                    ToggleRow(
                        stringResource(R.string.preview_pro), settings.previewPro,
                        { v -> actions.update { it.copy(previewPro = v) } },
                    )
                }
            }
        }
    }
}

@Composable
private fun ProCard(isPro: Boolean, onOpen: () -> Unit) {
    Row(
        Modifier
            .then(if (isPro) Modifier else Modifier.pressable(onClick = onOpen))
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF4A3612), Color(0xFF1E1A14))))
            .padding(18.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Lucide.Crown, null, tint = Palette.Pro, size = 28.dp)
        Column(Modifier.weight(1f)) {
            Label(stringResource(R.string.wallzy_pro), type = Type.Button)
            Label(
                stringResource(if (isPro) R.string.pro_active else R.string.pro_hint),
                type = Type.Caption, color = Palette.SecondaryText,
            )
        }
        if (!isPro) Icon(Lucide.ChevronRight, null, tint = Palette.SecondaryText)
    }
}

@Composable
fun GroupTitle(text: Int) = Label(
    stringResource(text), Modifier.padding(start = 6.dp, top = 8.dp).semantics { heading() }, Type.Caption, Palette.SecondaryText,
)

@Composable
fun LinkRow(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, onClick: () -> Unit) {
    Row(
        Modifier.pressable(onClick = onClick).fillMaxWidth().height(50.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, size = 20.dp)
        Label(text, Modifier.weight(1f))
        Icon(Lucide.ChevronRight, null, tint = Palette.SecondaryText, size = 18.dp)
    }
}

@Composable
fun Divider(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(Palette.Separator))

val ClockVisibility.usesLockScreen: Boolean get() = this == ClockVisibility.LOCK || this == ClockVisibility.BOTH

@Composable
fun VisibilitySegments(selected: ClockVisibility, onSelect: (ClockVisibility) -> Unit) = Segments(
    listOf(
        ClockVisibility.HOME to stringResource(R.string.show_home),
        ClockVisibility.LOCK to stringResource(R.string.show_lock),
        ClockVisibility.BOTH to stringResource(R.string.show_both),
        ClockVisibility.HIDDEN to stringResource(R.string.show_never),
    ),
    selected,
    onSelect,
)

@Composable
fun LockHint() = Label(
    stringResource(R.string.lock_hint), Modifier.padding(top = 8.dp), Type.Caption, Palette.SecondaryText,
)
