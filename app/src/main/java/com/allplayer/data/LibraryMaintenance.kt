package com.allplayer.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.allplayer.subtitle.SubtitleLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 本地记录的日常维护：清掉"已经不存在的片子"，以及一键清空所有记录。
 *
 * 为什么需要"清掉不存在的"：数据库是按 uri 一行一行的存（进度 / 播放状态 /
 * 自行加载的字幕），用户在文件管理器里把片子删了，这些行不会自己消失。
 * 一部片子一行看不出来，几百部攒一年就是一堆永远不会再被读到的垃圾，
 * 而每次全库刷新都要把它们读一遍。
 *
 * 关键安全边界：[purgeMissing] 只清 `content://media/` 开头的 uri。
 * 「打开文件」进播放器的那些是 `content://com.android.providers.../document/...`，
 * 它们本来就不在媒体库列表里，按"没搜到"来删会误伤 —— 用 SAF 打开的片子
 * 下次还要能继续看。
 */
/**
 * 「内存清理」面板要显示的四项占用。
 *
 * 分成四项而不是只给一个总数：点"清理"之前应该知道是什么在占地方
 * （缩略图几十兆、字幕副本只有几百 K 时，用户能判断要不要清）。
 */
data class CleanupStats(
    val databaseBytes: Long = 0L,
    val subtitleBytes: Long = 0L,
    val thumbnailBytes: Long = 0L,
    val frameBytes: Long = 0L,
) {
    val totalBytes: Long get() = databaseBytes + subtitleBytes + thumbnailBytes + frameBytes
}

object LibraryMaintenance {

    /** MediaStore 给视频用的 uri 前缀；只有这类记录才认为"应该出现在全库列表里"。 */
    private const val MEDIA_PREFIX = "content://media/"

    /**
     * 全库刷新后调用：删掉所有"媒体库里已经搜不到"的片子的记录。
     *
     * [validUris] 必须是本次全库查询的结果。**限定文件夹刷新时不能调用** ——
     * 那时列表只含一个目录，其它目录的片子会被当成"已删除"。
     */
    suspend fun purgeMissing(context: Context, validUris: Set<String>) =
        withContext(Dispatchers.IO) {
            runCatching {
                val db = AppDatabase.db(context)
                val known = LinkedHashSet<String>()
                db.rawQuery("SELECT uri FROM progress", null).use { c ->
                    while (c.moveToNext()) c.getString(0)?.let { known += it }
                }
                db.rawQuery("SELECT uri FROM playback_state", null).use { c ->
                    while (c.moveToNext()) c.getString(0)?.let { known += it }
                }
                db.rawQuery("SELECT DISTINCT video_uri FROM subtitle_extra", null).use { c ->
                    while (c.moveToNext()) c.getString(0)?.let { known += it }
                }
                db.rawQuery("SELECT uri FROM episode_marks", null).use { c ->
                    while (c.moveToNext()) c.getString(0)?.let { known += it }
                }
                // 观看历史是独立的一份：片源都删了，历史里那一行也没有意义了
                db.rawQuery("SELECT uri FROM watch_history", null).use { c ->
                    while (c.moveToNext()) c.getString(0)?.let { known += it }
                }

                known.filter { it.startsWith(MEDIA_PREFIX) && it !in validUris }
                    .forEach { deleteFor(context, db, it) }
            }
            Unit
        }

    /**
     * 一键清空：所有视频记录 + 字幕副本 + 两种缩略图。设置项不动。
     *
     * **`watch_history` 不清**：观看历史是"我看过什么"的清单，不是可以再生的缓存，
     * 用户点「内存清理」想省空间，不是想把历史抹掉。它只有一行标题加时间戳，
     * 几百部也就几十 KB，留着不影响清理的意义。
     */
    suspend fun clearAll(context: Context) = withContext(Dispatchers.IO) {
        runCatching {
            val db = AppDatabase.db(context)
            listOf("progress", "playback_state", "subtitle_extra", "episode_marks")
                .forEach { db.delete(it, null, null) }
            // 字幕副本不清掉的话，记录没了但几 MB 文件还占着地方，等于没清理
            runCatching { File(context.filesDir, "subtitles").listFiles()?.forEach { it.delete() } }
            runCatching { File(context.cacheDir, "subtitles").listFiles()?.forEach { it.delete() } }
            // 缩略图同理：记录删了，「继续观看」不会再显示它们，留着只是占地方
            ThumbnailStore(context).clear()
            FrameCache.clear(context)
        }
        Unit
    }

    /**
     * 「内存清理」面板上显示的占用。
     *
     * 分开列四项而不是只给一个总数：用户点"清理"之前应该知道**是什么**在占地方
     * （比如缩略图几十兆、字幕副本只有几百 K），否则清完会觉得"怎么没省多少"。
     */
    suspend fun stats(context: Context): CleanupStats = withContext(Dispatchers.IO) {
        val db = context.getDatabasePath(AppDatabase.NAME)
        CleanupStats(
            // WAL / SHM 也是这个库的一部分，一起算进去
            databaseBytes = db.length() +
                File(db.absolutePath + "-wal").length() +
                File(db.absolutePath + "-shm").length(),
            subtitleBytes = dirSize(File(context.filesDir, "subtitles")) +
                dirSize(File(context.cacheDir, "subtitles")),
            thumbnailBytes = ThumbnailStore(context).sizeBytes(),
            frameBytes = FrameCache.sizeBytes(context),
        )
    }

    private fun dirSize(dir: File): Long =
        runCatching { dir.walkTopDown().filter { it.isFile }.sumOf { it.length() } }
            .getOrDefault(0L)

    private fun deleteFor(context: Context, db: SQLiteDatabase, uri: String) {
        // 先按记录把字幕副本删掉（DB 行一删就再也找不到这些文件了）
        runCatching {
            db.rawQuery(
                "SELECT path FROM subtitle_extra WHERE video_uri = ?", arrayOf(uri)
            ).use { c ->
                while (c.moveToNext()) {
                    c.getString(0)?.let { SubtitleLoader.deletePersistent(context, it) }
                }
            }
        }
        runCatching { db.delete("progress", "uri = ?", arrayOf(uri)) }
        runCatching { db.delete("playback_state", "uri = ?", arrayOf(uri)) }
        runCatching { db.delete("subtitle_extra", "video_uri = ?", arrayOf(uri)) }
        runCatching { db.delete("episode_marks", "uri = ?", arrayOf(uri)) }
        runCatching { db.delete("watch_history", "uri = ?", arrayOf(uri)) }
    }
}
