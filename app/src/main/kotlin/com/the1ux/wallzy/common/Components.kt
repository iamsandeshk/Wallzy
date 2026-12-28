package com.the1ux.wallzy.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.the1ux.wallzy.R
import com.the1ux.wallzy.domain.ClockSpec
import com.the1ux.wallzy.domain.SceneSpec
import com.the1ux.wallzy.domain.Wallpaper
import com.the1ux.wallzy.engine.clock.ClockAssets
import com.the1ux.wallzy.engine.clock.ClockFaceBuilder
import com.the1ux.wallzy.engine.clock.ClockMoment
import com.the1ux.wallzy.engine.image.WallpaperImages
import com.the1ux.wallzy.engine.scene.SceneLayers
import com.the1ux.wallzy.engine.scene.SceneRenderer
import com.the1ux.wallzy.glass.GlassButton
import com.the1ux.wallzy.glass.Icon
import com.the1ux.wallzy.glass.Label
import com.the1ux.wallzy.glass.Lucide
import com.the1ux.wallzy.glass.Palette
import com.the1ux.wallzy.glass.Type
import com.the1ux.wallzy.glass.pressable
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val LocalWallpaperImages = staticCompositionLocalOf<WallpaperImages> { error("No WallpaperImages provided") }

/** A wallpaper's small version. With [clock] it shows the depth effect as well. */
@Composable
fun WallpaperThumb(id: String, modifier: Modifier = Modifier, clock: ClockSpec? = null) {
    val images = LocalWallpaperImages.current
    val context = LocalContext.current
    val layers by produceState<SceneLayers?>(null, id) {
        value = try {
            images.thumbnail(id)
        } catch (_: IOException) {
            null
        }
    }
    val alpha by animateFloatAsState(if (layers == null) 0f else 1f, label = "thumb")
    val renderer = remember { SceneRenderer(context) }
    val moment by currentMoment()
    val scene = remember(clock) { SceneSpec(clock = clock ?: ClockSpec()) }
    Canvas(modifier.background(Palette.Fill).alpha(alpha)) {
        val current = layers ?: return@Canvas
        drawIntoCanvas {
            renderer.draw(
                it.nativeCanvas, size.width.toInt(), size.height.toInt(), current, scene, moment,
                clockAlpha = if (clock == null) 0f else 1f,
            )
        }
    }
}

/** A clock face on its own, drawn off the main thread. */
@Composable
fun ClockThumb(spec: ClockSpec, moment: ClockMoment, modifier: Modifier = Modifier, widthPx: Int = 260) {
    val context = LocalContext.current
    val face by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, spec, moment, widthPx) {
        value = withContext(Dispatchers.Default) {
            ClockFaceBuilder(ClockAssets.get(context)).build(spec, moment, widthPx).behind?.asImageBitmap()
        }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        face?.let {
            androidx.compose.foundation.Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
    }
}

@Composable
fun ProBadge(modifier: Modifier = Modifier) {
    Row(
        modifier
            .background(Color(0xD9141519), CircleShape)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Lucide.Crown, null, tint = Palette.Pro, size = 13.dp)
        Label(stringResource(R.string.pro), type = Type.Tab, color = Palette.Pro)
    }
}

@Composable
fun WallpaperCard(
    wallpaper: Wallpaper,
    favourite: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    clock: ClockSpec? = null,
    corner: Dp = 26.dp,
) {
    Box(
        modifier
            .pressable(onClick = onOpen)
            .clip(RoundedCornerShape(corner))
            .semantics(mergeDescendants = true) { contentDescription = wallpaper.name },
    ) {
        WallpaperThumb(wallpaper.id, Modifier.fillMaxSize(), clock)
        if (wallpaper.isPro) ProBadge(Modifier.align(Alignment.TopStart).padding(10.dp))
        if (favourite) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(10.dp).size(28.dp).background(Color(0xD9141519), CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(Lucide.Heart, stringResource(R.string.favourite), tint = Palette.Danger, size = 15.dp) }
        }
    }
}

/** Screen padding that keeps content clear of system bars and the floating tab bar. */
@Composable
fun screenPadding(top: Dp = 20.dp, bottom: Dp = 28.dp): PaddingValues {
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val direction = LocalLayoutDirection.current
    return PaddingValues(
        start = insets.calculateStartPadding(direction) + 20.dp,
        end = insets.calculateEndPadding(direction) + 20.dp,
        top = insets.calculateTopPadding() + top,
        bottom = insets.calculateBottomPadding() + bottom,
    )
}

@Composable
fun WallpaperGrid(
    wallpapers: List<Wallpaper>,
    favourites: List<String>,
    onOpen: (Wallpaper) -> Unit,
    padding: PaddingValues,
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit = {},
    empty: (@Composable () -> Unit)? = null,
) {
    LazyVerticalGrid(
        GridCells.Adaptive(150.dp),
        modifier.fillMaxSize(),
        contentPadding = padding,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { header() }
        if (wallpapers.isEmpty() && empty != null) item(span = { GridItemSpan(maxLineSpan) }) { empty() }
        items(wallpapers, key = { it.id }) {
            WallpaperCard(it, it.id in favourites, { onOpen(it) }, Modifier.animateItem().fillMaxWidth().aspectRatio(0.56f))
        }
    }
}

@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier, subtitle: String? = null) {
    Column(modifier.padding(bottom = 6.dp)) {
        Label(text, Modifier.semantics { heading() }, Type.Large)
        subtitle?.let { Label(it, Modifier.padding(top = 2.dp), color = Palette.SecondaryText) }
    }
}

/** Empty, error and "nothing here yet" states. */
@Composable
fun Notice(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 72.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, Modifier.padding(bottom = 6.dp), tint = Palette.SecondaryText, size = 40.dp)
        Label(title, type = Type.Heading, align = TextAlign.Center)
        Label(message, color = Palette.SecondaryText, align = TextAlign.Center)
        action?.let { GlassButton(it, onAction, Modifier.padding(top = 10.dp)) }
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Palette.Card)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        content = content,
    )
}
