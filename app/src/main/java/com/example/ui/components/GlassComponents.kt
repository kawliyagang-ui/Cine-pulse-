package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.LocalScarletGlass

@Composable
fun LuxuryBackdropContainer(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val glass = LocalScarletGlass.current
    val baseColor = MaterialTheme.colorScheme.background

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseColor)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_luxury_backdrop),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .alpha(if (glass.isDark) 0.42f else 0.14f)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                glass.accent.primary.copy(alpha = if (glass.isDark) 0.24f else 0.12f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.85f, size.height * 0.12f),
                            radius = size.maxDimension * 0.65f
                        )
                    )
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                baseColor.copy(alpha = if (glass.isDark) 0.35f else 0.55f),
                                baseColor.copy(alpha = if (glass.isDark) 0.82f else 0.88f)
                            )
                        )
                    )
                }
        )
        content()
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    elevated: Boolean = false,
    accentBorder: Boolean = false,
    onClick: (() -> Unit)? = null,
    tonalElevation: Dp = 0.dp,
    content: @Composable () -> Unit
) {
    val glass = LocalScarletGlass.current
    val fillColor = if (elevated) glass.glassElevated else glass.glassFill
    val borderBrush = Brush.linearGradient(
        colors = listOf(
            if (accentBorder) glass.accent.primary.copy(alpha = 0.65f) else glass.glassBorder,
            glass.accent.primary.copy(alpha = if (accentBorder) 0.25f else 0.14f),
            glass.glassBorder.copy(alpha = 0.2f)
        )
    )

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            color = fillColor,
            tonalElevation = tonalElevation,
            border = BorderStroke(1.dp, borderBrush),
            content = content
        )
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = fillColor,
            tonalElevation = tonalElevation,
            border = BorderStroke(1.dp, borderBrush),
            content = content
        )
    }
}
