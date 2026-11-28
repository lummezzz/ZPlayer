package com.allplayer.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 一段视频的片头 / 片尾时间点（毫秒，0 表示没识别到）。
 *
 * 三个点都由 [com.allplayer.player.MarksProbe] 自动分析得出：
 * - `introStart..introEnd` 之间是片头（片头曲 / 标题），进度条上两个点，播放时给「跳过片头」；
 * - `outroStart` 是片尾开始，进度条上一个点，同时是「下一集」提前出现的触发点。
 *
 * [probed] 表示"已经分析过"：识别失败也是三个 0，但有这个标记就不再重复扫帧。
 */
data class EpisodeMarks(
    val introStartMs: Long = 0L,
    val introEndMs: Long = 0L,
    val outroStartMs: Long = 0L,
    val probed: Boolean = false,
) {
    /** 片头区间是否可用（太短 / 太长的都当脏数据丢掉）。 */
    val hasIntro: Boolean
        get() = introStartMs >= 0L &&
            introEndMs > introStartMs &&
            (introEndMs - introStartMs) in MIN_INTRO_MS..MAX_INTRO_MS

    val hasOutro: Boolean get() = outroStartMs > 0L

    companion object {
        private const val MIN_INTRO_MS = 20_000L
        private const val MAX_INTRO_MS = 240_000L
    }
}

/**
 * 「每部片子的片头片尾在哪里」的读写。
 *
 * 分析一次要抽上百帧缩略图（几秒钟），所以结果必须落盘：第二次打开同一部片
 * 直接从表里读，进度条上的点立刻就在。
 */
class EpisodeMarksStore(context: Context) {

    private val appContext = context.applicationContext
    private val db get() = AppDatabase.db(appContext)

    /** 读记录；没有记录（从没分析过）返回 null。 */
    suspend fun load(uri: String): EpisodeMarks? = withContext(Dispatchers.IO) {
        runCatching {
            db.rawQuery(
                "SELECT intro_start, intro_end, outro_start, probed FROM episode_marks WHERE uri = ?",
                arrayOf(uri),
            ).use { c ->
                if (!c.moveToFirst()) return@use null
                EpisodeMarks(
                    introStartMs = c.getLong(0),
                    introEndMs = c.getLong(1),
                    outroStartMs = c.getLong(2),
                    probed = c.getInt(3) != 0,
                )
            }
        }.getOrNull()
    }

    suspend fun save(uri: String, marks: EpisodeMarks) = withContext(Dispatchers.IO) {
        runCatching {
            val cv = ContentValues().apply {
                put("uri", uri)
                put("intro_start", marks.introStartMs)
                put("intro_end", marks.introEndMs)
                put("outro_start", marks.outroStartMs)
                put("probed", if (marks.probed) 1 else 0)
                put("updated", System.currentTimeMillis())
            }
            db.insertWithOnConflict("episode_marks", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        }
        Unit
    }

    /**
     * 所有"识别到片尾"的记录，key 是视频 uri。
     *
     * 主页「继续观看」用它判断一部片子是不是已经播到片尾之后 ——
     * 逐条查太零碎，一次全读出来（几十到几百行）更省事。
     */
    suspend fun outroStarts(): Map<String, Long> = withContext(Dispatchers.IO) {
        val out = HashMap<String, Long>()
        runCatching {
            db.rawQuery("SELECT uri, outro_start FROM episode_marks WHERE outro_start > 0", null)
                .use { c ->
                    while (c.moveToNext()) {
                        c.getString(0)?.let { out[it] = c.getLong(1) }
                    }
                }
        }
        out
    }
}
