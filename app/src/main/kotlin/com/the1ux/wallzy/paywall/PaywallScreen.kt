package com.the1ux.wallzy.paywall

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.the1ux.wallzy.R
import com.the1ux.wallzy.common.WallpaperThumb
import com.the1ux.wallzy.domain.ClockSpec
import com.the1ux.wallzy.glass.GlassButton
import com.the1ux.wallzy.glass.GlassIconButton
import com.the1ux.wallzy.glass.GlassScaffold
import com.the1ux.wallzy.glass.Icon
import com.the1ux.wallzy.glass.Label
import com.the1ux.wallzy.glass.Lucide
import com.the1ux.wallzy.glass.OnGlass
import com.the1ux.wallzy.glass.Palette
import com.the1ux.wallzy.glass.Type
import com.the1ux.wallzy.glass.glass

/** Buying and restoring stay disabled until Play Billing is connected, rather than pretending to work. */
@Composable
fun PaywallScreen(onClose: () -> Unit, billingReady: Boolean = false, onBuy: () -> Unit = {}, onRestore: () -> Unit = {}) {
    GlassScaffold(
        content = {
            WallpaperThumb("city-frost", Modifier.fillMaxSize(), ClockSpec(styleId = "clear-stack", centerY = 0.2f))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color(0xCC07080B))))
        },
        controls = {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(12.dp)
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .glass(RoundedCornerShape(38.dp), refraction = 26.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Lucide.Crown, null, tint = Palette.Pro, size = 28.dp)
                    Label(stringResource(R.string.wallzy_pro), Modifier.semantics { heading() }, Type.Title)
                }
                Feature(R.string.pro_feature_wallpapers)
                Feature(R.string.pro_feature_styles)
                Feature(R.string.pro_feature_once)
                OnGlass {
                    GlassButton(
                        stringResource(R.string.unlock_pro), onBuy, Modifier.fillMaxWidth().padding(top = 6.dp),
                        color = Palette.Accent, enabled = billingReady,
                    )
                    GlassButton(stringResource(R.string.restore), onRestore, Modifier.fillMaxWidth(), enabled = billingReady)
                }
                if (!billingReady) {
                    Label(
                        stringResource(R.string.billing_not_ready), Modifier.fillMaxWidth(), Type.Caption,
                        Palette.SecondaryText, TextAlign.Center,
                    )
                }
            }
            GlassIconButton(
                Lucide.X, stringResource(R.string.close), onClose,
                Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp),
            )
        },
    )
}

@Composable
private fun Feature(text: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Lucide.Check, null, tint = Palette.Pro, size = 20.dp)
        Label(stringResource(text))
    }
}
