package com.allplayer.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * 画中画窗口里的"播放/暂停"动作。
 *
 * 为什么要走广播而不是直接改 Compose 状态：
 * 画中画窗口只有巴掌大，自绘的 Compose 按钮缩到 1/4 后几乎点不中，
 * 而且系统会在 PiP 上覆盖自己的控制条。用 RemoteAction 把按钮交给系统画，
 * 尺寸和触摸都由系统保证，这是 Android 官方推荐的 PiP 交互方式。
 *
 * 播放器是全局单例（PlayerHolder），所以接收器改的状态 UI 会自动同步。
 */
class PipActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_TOGGLE) return
        val player = PlayerHolder.peek() ?: return
        if (player.isPlaying) player.pause() else player.play()
    }

    companion object {
        const val ACTION_TOGGLE = "com.allplayer.action.PIP_TOGGLE"
    }
}
