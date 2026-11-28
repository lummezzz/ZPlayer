package com.allplayer.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.allplayer.ui.i18n.I18n
import java.util.Locale

/** 00:12 / 1:02:03 */
fun formatDuration(ms: Long): String {
    if (ms <= 0) return "00:00"
    val totalSec = ms / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%02d:%02d", m, s)
}

/**
 * 文件大小：`0 B` / `826 KB` / `12.4 MB`。
 *
 * 只留一位小数：清理面板是给人看"大概多大"的，`12.43 MB` 那种精度反而难读。
 */
fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    if (bytes < 1024L) return "$bytes B"
    val units = arrayOf("KB", "MB", "GB")
    var value = bytes.toDouble() / 1024.0
    var unit = 0
    while (value >= 1024.0 && unit < units.lastIndex) {
        value /= 1024.0
        unit++
    }
    return String.format(Locale.US, "%.1f %s", value, units[unit])
}

/** 从 content:// 或 file:// 里取显示名。 */
fun queryDisplayName(context: Context, uri: Uri): String {
    if (uri.scheme == "file") return uri.lastPathSegment ?: I18n.t("视频")
    val name = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()
    return name ?: uri.lastPathSegment ?: I18n.t("视频")
}
