package com.allplayer.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings

/**
 * "所有文件访问"权限的封装。
 *
 * 为什么需要它：同目录外挂字幕（.srt/.ass）不是媒体文件，
 * Android 11+ 的分区存储下，只有 READ_MEDIA_VIDEO 是读不到它们的
 * （MediaStore 也不会把非媒体文件暴露给普通应用）。
 * 自用、侧载的播放器加 MANAGE_EXTERNAL_STORAGE 是最直接的解法，
 * 拿不到权限时所有调用点都做了降级，不影响播放本身。
 */
object StorageAccess {

    fun hasAllFiles(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)
        } else {
            true
        }

    /** 跳到本应用的"所有文件访问"设置页；部分 ROM 没有这个页面，退回应用详情页。 */
    fun requestIntent(context: Context, packageName: String): Intent {
        val direct = Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:$packageName"),
        )
        val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(Uri.parse("package:$packageName"))
        return if (direct.resolveActivity(context.packageManager) != null) direct else fallback
    }
}
