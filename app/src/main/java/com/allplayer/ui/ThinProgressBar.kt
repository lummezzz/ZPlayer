package com.allplayer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 极简进度条（只用于"已看 30%"这类展示型进度，不是可拖动的滑动条）。
 *
 * 可交互的滑杆一律用 Material3 原生 Slider，这里单独保留是为了让列表行里的
 * 进度条保持纤细，不会把行高撑到 16dp。
 */
@Composable
fun ThinProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 2.dp,
    color: Color = Color.White,
    trackColor: Color = Color.White.copy(alpha = 0.25f),
) {
    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val radius = size.height / 2f
        drawRoundRect(
            color = trackColor,
            topLeft = Offset.Zero,
            size = Size(size.width, size.height),
            cornerRadius = CornerRadius(radius, radius),
        )
        val w = (size.width * progress.coerceIn(0f, 1f))
        if (w > 0f) {
            drawRoundRect(
                color = color,
                topLeft = Offset.Zero,
                size = Size(w, size.height),
                cornerRadius = CornerRadius(radius, radius),
            )
        }
    }
}
