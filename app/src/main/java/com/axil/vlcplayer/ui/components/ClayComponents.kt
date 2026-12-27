package com.axil.vlcplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.axil.vlcplayer.ui.theme.ClayHighlightLight
import com.axil.vlcplayer.ui.theme.ClayShadowDark
import com.axil.vlcplayer.ui.theme.ClaySurface

/**
 * Sculpted Claymorphism card container:
 * - Soft tinted outer drop shadow
 * - Pillowy diagonal light-to-shade surface gradient
 * - Crisp top-left specular clay rim + soft bottom-right bevel
 */
@Composable
fun ClayCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 26.dp,
    baseColor: Color = ClaySurface,
    highlightColor: Color = ClayHighlightLight,
    shadowColor: Color = ClayShadowDark,
    elevation: Dp = 10.dp,
    onClick: (() -> Unit)? = null,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier

    Box(
        modifier = modifier
            .shadow(
                elevation = elevation,
                shape = shape,
                ambientColor = shadowColor,
                spotColor = shadowColor
            )
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        highlightColor.copy(alpha = 0.92f),
                        baseColor,
                        baseColor.copy(alpha = 0.96f)
                    )
                )
            )
            .border(
                width = 1.5.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        highlightColor.copy(alpha = 0.95f),
                        shadowColor.copy(alpha = 0.35f)
                    )
                ),
                shape = shape
            )
            .then(clickMod),
        contentAlignment = contentAlignment,
        content = content
    )
}

/**
 * Sculpted Claymorphism accent pill button (coral, indigo, etc.).
 */
@Composable
fun ClayAccentPill(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    topColor: Color,
    bottomColor: Color,
    shadowColor: Color = bottomColor,
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .shadow(
                elevation = 10.dp,
                shape = shape,
                ambientColor = shadowColor.copy(alpha = 0.45f),
                spotColor = shadowColor.copy(alpha = 0.55f)
            )
            .clip(shape)
            .background(Brush.verticalGradient(listOf(topColor, bottomColor)))
            .border(
                width = 1.5.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.45f), Color.Black.copy(alpha = 0.12f))
                ),
                shape = shape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content
    )
}
