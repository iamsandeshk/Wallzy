package com.the1ux.wallzy.home

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.the1ux.wallzy.R
import com.the1ux.wallzy.ui.Label
import com.the1ux.wallzy.ui.Palette
import com.the1ux.wallzy.ui.PillButton
import com.the1ux.wallzy.ui.Type

@Composable
fun HomeRoute(onPhoto: (Uri) -> Unit, onDemo: (String) -> Unit, viewModel: HomeViewModel = hiltViewModel()) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri -> uri?.let(onPhoto) }
    HomeScreen(items, { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }, onDemo)
}

@Composable
fun HomeScreen(items: List<DemoItem>, onChoosePhoto: () -> Unit, onDemo: (String) -> Unit) {
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val direction = LocalLayoutDirection.current
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        modifier = Modifier.fillMaxSize().background(Palette.Background),
        contentPadding = PaddingValues(
            start = insets.calculateStartPadding(direction) + 20.dp,
            end = insets.calculateEndPadding(direction) + 20.dp,
            top = insets.calculateTopPadding() + 24.dp,
            bottom = insets.calculateBottomPadding() + 24.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Label(stringResource(R.string.app_name), type = Type.Title)
                Label(
                    stringResource(R.string.home_subtitle),
                    Modifier.padding(top = 4.dp, bottom = 20.dp),
                    color = Palette.SecondaryText,
                )
                PillButton(stringResource(R.string.choose_photo), onChoosePhoto, Modifier.fillMaxWidth(), prominent = true)
                Label(stringResource(R.string.demo_heading), Modifier.padding(top = 32.dp), type = Type.Heading)
            }
        }
        items(items, key = { it.demo.id }) { item ->
            Column(Modifier.clickable(role = Role.Button) { onDemo(item.demo.id) }) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.62f)
                        .clip(RoundedCornerShape(26.dp))
                        .background(Palette.Control),
                ) {
                    item.thumbnail?.let { bitmap ->
                        val image = remember(bitmap) { bitmap.asImageBitmap() }
                        Image(image, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                }
                Label(item.demo.name, Modifier.padding(top = 8.dp, start = 4.dp), type = Type.Button, maxLines = 1)
            }
        }
    }
}
