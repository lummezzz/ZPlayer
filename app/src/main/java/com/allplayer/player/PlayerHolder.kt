package com.allplayer.player

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer

/**
 * 全局唯一的播放器实例。
 *
 * 之所以收敛到一个 object 而不是每个页面 new 一个，是为了下一步能无痛迁移到
 * MediaSessionService（后台播放 + 通知栏 + 耳机线控）：到那时只需要把这里的
 * 创建逻辑搬进 Service，UI 换成 MediaController 即可，其余代码不动。
 *
 * 如果将来要换 libmpv / libVLC，替换点也只有这个文件 + PlayerScreen 里的渲染层。
 */
object PlayerHolder {

    @Volatile
    private var engine: ExoPlayer? = null

    fun get(context: Context): ExoPlayer {
        engine?.let { return it }
        return synchronized(this) {
            engine ?: build(context.applicationContext).also { engine = it }
        }
    }

    /** 已创建则返回，不会因为调用而创建 —— 给广播接收器这类外部入口用。 */
    fun peek(): ExoPlayer? = engine

    private fun build(context: Context): ExoPlayer =
        ExoPlayer.Builder(context)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            // 拔耳机自动暂停
            .setHandleAudioBecomingNoisy(true)
            // 后台播放必须要：声音继续放而屏幕黑了以后，CPU 会进深度睡眠，
            // 解码线程拿不到调度，听感就是"每隔几秒卡一下"
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build()

    fun release() {
        engine?.release()
        engine = null
    }
}
