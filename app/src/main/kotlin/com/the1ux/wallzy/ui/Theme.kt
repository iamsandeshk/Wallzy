package com.the1ux.wallzy.ui

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.the1ux.wallzy.engine.scene.SceneRenderer

object Palette {
    val Background = Color(0xFF0B0C10)
    val Panel = Color(0xF0171920)
    val Control = Color(0x24FFFFFF)
    val Text = Color(0xFFF7F7FA)
    val SecondaryText = Color(0xB8EBEBF5)
    val Accent = Color(0xFF2F7DF6)
    val Mask = Color(0xFFFF2D6F)
}

enum class Type(val size: Float, val weight: Int, val line: Float) {
    Title(34f, 700, 41f),
    Heading(20f, 600, 25f),
    Body(16f, 450, 22f),
    Button(16f, 600, 21f),
    Caption(13f, 450, 18f),
}

@OptIn(ExperimentalTextApi::class)
@Composable
fun interFamily(): FontFamily {
    val assets = LocalContext.current.assets
    return remember(assets) {
        FontFamily(
            listOf(450, 600, 700).map {
                Font(
                    SceneRenderer.INTER_ASSET,
                    assets,
                    FontWeight(it),
                    variationSettings = FontVariation.Settings(FontVariation.weight(it)),
                )
            },
        )
    }
}

@Composable
fun Label(
    text: String,
    modifier: Modifier = Modifier,
    type: Type = Type.Body,
    color: Color = Palette.Text,
    align: TextAlign = TextAlign.Start,
    maxLines: Int = Int.MAX_VALUE,
) {
    BasicText(
        text = text,
        modifier = modifier,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        style = TextStyle(
            color = color,
            fontSize = type.size.sp,
            lineHeight = type.line.sp,
            fontWeight = FontWeight(type.weight),
            fontFamily = interFamily(),
            textAlign = align,
        ),
    )
}
