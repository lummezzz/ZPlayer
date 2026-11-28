package com.allplayer.ui

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.allplayer.player.PlayerHolder
import com.allplayer.ui.home.HomeScreen
import com.allplayer.ui.i18n.I18n
import com.allplayer.ui.i18n.tr
import com.allplayer.ui.player.PlayerScreen
import com.allplayer.ui.theme.Motion

/**
 * 要播放的目标：uri + 用于界面显示的标题。
 *
 * [autoPlay]：进播放页后要不要立刻起播。
 * - 正常点片 / 选集换集 = true：用户点了就是要看，不能停在暂停状态；
 * - 从通知 / 锁屏点回**已经在播**的那一部 = false：播放器本来就在放，
 *   界面挂上去即可，别去打断它（也不要在那里重新挑字幕）。
 */
data class PlayTarget(
    val uri: Uri,
    val title: String,
    val autoPlay: Boolean = true,
)

/**
 * 只有两个页面，用手写状态切换而不是 navigation-compose ——
 * 少一个依赖、少一套路由配置，返回栈也就一层。
 *
 * [openPlayerRequest]：点通知栏 / 锁屏里的"回到播放"时由 MainActivity 递增。
 * 这时播放器还在后台跑着，直接把目标切成它当前那部片，界面挂上去就继续播，
 * 不需要重新 setMediaItem（PlayerScreen 里对"已经在播同一部"做了复用判断）。
 */
@Composable
fun AppRoot(openPlayerRequest: Int = 0) {
    var target by remember { mutableStateOf<PlayTarget?>(null) }

    LaunchedEffect(openPlayerRequest) {
        if (openPlayerRequest <= 0) return@LaunchedEffect
        // 已经在播放页了，不用再折腾
        if (target != null) return@LaunchedEffect
        val player = PlayerHolder.peek() ?: return@LaunchedEffect
        val item = player.currentMediaItem ?: return@LaunchedEffect
        val uri = item.localConfiguration?.uri ?: return@LaunchedEffect
        target = PlayTarget(
            uri = uri,
            title = item.mediaId.ifEmpty { I18n.t("正在播放") },
            // 从通知回来：正在后台播着，别再 play 一次、也别重新挑字幕
            autoPlay = false,
        )
    }

    val current = target

    /*
     * 主页 ↔ 播放器之间加一段转场。
     *
     * 以前是硬切：点一下视频，画面"啪"地换成播放器，没有任何过渡感。
     * 现在进场淡入、出场快速淡出，让"换了个界面"这件事被感知到。
     *
     * **只做淡入淡出，不做缩放**：播放器里放的是 `PlayerView`（底层是 SurfaceView），
     * SurfaceView 的画面由 SurfaceFlinger 单独合成，不跟着 View 的缩放走 ——
     * 一旦给整页加 scale，视频和周围控件就会错位。所以这里只用 alpha。
     *
     * AnimatedContent 会让**新旧两屏在过渡期间同时存在**，所以：
     * - 进场时主页还在下面（列表现成的，不用重扫）；
     * - 出场时播放器晚 200ms 才被销毁，进度会在 onDispose 里存一次 —— 没问题。
     */
    AnimatedContent(
        targetState = current,
        transitionSpec = {
            if (targetState != null) {
                // 进播放器：慢一点淡入，让眼睛跟得上
                fadeIn(Motion.Normal).togetherWith(fadeOut(Motion.Fast))
            } else {
                // 回主页：淡出快一点，别让人等
                fadeIn(Motion.Fast).togetherWith(fadeOut(Motion.Normal))
            }
        },
        label = "appPage",
    ) { page ->
        if (page == null) {
            HomeScreen(onPlay = { target = it })
        } else {
            PlayerScreen(
                target = page,
                onBack = { target = null },
            )
        }
    }
}
