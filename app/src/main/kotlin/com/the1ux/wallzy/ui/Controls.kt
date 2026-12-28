package com.the1ux.wallzy.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

// Plain stand-ins for Phase 1. The glass versions in Phase 3 replace these behind the same calls.

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    prominent: Boolean = false,
    enabled: Boolean = true,
    /** Opaque enough to read when the button floats over a wallpaper. */
    overImage: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, spring(0.55f, 700f), label = "press")
    Box(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .alpha(if (enabled) 1f else 0.4f)
            .clip(CircleShape)
            .background(
                when {
                    prominent -> Palette.Accent
                    overImage -> Palette.Panel
                    else -> Palette.Control
                },
            )
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Label(text, type = Type.Button, align = TextAlign.Center, maxLines = 2)
    }
}

@Composable
fun ToggleRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    val haptics = LocalHapticFeedback.current
    val position by animateFloatAsState(if (checked) 1f else 0f, spring(0.7f, 600f), label = "toggle")
    val track by animateColorAsState(if (checked) Palette.Accent else Palette.Control, label = "track")
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .toggleable(checked, remember { MutableInteractionSource() }, null, enabled, Role.Switch) {
                haptics.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                onChange(it)
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(text, Modifier.weight(1f).padding(end = 12.dp))
        Box(
            Modifier.size(52.dp, 32.dp).drawBehind {
                drawRoundRect(track, cornerRadius = CornerRadius(size.height / 2))
                val r = size.height / 2 - 3.dp.toPx()
                val start = size.height / 2
                drawCircle(Color.White, r, Offset(start + (size.width - 2 * start) * position, size.height / 2))
            },
        )
    }
}

/** A labelled slider over 0..1. */
@Composable
fun SliderRow(text: String, value: Float, onChange: (Float) -> Unit, enabled: Boolean = true) {
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    Row(
        Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.4f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(text, Modifier.weight(0.42f).padding(end = 12.dp))
        Box(
            Modifier
                .weight(0.58f)
                .height(48.dp)
                .semantics {
                    contentDescription = text
                    progressBarRangeInfo = ProgressBarRangeInfo(current, 0f..1f)
                    if (enabled) {
                        setProgress {
                            change(it.coerceIn(0f, 1f))
                            true
                        }
                    }
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    val inset = 14.dp.toPx()
                    fun at(x: Float) = ((x - inset) / (size.width - 2 * inset)).coerceIn(0f, 1f)
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        // Waiting for horizontal movement leaves vertical drags to the scrolling panel.
                        val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { c, _ -> c.consume() }
                        if (drag != null) {
                            change(at(drag.position.x))
                            horizontalDrag(drag.id) {
                                it.consume()
                                change(at(it.position.x))
                            }
                        } else if (currentEvent.changes.none { it.isConsumed }) {
                            change(at(down.position.x))
                        }
                    }
                }
                .drawBehind {
                    val r = 14.dp.toPx()
                    val h = 6.dp.toPx()
                    val top = size.height / 2 - h / 2
                    val x = r + (size.width - 2 * r) * value.coerceIn(0f, 1f)
                    drawRoundRect(Palette.Control, Offset(0f, top), Size(size.width, h), CornerRadius(h / 2))
                    drawRoundRect(Palette.Accent, Offset(0f, top), Size(x, h), CornerRadius(h / 2))
                    drawCircle(Color.White, r, Offset(x, size.height / 2))
                },
        )
    }
}

@Composable
fun <T> Segments(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    val index = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val position by animateFloatAsState(index.toFloat(), spring(0.75f, 500f), label = "segment")
    Row(
        modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(Palette.Control)
            .drawBehind {
                val inset = 3.dp.toPx()
                val w = size.width / options.size
                val h = size.height - 2 * inset
                drawRoundRect(
                    Color(0x4DFFFFFF),
                    Offset(w * position + inset, inset),
                    Size(w - 2 * inset, h),
                    CornerRadius(h / 2),
                )
            }
            .selectableGroup(),
    ) {
        for ((value, label) in options) {
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .selectable(value == selected, remember { MutableInteractionSource() }, null, role = Role.RadioButton) {
                        if (value != selected) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onSelect(value)
                    }
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Label(label, type = Type.Button, maxLines = 1)
            }
        }
    }
}
