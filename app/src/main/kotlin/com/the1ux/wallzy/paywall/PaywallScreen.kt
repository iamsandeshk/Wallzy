package com.the1ux.wallzy.paywall

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.the1ux.wallzy.R
import com.the1ux.wallzy.common.WallpaperThumb
import com.the1ux.wallzy.domain.ClockSpec
import com.the1ux.wallzy.domain.ProPlan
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
import com.the1ux.wallzy.glass.rememberGlassHaptics

/** Buying and restoring stay disabled until Play Billing is connected, rather than pretending to work. */
@Composable
fun PaywallScreen(
    onClose: () -> Unit,
    /** Prices as Google Play words them, in the buyer's currency. Empty until billing is connected. */
    prices: Map<ProPlan, String> = emptyMap(),
    onBuy: (ProPlan) -> Unit = {},
    onRestore: () -> Unit = {},
) {
    val billingReady = prices.isNotEmpty()
    var plan by rememberSaveable { mutableStateOf(ProPlan.YEARLY) }
    GlassScaffold(
        content = {
            WallpaperThumb("city-frost", Modifier.fillMaxSize(), ClockSpec(styleId = "kintsugi", centerY = 0.2f))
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
                Feature(R.string.pro_feature_new)
                Row(Modifier.padding(top = 6.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (option in ProPlan.entries) {
                        PlanCard(option, prices[option], option == plan, { plan = option }, Modifier.weight(1f))
                    }
                }
                Label(stringResource(plan.hint), Modifier.fillMaxWidth(), Type.Caption, Palette.SecondaryText, TextAlign.Center)
                OnGlass {
                    GlassButton(
                        stringResource(R.string.unlock_pro), { onBuy(plan) }, Modifier.fillMaxWidth(),
                        color = Palette.Accent, enabled = plan in prices,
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

private val ProPlan.title get() = when (this) {
    ProPlan.YEARLY -> R.string.plan_yearly
    ProPlan.MONTHLY -> R.string.plan_monthly
    ProPlan.LIFETIME -> R.string.plan_lifetime
}

private val ProPlan.hint get() = when (this) {
    ProPlan.YEARLY -> R.string.plan_yearly_hint
    ProPlan.MONTHLY -> R.string.plan_monthly_hint
    ProPlan.LIFETIME -> R.string.plan_lifetime_hint
}

@Composable
private fun PlanCard(plan: ProPlan, price: String?, selected: Boolean, onSelect: () -> Unit, modifier: Modifier) {
    val haptics = rememberGlassHaptics()
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .clip(shape)
            .background(if (selected) Color(0x33FFFFFF) else Color(0x40000000))
            .border(2.dp, if (selected) Color.White else Color.Transparent, shape)
            .selectable(selected, remember { MutableInteractionSource() }, null, role = Role.RadioButton) {
                if (!selected) haptics.tick()
                onSelect()
            }
            .heightIn(min = 72.dp)
            .padding(horizontal = 6.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(if (plan.isSubscription) Lucide.RefreshCw else Lucide.Crown, null, tint = if (selected) Palette.Pro else Palette.SecondaryText, size = 18.dp)
        Label(stringResource(plan.title), type = Type.Button, maxLines = 1)
        if (price != null) Label(price, type = Type.Caption, color = Palette.SecondaryText, maxLines = 1)
    }
}

@Composable
private fun Feature(text: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Lucide.Check, null, tint = Palette.Pro, size = 20.dp)
        Label(stringResource(text))
    }
}
