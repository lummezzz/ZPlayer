package com.allplayer.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 用户自己「从文件加载」的一条字幕。
 *
 * [path] 是 filesDir/subtitles 下的 UTF-8 副本绝对路径 —— SAF 拿到的 content://
 * 授权重启后可能失效，缓存目录也会被系统清掉，只有自己目录里的副本能长期用。
 */
data class ExtraSubtitle(
    val videoUri: String,
    val role: Int,
    val path: String,
    val label: String,
    val mime: String,
) {
    companion object {
        /** 主字幕。 */
        const val ROLE_PRIMARY = 0

        /** 副字幕（双语）。 */
        const val ROLE_SECONDARY = 1
    }
}

/**
 * 「自行加载的字幕」列表。
 *
 * 和 [PlaybackState] 分开存：那里记的是"当前挂着哪条"，这里记的是"用户手里有哪些"。
 * 一条片子可以先加载三条、删掉两条，只留一条挂在画面上。
 */
class SubtitleExtraStore(context: Context) {

    private val appContext = context.applicationContext
    private val db get() = AppDatabase.db(appContext)

    suspend fun list(videoUri: String, role: Int): List<ExtraSubtitle> =
        withContext(Dispatchers.IO) {
            runCatching {
                db.rawQuery(
                    "SELECT video_uri, role, path, label, mime FROM subtitle_extra " +
                        "WHERE video_uri = ? AND role = ? ORDER BY added ASC",
                    arrayOf(videoUri, role.toString()),
                ).use { c ->
                    buildList {
                        while (c.moveToNext()) {
                            add(
                                ExtraSubtitle(
                                    videoUri = c.getString(0),
                                    role = c.getInt(1),
                                    path = c.getString(2),
                                    label = c.getString(3),
                                    mime = c.getString(4) ?: "text/plain",
                                )
                            )
                        }
                    }
                }
            }.getOrDefault(emptyList())
        }

    suspend fun add(entry: ExtraSubtitle) = withContext(Dispatchers.IO) {
        runCatching {
            val cv = ContentValues().apply {
                put("video_uri", entry.videoUri)
                put("role", entry.role)
                put("path", entry.path)
                put("label", entry.label)
                put("mime", entry.mime)
                put("added", System.currentTimeMillis())
            }
            db.insertWithOnConflict(
                "subtitle_extra", null, cv, SQLiteDatabase.CONFLICT_REPLACE
            )
        }
        Unit
    }

    suspend fun remove(videoUri: String, role: Int, path: String) = withContext(Dispatchers.IO) {
        runCatching {
            db.delete(
                "subtitle_extra",
                "video_uri = ? AND role = ? AND path = ?",
                arrayOf(videoUri, role.toString(), path),
            )
        }
        Unit
    }
}
