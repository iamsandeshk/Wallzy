package com.the1ux.wallzy.auto

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.the1ux.wallzy.R
import com.the1ux.wallzy.common.Card
import com.the1ux.wallzy.common.CollapsingTitle
import com.the1ux.wallzy.common.ScreenTitle
import com.the1ux.wallzy.common.WallpaperSetter
import com.the1ux.wallzy.common.forTitle
import com.the1ux.wallzy.common.screenPadding
import com.the1ux.wallzy.common.wallpaperIsActive
import com.the1ux.wallzy.domain.AutoChange
import com.the1ux.wallzy.domain.AutoChangeRepository
import com.the1ux.wallzy.domain.AutoChangeStatus
import com.the1ux.wallzy.domain.ChangeEvery
import com.the1ux.wallzy.domain.ChangeProblem
import com.the1ux.wallzy.domain.ChangeSource
import com.the1ux.wallzy.domain.FavouritesRepository
import com.the1ux.wallzy.domain.LooksRepository
import com.the1ux.wallzy.domain.nextDue
import com.the1ux.wallzy.domain.nowHere
import com.the1ux.wallzy.engine.change.PhotoFolder
import com.the1ux.wallzy.engine.change.WallpaperRotator
import com.the1ux.wallzy.glass.GlassButton
import com.the1ux.wallzy.glass.GlassChip
import com.the1ux.wallzy.glass.GlassScaffold
import com.the1ux.wallzy.glass.GlassToast
import com.the1ux.wallzy.glass.Icon
import com.the1ux.wallzy.glass.Label
import com.the1ux.wallzy.glass.Lucide
import com.the1ux.wallzy.glass.Palette
import com.the1ux.wallzy.glass.Segments
import com.the1ux.wallzy.glass.ToggleRow
import com.the1ux.wallzy.glass.Type
import com.the1ux.wallzy.glass.WheelPicker
import com.the1ux.wallzy.glass.pressable
import com.the1ux.wallzy.glass.rememberGlassHaptics
import com.the1ux.wallzy.main.BackButton
import com.the1ux.wallzy.main.Divider
import com.the1ux.wallzy.main.GroupTitle
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FolderInfo(val name: String?, val pictures: Int)

data class AutoChangeState(
    val config: AutoChange = AutoChange(),
    val status: AutoChangeStatus = AutoChangeStatus(),
    val favourites: Int = 0,
    /** Null while reading it, or when it cannot be read. */
    val folder: FolderInfo? = null,
    val folderUnreadable: Boolean = false,
    val changing: Boolean = false,
)

