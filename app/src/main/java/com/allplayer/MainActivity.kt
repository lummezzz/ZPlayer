package com.allplayer

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.allplayer.ui.AppRoot
import com.allplayer.ui.i18n.I18n
import com.allplayer.ui.theme.AllPlayerTheme

class MainActivity : ComponentActivity() {

    /**
     * 点通知栏 / 锁屏里的"回到播放"时 +1，Compose 侧据此把画面切回正在播的那部片。
     *
     * Activity 是 singleTask：从通知进来不会重建，只会走 onNewIntent，
     * 所以必须存成可观察状态，不能只在 onCreate 里读一次 intent。
     */
    private var openPlayerRequest by mutableIntStateOf(0)

    /**
     * 通知权限。
     *
     * Android 13 起没这个权限，媒体通知**完全不显示**，连锁屏和控制中心的播放控件
     * 也一起消失 —— 表现就是"后台在放，但哪儿都按不了暂停"。
     * 申请被拒不影响前台播放，只是没有通知栏控制。
     */
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 语言要在第一帧之前恢复：晚一帧的话会先画出中文再整体切一遍，很扎眼
        I18n.load(this)
        // 让 Compose 自己处理 insets：主页用 systemBarsPadding，播放页全屏沉浸
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (intent?.getBooleanExtra(EXTRA_OPEN_PLAYER, false) == true) openPlayerRequest++

        askNotificationPermission()

        setContent {
            AllPlayerTheme {
                AppRoot(openPlayerRequest = openPlayerRequest)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_PLAYER, false)) openPlayerRequest++
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    companion object {
        const val EXTRA_OPEN_PLAYER = "com.allplayer.OPEN_PLAYER"
    }
}
