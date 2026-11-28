package com.allplayer.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 全 App 的字号阶梯。
 *
 * 以前每个 `Text` 都自己写 `fontSize = 15.sp`，主页和播放器各写一套，
 * 同一个"片名"在两个页面能差 1sp。现在按语义分档：
 *
 * - [Typography.displaySmall] —— 页面大标题（`Z Player`）
 * - [Typography.titleMedium] —— 内容标题（片名、剧名）
 * - [Typography.titleSmall] —— 小标题（分区标题、集号）
 * - [Typography.bodyLarge] —— 正文（输入框、菜单项）
 * - [Typography.bodySmall] —— 辅助信息（时长、进度文字）
 * - [Typography.labelSmall] —— 极小字（菜单右侧的补充说明）
 *
 * 行高也一起定死：同一档的字，行高不一致时上下两行的间距会看起来忽宽忽窄。
 */
val AppTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.4.sp,
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    titleSmall = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Medium,
    ),
    bodyLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
    ),
)

/**
 * 间距阶梯。
 *
 * 界面里的间距以前是随手写的 6 / 10 / 12 / 20dp，现在只从这套阶梯里取，
 * 相邻元素之间的留白才不会一会儿宽一会儿窄。
 */
object Dimens {
    val SpaceXs = 4.dp
    val SpaceSm = 8.dp
    val SpaceMd = 12.dp
    val SpaceLg = 16.dp
    val SpaceXl = 24.dp

    /** 列表行的圆角。 */
    val RowRadius = 14.dp

    /** 小方块（集号格）的圆角。 */
    val ChipRadius = 7.dp
}