@HiltViewModel
class AutoChangeViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val auto: AutoChangeRepository,
    private val rotator: WallpaperRotator,
    private val photos: PhotoFolder,
    favourites: FavouritesRepository,
    looks: LooksRepository,
) : ViewModel() {
    private val changing = MutableStateFlow(false)

    /** Set once a change that was asked for has finished: a problem, or null for success. */
    val finished = MutableStateFlow<Result<ChangeProblem?>?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val folder = auto.config.map { it.folder }.distinctUntilChanged().mapLatest { uri ->
        try {
            uri?.toUri()?.let { Result.success(FolderInfo(photos.name(it), photos.pictures(it).size)) }
        } catch (e: IOException) {
            Result.failure(e)
        }
    }

    val state = combine(
        combine(auto.config, auto.status, ::Pair), favourites.ids, looks.looks, folder, changing,
    ) { (config, status), ids, saved, folder, busy ->
        AutoChangeState(
            config, status, ids.size + saved.size, folder?.getOrNull(), folder?.isFailure == true, busy,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AutoChangeState())

    fun update(change: (AutoChange) -> AutoChange) {
        viewModelScope.launch { auto.update(change) }
    }

    /** Keeps access after a restart, and gives up access to the folder used before. */
    fun useFolder(uri: Uri) {
        val resolver = context.contentResolver
        try {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: SecurityException) {
            // Some file managers only lend the folder until the phone restarts.
        }
        for (old in resolver.persistedUriPermissions) {
            if (old.uri != uri) resolver.releasePersistableUriPermission(old.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        update { it.copy(source = ChangeSource.FOLDER, folder = uri.toString()) }
    }

    fun changeNow() {
        if (!changing.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            try {
                finished.value = Result.success(rotator.change())
            } finally {
                changing.update { false }
            }
        }
    }
}

data class AutoChangeActions(
    val onBack: () -> Unit = {},
    val update: ((AutoChange) -> AutoChange) -> Unit = {},
    val chooseFolder: () -> Unit = {},
    val changeNow: () -> Unit = {},
    val setWallpaper: () -> Unit = {},
)

@Composable
fun AutoChangeRoute(onBack: () -> Unit, viewModel: AutoChangeViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val finished by viewModel.finished.collectAsStateWithLifecycle()
    val active = wallpaperIsActive()
    var message by remember { mutableStateOf<Int?>(null) }
    val picker = rememberLauncherForActivityResult(OpenDocumentTree()) { if (it != null) viewModel.useFolder(it) }
    LaunchedEffect(finished) {
        val result = finished ?: return@LaunchedEffect
        viewModel.finished.value = null
        message = when (result.getOrNull()) {
            ChangeProblem.EMPTY -> R.string.auto_problem_empty
            ChangeProblem.UNREADABLE -> R.string.auto_problem_unreadable
            null -> when {
                active -> R.string.wallpaper_updated
                WallpaperSetter.openPicker(context) -> null
                else -> R.string.picker_missing
            }
        }
    }
    LaunchedEffect(message) {
        if (message != null) {
            delay(3500)
            message = null
        }
    }
    AutoChangeScreen(
        state, active, message,
        AutoChangeActions(
            onBack, viewModel::update,
            chooseFolder = {
                try {
                    picker.launch(state.config.folder?.toUri())
                } catch (_: ActivityNotFoundException) {
                    message = R.string.auto_folder_picker_missing
                }
            },
            changeNow = viewModel::changeNow,
            setWallpaper = { if (!WallpaperSetter.openPicker(context)) message = R.string.picker_missing },
        ),
    )
}

@Composable
fun AutoChangeScreen(state: AutoChangeState, wallpaperActive: Boolean, message: Int?, actions: AutoChangeActions) {
    val config = state.config
    val list = rememberLazyListState()
    val scroll = remember(list) { list.forTitle() }
    GlassScaffold(
        content = {
            LazyColumn(
                Modifier.fillMaxSize(),
                list,
                contentPadding = screenPadding(top = 76.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { ScreenTitle(scroll) }
                item {
                    Card {
                        ToggleRow(stringResource(R.string.auto_title), config.enabled, { on -> actions.update { it.copy(enabled = on) } })
                    }
                }
                if (config.enabled && !wallpaperActive) {
                    item {
                        Card {
                            Caption(R.string.auto_inactive, Modifier.padding(vertical = 6.dp))
                            GlassButton(
                                stringResource(R.string.set_wallpaper), actions.setWallpaper,
                                Modifier.fillMaxWidth().padding(vertical = 6.dp), color = Palette.Accent,
                            )
                        }
                    }
                }
                item { GroupTitle(R.string.auto_source) }
                item { SourceCard(state, actions) }
                item { GroupTitle(R.string.auto_when) }
                item { ScheduleCard(config, actions.update) }
                item {
                    Card {
                        ToggleRow(stringResource(R.string.auto_shuffle), config.shuffle, { on -> actions.update { it.copy(shuffle = on) } })
                        if (config.source == ChangeSource.FOLDER) {
                            Divider()
                            ToggleRow(
                                stringResource(R.string.auto_new_clock), config.newClock,
                                { on -> actions.update { it.copy(newClock = on) } },
                            )
                        }
                    }
                }
                item { Footer(state, actions.changeNow) }
            }
        },
        controls = {
            CollapsingTitle(stringResource(R.string.auto_group), scroll, besideBack = true)
            BackButton(actions.onBack)
            GlassToast(
                message?.let { stringResource(it) },
                Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 80.dp),
            )
        },
    )
}

@Composable
private fun Caption(@StringRes text: Int, modifier: Modifier = Modifier) =
    Label(stringResource(text), modifier, Type.Caption, Palette.SecondaryText)

@Composable
private fun SourceCard(state: AutoChangeState, actions: AutoChangeActions) = Card {
    Segments(
        listOf(
            ChangeSource.FAVOURITES to stringResource(R.string.auto_favourites),
            ChangeSource.FOLDER to stringResource(R.string.auto_folder),
        ),
        state.config.source,
        { source -> actions.update { it.copy(source = source) } },
        Modifier.padding(vertical = 6.dp),
    )
    if (state.config.source == ChangeSource.FAVOURITES) {
        Label(
            if (state.favourites == 0) stringResource(R.string.auto_no_favourites)
            else pluralStringResource(R.plurals.auto_favourites_count, state.favourites, state.favourites),
            Modifier.padding(vertical = 6.dp), Type.Caption, Palette.SecondaryText,
        )
        return@Card
    }
    Row(
        Modifier.pressable(onClick = actions.chooseFolder).fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Lucide.Images, null, size = 20.dp)
        Column(Modifier.weight(1f)) {
            Label(state.folder?.name ?: stringResource(R.string.auto_pick_folder))
            Label(
                when {
                    state.folderUnreadable -> stringResource(R.string.auto_folder_unreadable)
                    state.folder != null -> pluralStringResource(R.plurals.auto_pictures, state.folder.pictures, state.folder.pictures)
                    else -> stringResource(R.string.auto_folder_hint)
                },
                type = Type.Caption,
                color = if (state.folderUnreadable) Palette.Danger else Palette.SecondaryText,
            )
        }
        Icon(Lucide.ChevronRight, null, tint = Palette.SecondaryText, size = 18.dp)
    }
}

private val MINUTES = listOf(15, 30, 60, 120, 180, 360, 720)
private val DAYS = listOf(1, 2, 3, 4, 5, 7, 14, 30)

@Composable
private fun ScheduleCard(config: AutoChange, update: ((AutoChange) -> AutoChange) -> Unit) = Card {
    Segments(
        listOf(
            ChangeEvery.HOURS to stringResource(R.string.auto_hours),
            ChangeEvery.DAYS to stringResource(R.string.auto_days),
            ChangeEvery.WEEK to stringResource(R.string.auto_week),
        ),
        config.every,
        { every -> update { it.copy(every = every) } },
        Modifier.padding(vertical = 6.dp),
    )
    when (config.every) {
        ChangeEvery.HOURS -> Choices(MINUTES, config.minutes, { minutes -> update { it.copy(minutes = minutes) } }) {
            if (it < 60) pluralStringResource(R.plurals.auto_n_minutes, it, it)
            else pluralStringResource(R.plurals.auto_n_hours, it / 60, it / 60)
        }
        ChangeEvery.DAYS -> Choices(DAYS, config.days, { days -> update { it.copy(days = days) } }) {
            pluralStringResource(R.plurals.auto_n_days, it, it)
        }
        ChangeEvery.WEEK -> Weekdays(config.weekdays) { days -> update { it.copy(weekdays = days) } }
    }
    if (config.every != ChangeEvery.HOURS) {
        Divider(Modifier.padding(top = 4.dp))
        TimeRow(config.minuteOfDay) { minute -> update { it.copy(minuteOfDay = minute) } }
    }
}

@Composable
private fun Choices(options: List<Int>, selected: Int, onSelect: (Int) -> Unit, name: @Composable (Int) -> String) =
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(options, key = { it }) { GlassChip(name(it), it == selected, { onSelect(it) }) }
    }

@Composable
private fun Weekdays(selected: Set<DayOfWeek>, onChange: (Set<DayOfWeek>) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val first = WeekFields.of(locale).firstDayOfWeek
    val haptics = rememberGlassHaptics()
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        for (day in (0L..6L).map(first::plus)) {
            val on = day in selected
            Box(
                Modifier
                    .weight(1f)
                    .height(48.dp)
                    .toggleable(on, remember { MutableInteractionSource() }, null, role = Role.Checkbox) {
                        // One day always stays chosen, or nothing would ever change.
                        val next = if (it) selected + day else selected - day
                        if (next.isNotEmpty()) {
                            haptics.toggle(it)
                            onChange(next)
                        }
                    }
                    .semantics { contentDescription = day.getDisplayName(TextStyle.FULL_STANDALONE, locale) },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(38.dp).background(if (on) Palette.Accent else Palette.Fill, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Label(
                        day.getDisplayName(TextStyle.NARROW_STANDALONE, locale),
                        Modifier.clearAndSetSemantics { }, Type.Button,
                        if (on) Color.White else Palette.SecondaryText,
                    )
                }
            }
        }
    }
}

