package com.the1ux.wallzy.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.the1ux.wallzy.R
import com.the1ux.wallzy.common.CollapsingTitle
import com.the1ux.wallzy.common.LocalPageSettled
import com.the1ux.wallzy.common.Notice
import com.the1ux.wallzy.common.ScreenTitle
import com.the1ux.wallzy.common.WallpaperGrid
import com.the1ux.wallzy.common.forTitle
import com.the1ux.wallzy.common.screenPadding
import com.the1ux.wallzy.domain.Wallpaper
import com.the1ux.wallzy.domain.search
import com.the1ux.wallzy.glass.GlassChip
import com.the1ux.wallzy.glass.GlassIconButton
import com.the1ux.wallzy.glass.GlassScaffold
import com.the1ux.wallzy.glass.Icon
import com.the1ux.wallzy.glass.Label
import com.the1ux.wallzy.glass.Lucide
import com.the1ux.wallzy.glass.OnGlass
import com.the1ux.wallzy.glass.Palette
import com.the1ux.wallzy.glass.Type
import com.the1ux.wallzy.glass.glass
import com.the1ux.wallzy.glass.textStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun CategoryScreen(name: String, state: LibraryState, onOpen: (Wallpaper) -> Unit, onBack: () -> Unit) {
    val grid = rememberLazyGridState()
    val scroll = remember(grid) { grid.forTitle() }
    GlassScaffold(
        content = {
            WallpaperGrid(
                state.wallpapers.filter { it.category == name }, state.favouriteIds, onOpen,
                screenPadding(top = 76.dp),
                header = { ScreenTitle(scroll) },
                grid = grid,
            )
        },
        controls = {
            CollapsingTitle(name, scroll, besideBack = true)
            BackButton(onBack)
        },
    )
}

@Composable
fun BackButton(onBack: () -> Unit, modifier: Modifier = Modifier) {
    GlassIconButton(
        Lucide.ChevronLeft, stringResource(R.string.back), onBack,
        modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    state: LibraryState,
    onOpen: (Wallpaper) -> Unit,
    onBack: () -> Unit,
    initialQuery: String = "",
) {
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    val results = remember(query, state.wallpapers) { state.wallpapers.search(query) }
    val suggestions = remember(state.wallpapers) {
        val tags = state.wallpapers.flatMap { it.tags }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
        val categories = state.wallpapers.map { it.category }.distinct()
        // "Machine" next to "Machines" would only repeat it.
        categories + tags.filter { tag -> categories.none { it.startsWith(tag.key, ignoreCase = true) } }.take(8).map { it.key.replaceFirstChar(Char::uppercase) }
    }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    // The keyboard waits for the page, so the two don't move at once.
    val settled = LocalPageSettled.current
    LaunchedEffect(settled) { if (settled && query.isEmpty()) focus.requestFocus() }

    GlassScaffold(
        Modifier.imePadding(),
        content = {
            WallpaperGrid(
                results, state.favouriteIds, onOpen, screenPadding(top = 84.dp),
                header = {
                    if (query.isBlank()) {
                        Column {
                            Label(stringResource(R.string.search), Modifier.padding(bottom = 6.dp).semantics { heading() }, Type.Large)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                for (word in suggestions) GlassChip(word, false, { query = word })
                            }
                        }
                    }
                },
                empty = {
                    if (query.isNotBlank()) {
                        Notice(
                            Lucide.Search,
                            stringResource(R.string.search_empty_title, query.trim()),
                            stringResource(R.string.search_empty),
                        )
                    }
                },
            )
        },
        controls = {
            Row(
                Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GlassIconButton(Lucide.ChevronLeft, stringResource(R.string.back), onBack, size = 52.dp)
                Row(
                    Modifier.weight(1f).height(52.dp).glass(CircleShape, refraction = 14.dp).padding(start = 16.dp, end = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Lucide.Search, null, tint = Palette.SecondaryText, size = 20.dp)
                    val hint = stringResource(R.string.search_hint)
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) Label(hint, color = Palette.SecondaryText, maxLines = 1)
                        BasicTextField(
                            query,
                            { query = it.take(60) },
                            Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = hint },
                            singleLine = true,
                            textStyle = textStyle(Type.Body),
                            cursorBrush = SolidColor(Palette.Accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                        )
                    }
                    if (query.isNotEmpty()) {
                        OnGlass { GlassIconButton(Lucide.X, stringResource(R.string.clear), { query = "" }, size = 44.dp) }
                    }
                }
            }
        },
    )
}

@Composable
fun LicencesScreen(onBack: () -> Unit) {
    val list = rememberLazyListState()
    val scroll = remember(list) { list.forTitle() }
    val context = LocalContext.current
    val texts by produceState(emptyList<String>()) {
        value = withContext(Dispatchers.IO) {
            val names = listOf("licenses/libraries.txt", "licenses/lucide.txt", "fonts/Inter-OFL.txt", "fonts/clock-OFL.txt")
            // Split so that a long licence scrolls as many short items.
            names.flatMap { name -> context.assets.open(name).bufferedReader().use { it.readText() }.split("\n\n") }
        }
    }
    GlassScaffold(
        content = {
            LazyColumn(
                Modifier.fillMaxSize(),
                list,
                contentPadding = screenPadding(top = 76.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { ScreenTitle(scroll) }
                items(texts.size) { Label(texts[it].trim(), type = Type.Caption, color = Palette.SecondaryText) }
            }
        },
        controls = {
            CollapsingTitle(stringResource(R.string.licences), scroll, besideBack = true)
            BackButton(onBack)
        },
    )
}
