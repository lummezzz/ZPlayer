package com.allplayer.data

import android.net.Uri

/** 本地视频条目（来自 MediaStore）。 */
data class VideoItem(
    val uri: Uri,
    val name: String,
    val durationMs: Long,
) {
    /** 去掉扩展名的显示名。 */
    val title: String get() = name.substringBeforeLast('.', name)
}
