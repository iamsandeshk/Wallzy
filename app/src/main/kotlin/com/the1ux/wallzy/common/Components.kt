package com.the1ux.wallzy.common

import android.util.LruCache
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.the1ux.wallzy.R
import com.the1ux.wallzy.domain.ClockSpec
import com.the1ux.wallzy.domain.FavouriteLook
import com.the1ux.wallzy.domain.SceneSpec
import com.the1ux.wallzy.domain.Wallpaper
import com.the1ux.wallzy.engine.clock.ClockAssets
import com.the1ux.wallzy.engine.clock.ClockFaceBuilder
import com.the1ux.wallzy.engine.clock.ClockMoment
import com.the1ux.wallzy.engine.image.LookImages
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
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val LocalWallpaperImages = staticCompositionLocalOf<WallpaperImages> { error("No WallpaperImages provided") }

/** Small versions of saved looks. */
val LocalLookImages = staticCompositionLocalOf<LookImages> { error("No LookImages provided") }

/** A wallpaper's small version. With [clock] it shows the depth effect as well. */
@Composable
fun WallpaperThumb(id: String, modifier: Modifier = Modifier, clock: ClockSpec? = null) {
    val images = LocalWallpaperImages.current
    SceneThumb(id, clock?.let { SceneSpec(clock = it) }, modifier, images.cachedThumbnail(id)) { images.thumbnail(id) }
}

@Composable
fun LookThumb(look: FavouriteLook, modifier: Modifier = Modifier) {
    val images = LocalLookImages.current
    SceneThumb(look, look.scene, modifier, images.cachedThumbnail(look)) { images.thumbnail(look) }
}

/** Without a [scene] only the picture is drawn. A [cached] picture shows at once, others fade in. */
@Composable
private fun SceneThumb(
    key: Any,
    scene: SceneSpec?,
    modifier: Modifier,
    cached: SceneLayers?,
    load: suspend () -> SceneLayers,
) {
    val context = LocalContext.current
    val layers by produceState(cached, key) {
        if (cached != null) return@produceState
        value = try {
            load()
        } catch (_: IOException) {
            null
        }
    }
    val alpha by animateFloatAsState(if (layers == null) 0f else 1f, label = "thumb")
    val moment by currentMoment()
    val picture = modifier.background(Palette.Fill).graphicsLayer { this.alpha = alpha }
    if (scene != null) {
        val smooth = rememberSmoothScene(layers, scene, moment)
        Canvas(picture.then(smooth.measure)) { with(smooth) { draw() } }
        return
    }
    val renderer = remember { SceneRenderer(context, sceneCache) }
    Canvas(picture) {
        val current = layers ?: return@Canvas
        drawIntoCanvas {
            renderer.draw(
                it.nativeCanvas, size.width.toInt(), size.height.toInt(), current, SceneSpec(), moment, clockAlpha = 0f,
            )
        }
    }
}

/** Lets go of clocks that are quick to draw again, while the app is out of sight. */
fun releaseClocks() {
    faces.evictAll()
    sceneCache.clear()
}

/** Clock faces already drawn, so that lists don't fill in again each time they open. */
private val faces = object : LruCache<Any, ImageBitmap>(12 * 1024) {
    override fun sizeOf(key: Any, value: ImageBitmap) = value.width * value.height * 4 / 1024
}

/** A clock face on its own, drawn off the main thread. */
@Composable
fun ClockThumb(spec: ClockSpec, moment: ClockMoment, modifier: Modifier = Modifier, widthPx: Int = 260) {
    val context = LocalContext.current
    val key = listOf(spec, moment.time.truncatedTo(ChronoUnit.MINUTES), moment.is24Hour, moment.locale, widthPx)
    var face by remember { mutableStateOf(faces.get(key)) }
    LaunchedEffect(key) {
        face = faces.get(key) ?: withContext(Dispatchers.Default) {
            ClockFaceBuilder(ClockAssets.get(context)).build(spec, moment, widthPx).behind?.apply { prepareToDraw() }?.asImageBitmap()
        }?.also { faces.put(key, it) }
    }
    val alpha by animateFloatAsState(if (face == null) 0f else 1f, label = "face")
    Box(modifier, contentAlignment = Alignment.Center) {
        face?.let {
            Image(it, null, Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha }, contentScale = ContentScale.Fit)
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
    val hero = LocalHero.current
    var place by remember { mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy()) }
    Box(
        modifier
            .onPlaced { place = it }
            .pressable {
                hero.origin = place?.takeIf { it.isAttached }?.let { Rect(it.positionInRoot(), it.size.toSize()) }
                onOpen()
            }
            .clip(RoundedCornerShape(corner))
            .semantics(mergeDescendants = true) { contentDescription = wallpaper.name },
    ) {
        WallpaperThumb(wallpaper.id, Modifier.fillMaxSize(), clock)
        if (wallpaper.isPro) ProBadge(Modifier.align(Alignment.TopStart).padding(10.dp))
        if (favourite) FavouriteBadge(Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun FavouriteBadge(modifier: Modifier) {
    Box(
        modifier.padding(10.dp).size(28.dp).background(Color(0xD9141519), CircleShape),
        contentAlignment = Alignment.Center,
    ) { Icon(Lucide.Heart, stringResource(R.string.favourite), tint = Palette.Danger, size = 15.dp) }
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
    grid: LazyGridState = rememberLazyGridState(),
) {
    LazyVerticalGrid(
        GridCells.Adaptive(150.dp),
        modifier.fillMaxSize(),
        grid,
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

/** The room a [CollapsingTitle] takes at the top of its page. The [subtitle] fades as soon as [scroll] moves. */
@Composable
fun ScreenTitle(scroll: TitleScroll, modifier: Modifier = Modifier, subtitle: String? = null) {
    Column(modifier.padding(bottom = 6.dp)) {
        Label("", Modifier.clearAndSetSemantics { }, Type.Large)
        subtitle?.let {
            Label(
                it,
                Modifier.padding(top = 2.dp).graphicsLayer { alpha = (1f - scroll.pixels / 16.dp.toPx()).coerceIn(0f, 1f) },
                color = Palette.SecondaryText,
            )
        }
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
