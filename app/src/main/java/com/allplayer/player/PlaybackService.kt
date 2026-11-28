package com.allplayer.player

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.allplayer.MainActivity
import com.allplayer.R

/**
 * 后台播放服务：通知栏 / 锁屏 / 控制中心 / 蓝牙耳机 / 手表都能控制播放。
 *
 * 关键取舍：**不自己 new 一个 ExoPlayer，而是复用 [PlayerHolder] 里那个实例**。
 *
 * 常规写法是"Service 独占 player + UI 用 MediaController 远程控制"，但那套在我们这里
 * 走不通：字幕重载、轨道 override、`setTrackTypeDisabled`、画面大小这些全是
 * `ExoPlayer` 专有接口，`MediaController` 只有 Player 的公共方法。改成远程控制等于
 * 把播放器页整个重写一遍，还会让"调字幕"变成异步命令，手感全丢。
 *
 * 同进程内共享一个实例就没有这些问题：Service 只负责 MediaSession（媒体按钮、通知、
 * 锁屏信息），播放控制仍然由界面直接调，两边看的是同一个对象，状态天然同步。
 *
 * 播放器**不在这里 release** —— 它的生命周期跟着进程，而不是这个 Service：
 * 用户从最近任务划掉、或系统回收服务时释放播放器，会让还开着界面的 Activity
 * 拿到一个已释放的对象。真正的释放放在进程退出（[PlayerHolder.release]）。
 *
 * ## 通知栏 / 控制中心不显示控件的三个原因（都已处理）
 *
 * 1. Android 13+ 没给 `POST_NOTIFICATIONS` —— 通知直接不出现，控制中心的媒体卡片也跟着消失。
 *    权限在 [MainActivity] 里申请。
 * 2. 没配 `MediaNotification.Provider` 时，默认通知依赖 app 图标的可见性；
 *    某些系统/ROM 上拿不到合适的小图标就不画。这里显式给一个纯白单色小图标。
 * 3. 通知渠道的"重要性"太低：部分 ROM 会把低优先级的媒体通知折叠掉。
 *    这里显式指定渠道并保留 media3 默认的 LOW 重要性（再高会打扰）。
 *
 * 媒体键（耳机线控 / 蓝牙 / 锁屏）不需要自己写回调：`MediaSession` 建好之后，
 * media3 会把 transport 命令直接转给构造时传入的 player。
 */
class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        if (session != null) return

        val player = PlayerHolder.get(this)

        // 点通知回到播放页：带上标记，MainActivity 会把画面恢复到正在播的那部片
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_PLAYER, true)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        // 通知渠道 + 小图标都自己指定：默认实现用的是 app 图标，
        // 在纯黑通知栏上经常只剩一个灰方块（有些 ROM 干脆不画通知）
        runCatching {
            val provider = DefaultMediaNotificationProvider.Builder(this)
                .setChannelId(CHANNEL_ID)
                .setChannelName(R.string.app_name)
                .setNotificationId(NOTIFICATION_ID)
                .build()
            provider.setSmallIcon(R.drawable.ic_stat_player)
            setMediaNotificationProvider(provider)
        }

        session = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivity)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /**
     * 从最近任务里划掉：按 Android 的惯例当作"别再放了"，
     * 暂停并收掉通知，而不是像音乐 App 那样继续偷偷播。
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        runCatching { session?.player?.pause() }
        stopSelf()
    }

    override fun onDestroy() {
        // 只销毁 session，不碰 player（见类注释）
        session?.release()
        session = null
        super.onDestroy()
    }

    companion object {

        private const val CHANNEL_ID = "playback"
        private const val NOTIFICATION_ID = 1001

        /**
         * 启动服务（不强制前台）。
         *
         * 不用 startForegroundService：那要求 5 秒内必须 startForeground，
         * 而这里只是"把 session 挂起来"，真正的前台通知由 MediaSessionService
         * 在播放开始时自己发起 —— 提前进前台反而会闪一个空通知。
         */
        fun start(context: Context) {
            runCatching { context.startService(Intent(context, PlaybackService::class.java)) }
        }

        /** 退出播放页时收掉通知与服务。 */
        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, PlaybackService::class.java)) }
        }
    }
}