@Composable
private fun TimeRow(minuteOfDay: Int, onChange: (Int) -> Unit) {
    val context = LocalContext.current
    val is24Hour = DateFormat.is24HourFormat(context)
    val locale = LocalConfiguration.current.locales[0]
    fun show(minute: Int, pattern: String) =
        LocalTime.of(minute / 60, minute % 60).format(DateTimeFormatter.ofPattern(pattern, locale))
    var open by rememberSaveable { mutableStateOf(false) }
    Row(
        Modifier.pressable { open = !open }.fillMaxWidth().height(50.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(stringResource(R.string.auto_time), Modifier.weight(1f))
        Label(
            show(minuteOfDay, if (is24Hour) "HH:mm" else "h:mm a"),
            Modifier.background(Palette.Fill, CircleShape).padding(horizontal = 14.dp, vertical = 6.dp), Type.Button,
        )
    }
    AnimatedVisibility(open) {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WheelPicker(
                (0..23).map { show(it * 60, if (is24Hour) "HH" else "h a") },
                minuteOfDay / 60, { onChange(it * 60 + minuteOfDay % 60) },
                stringResource(R.string.auto_hour), Modifier.weight(1f),
            )
            WheelPicker(
                (0..59 step MINUTE_STEP).map { show(it, "mm") },
                minuteOfDay % 60 / MINUTE_STEP, { onChange(minuteOfDay / 60 * 60 + it * MINUTE_STEP) },
                stringResource(R.string.auto_minute), Modifier.weight(1f),
            )
        }
    }
}

private const val MINUTE_STEP = 5

@Composable
private fun Footer(state: AutoChangeState, onChangeNow: () -> Unit) {
    val context = LocalContext.current
    val next = remember(state.config, state.status) { state.config.nextDue(state.status, nowHere()) }
    Column(Modifier.padding(horizontal = 6.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val problem = state.status.problem
        if (state.config.enabled && problem != null) {
            Label(
                stringResource(
                    if (problem == ChangeProblem.EMPTY) R.string.auto_problem_empty else R.string.auto_problem_unreadable,
                ),
                type = Type.Caption, color = Palette.Danger,
            )
        }
        next?.let {
            val flags = DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY or
                DateUtils.FORMAT_ABBREV_ALL
            val text = DateUtils.formatDateTime(context, it.toInstant().toEpochMilli(), flags)
            Label(stringResource(R.string.auto_next, text), type = Type.Caption)
        }
        Caption(R.string.auto_hint)
        GlassButton(
            stringResource(if (state.changing) R.string.auto_changing else R.string.auto_change_now),
            onChangeNow, Modifier.fillMaxWidth(), icon = Lucide.RefreshCw, enabled = !state.changing,
        )
    }
}
