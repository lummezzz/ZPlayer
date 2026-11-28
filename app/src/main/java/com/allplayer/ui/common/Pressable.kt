package com.allplayer.ui.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.allplayer.ui.theme.Motion

/**
 * 可点元素的按下反馈：按下时轻微缩小，松手弹回。
 *
 * 之前大部分按钮是 `clickable(indication = null)` —— 按下去**完全没有反馈**，
 * 手指已经按到了却不知道有没有生效。这里用缩放补上：
 *
 * - 缩放走 [Motion.SpringSnappy]（几乎不过冲），一按一松是一次"顿挫"，
 *   比纯 alpha 淡入更有"被按到"的实感；
 * - 缩放只影响绘制，不占布局，所以周围的元素不会跟着挤一下；
 * - 保留默认水波纹，和缩放叠加在一起 —— 深色主题下波纹很淡，主要靠缩放传递信息。
 *
 * @param shape 点击区域的形状：既是水波纹的边界，也是缩放后的裁剪边界。
 * @param pressedScale 按下时的缩放比例。小的方块可以缩得明显（0.9），
 *        长条列表行只能缩一点点（0.99），否则整行文字会跟着抖。
 */
@Composable
fun Modifier.pressable(
    shape: Shape = RoundedCornerShape(12.dp),
    pressedScale: Float = 0.94f,
    onClick: () -> Unit,
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = Motion.SpringSnappy,
        label = "pressableScale",
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clip(shape)
        .clickable(
            interactionSource = interactionSource,
            // 不画水波纹：按压反馈已经由缩放给出了，两个叠加会显得"糊"。
            // 深色主题下水波纹本来就很淡，去掉更干净。
            indication = null,
            onClick = onClick,
        )
}
