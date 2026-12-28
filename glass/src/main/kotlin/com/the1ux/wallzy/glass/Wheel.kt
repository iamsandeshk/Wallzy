package com.the1ux.wallzy.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** Values on a wheel: the one that comes to rest in the middle is chosen. */
@Composable
fun WheelPicker(
    values: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    description: String,
    modifier: Modifier = Modifier,
) {
    val list = rememberLazyListState(selected)
    val scope = rememberCoroutineScope()
    val haptics = rememberGlassHaptics()
    val change by rememberUpdatedState(onSelect)
    val current by rememberUpdatedState(selected)
    val rowPx = with(LocalDensity.current) { ROW.toPx() }
    fun middle() = list.firstVisibleItemIndex + (list.firstVisibleItemScrollOffset / rowPx).roundToInt()

    LaunchedEffect(list) { snapshotFlow { middle() }.drop(1).collect { haptics.tick() } }
    LaunchedEffect(list) {
        snapshotFlow { list.isScrollInProgress }.drop(1).collect { moving ->
            if (!moving && middle() != current) change(middle())
        }
    }
    // A wheel at its end must not drag the page along.
    val stop = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) = available

            override suspend fun onPostFling(consumed: Velocity, available: Velocity) = available
        }
    }
    Box(
        modifier.height(ROW * 3).clearAndSetSemantics {
            contentDescription = description
            stateDescription = values.getOrElse(selected) { "" }
            progressBarRangeInfo = ProgressBarRangeInfo(selected.toFloat(), 0f..values.lastIndex.toFloat(), values.size - 2)
            setProgress {
                val to = it.roundToInt().coerceIn(values.indices)
                change(to)
                scope.launch { list.scrollToItem(to) }
                true
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxWidth().height(ROW).background(Palette.Fill, RoundedCornerShape(12.dp)))
        LazyColumn(
            Modifier.fillMaxWidth().height(ROW * 3).nestedScroll(stop),
            list,
            contentPadding = PaddingValues(vertical = ROW),
            flingBehavior = rememberSnapFlingBehavior(list),
        ) {
            items(values.size) { i ->
                Box(
                    Modifier.fillMaxWidth().height(ROW).graphicsLayer {
                        val away = abs(i - list.firstVisibleItemIndex - list.firstVisibleItemScrollOffset / rowPx)
                        alpha = (1f - 0.6f * away).coerceIn(0.15f, 1f)
                        scaleX = (1f - 0.12f * away).coerceIn(0.7f, 1f)
                        scaleY = scaleX
                    },
                    contentAlignment = Alignment.Center,
                ) { Label(values[i], type = Type.Heading, maxLines = 1) }
            }
        }
    }
}

private val ROW = 40.dp
