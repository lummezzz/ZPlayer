package com.allplayer.ui.player

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.allplayer.ui.formatDuration
import kotlin.math.roundToInt

/**
 * 拖动进度条时的小窗：显示目标位置的画面 + 时间。
 *
 * 只是一个"画出来"的组件，摆在哪由 [scrubPreviewRect] 算 —— 横屏悬浮在进度条上方
 * 跟着手指横向走，竖屏塞进画面下方那块黑区（不压画面 / 进度条 / 按钮）。
 */
@Composable
internal fun ScrubPreview(
    bitmap: Bitmap?,
    positionMs: Long,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = Color.Black,
        shape = RoundedCornerShape(6.dp),
        shadowElevation = 8.dp,
        modifier = modifier,
    ) {
        Box(Modifier.fillMaxSize()) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                // 还没解码出来（或这个位置取不到帧）：留一块深灰，别闪成透明
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = 0.06f))
                )
            }
            Text(
                formatDuration(positionMs),
                color = Color.White,
                fontSize = 11.sp,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .background(Color.Black.copy(alpha = 0.62f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            )
        }
    }
}

/** 小窗在屏幕里的位置（px）。 */
internal data class PreviewRect(val left: Int, val top: Int, val width: Int, val height: Int)

/**
 * 算小窗摆哪儿。
 *
 * 横屏：
 * ```
 *          ┌──────┐            ← 悬浮在进度条上方，水平位置跟着拖动点走
 *   ───────┴──────┴────  ← 进度条
 * ```
 * 位置 = 拖动点在进度条上的 x 减去半个窗宽，再夹进屏幕左右边距里（拖到两端时窗不出去）。
 *
 * 竖屏：
 * ```
 *   ┌────────────┐
 *   │   画面     │
 *   └────────────┘   ← videoBottom
 *        ┌──────┐      ← 只在这条黑带里：上不压画面、下不压按钮 / 进度条
 *        └──────┘
 *   [按钮] [进度条]   ← bottomReserved 之上都不许碰
 * ```
 * 黑带放不下就返回 null —— 宁可没有预览，也不许压住画面。
 *
 * @param containerHeight 整屏高（px）
 * @param sliderLeft/Width/Top 进度条在屏幕坐标系里的位置与宽度
 * @param fraction 拖动到整条进度条的比例（0..1）
 * @param videoAspect 视频宽高比（宽 ÷ 高）；≤ 0 表示还不知道
 * @param fillScreen 画面是否铺满（铺满 = 没有黑区，竖屏无处可放）
 * @param bottomReserved 竖屏底部留给控制区的高度（px）：小窗不许越过这条线
 * @param minBandPx 竖屏黑区至少这么高才值得放（再矮就放弃预览，免得糊成一条）
 */
internal fun scrubPreviewRect(
    portrait: Boolean,
    containerWidth: Int,
    containerHeight: Int,
    sliderLeft: Float,
    sliderWidth: Float,
    sliderTop: Float,
    fraction: Float,
    videoAspect: Float,
    fillScreen: Boolean,
    bottomReserved: Float,
    widthPx: Int,
    heightPx: Int,
    marginPx: Float,
    clearancePx: Float,
    minBandPx: Float,
): PreviewRect? {
    if (containerWidth <= 0 || containerHeight <= 0) return null
    if (widthPx <= 0 || heightPx <= 0) return null

    if (!portrait) {
        // 横屏：贴着进度条上方，跟着手指走
        val center = sliderLeft + sliderWidth * fraction.coerceIn(0f, 1f)
        val maxLeft = containerWidth - widthPx - marginPx
        val left = (center - widthPx / 2f).coerceIn(marginPx, maxLeft.coerceAtLeast(marginPx))
        val top = (sliderTop - heightPx - clearancePx).coerceAtLeast(marginPx)
        return PreviewRect(
            left = left.roundToInt(),
            top = top.roundToInt(),
            width = widthPx,
            height = heightPx,
        )
    }

    // 竖屏：画面在黑底里居中（FIT），bottom 之下才是那块黑区
    if (fillScreen || videoAspect <= 0f) return null
    val shownHeight = minOf(
        containerHeight.toFloat(),
        if (containerWidth / videoAspect <= containerHeight) {
            containerWidth / videoAspect
        } else {
            containerHeight.toFloat()
        },
    )
    val videoBottom = (containerHeight + shownHeight) / 2f
    val bandTop = videoBottom + marginPx
    val bandBottom = bottomReserved - marginPx
    val available = bandBottom - bandTop
    if (available < minBandPx) return null

    // 黑带的高度决定小窗多大：带上就按 16:9 的最大尺寸，带窄就等比缩小
    val height = minOf(heightPx.toFloat(), available)
    val width = (height * 16f / 9f).coerceAtMost(widthPx * 1.6f)
    return PreviewRect(
        left = ((containerWidth - width) / 2f).roundToInt(),
        top = (bandTop + (available - height) / 2f).roundToInt(),
        width = width.roundToInt(),
        height = height.roundToInt(),
    )
}
