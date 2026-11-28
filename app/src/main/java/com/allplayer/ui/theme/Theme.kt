package com.allplayer.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * 视频播放器始终用深色 —— 亮色界面在暗环境看片时会很刺眼，
 * 这里不做跟随系统主题的处理。
 */
private val Accent = Color(0xFFFF4D6D)

private val Scheme = darkColorScheme(
    primary = Accent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3A1620),
    onPrimaryContainer = Color(0xFFFFD9E0),
    background = Color(0xFF0D0E12),
    onBackground = Color(0xFFEDEDF2),
    surface = Color(0xFF15171D),
    onSurface = Color(0xFFEDEDF2),
    surfaceVariant = Color(0xFF22252E),
    onSurfaceVariant = Color(0xFF9BA1B0),
    outline = Color(0xFF33373F),
)

@Composable
fun AllPlayerTheme(content: @Composable () -> Unit) {
    // 字号阶梯统一走 [AppTypography]：以前每个 Text 自己写 fontSize，
    // 主页和播放器各一套，同一个"片名"在两个页面能差 1sp。
    MaterialTheme(
        colorScheme = Scheme,
        typography = AppTypography,
        content = content,
    )
}
