package com.allplayer.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class RecentItem(
    val uri: String,
    val title: String,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
) {
    val fraction: Float
        get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

    /**
     * 「继续观看」行里显示的片名：名称 + 季数集数，不带清晰度 / 片源那些后缀。
     * 用 lazy 缓存一下：每一行都在 LazyColumn 里反复重组，没必要每次重跑一遍正则。
     */
    val displayTitle: String by lazy { EpisodeIndex.displayName(title) }

    /**
     * 是不是已经算"看完了" —— 看完的不该再占着「继续观看」。
     *
     * 两个判据：播到 97% 以上；或者自动识别出了片尾，且已经越过片尾起点。
     * 后者是这次新加的：正片一结束其实就没内容了，剩下几分钟都是滚字幕。
     */
    fun isFinished(outroStartMs: Long?): Boolean {
        if (durationMs <= 0L) return false
        if (outroStartMs != null && outroStartMs > 0L && positionMs >= outroStartMs) return true
        return positionMs >= (durationMs * FINISHED_FRACTION).toLong()
    }

    companion object {
        /** 没识别到片尾时，"看完"的兜底比例。 */
        const val FINISHED_FRACTION = 0.97f
    }
}

/** 上次看到哪儿：位置 + 当时的时长（算比例要用，两个都要）。 */
data class ResumePoint(val positionMs: Long, val durationMs: Long) {
    /** 已看比例；没有时长记录时按 0 算。 */
    val fraction: Float
        get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

/**
 * 「继续观看」列表的最终取舍。
 *
 * 老规则是"看完（≥97% 或越过片尾）就不显示"，问题是**连着看剧时最后一集看完，
 * 整部剧就从继续观看里消失了**，而用户其实还想看下一集。新规则：
 *
 * - 没看完的：照旧显示；
 * - 看完的：只有在**后面还有一集**（[SeriesSlot.hasNext]）**且列表里没有同名的剧**
 *   时才留着 —— 留着的那条表示"这部剧还能往下看"，点进去从头/继续由播放页决定；
 * - 看完的、但后面没有下一集（片子最后一集 / 电影 / 认不出集号）：不显示；
 * - 看完的、但列表里已经有同名的剧（还有别的集没看完，或更近的一条已经代表了这部剧）：
 *   不显示，避免同一部剧在列表里占两三条。
 *
 * 同一部剧如果**全是**看完的、且都还有下一集，只留最近的那一条（输入已按更新时间倒序）。
 * 判"同名"用 [SeriesSlot.seriesKey]，认不出剧名的（key 为空）拿 uri 自己当一组。
 *
 * @param rows 已按更新时间倒序、且已按文件夹范围过滤过的进度记录。
 * @param slots [LibraryIndex.seriesSlots] 的结果（uri → 剧内位置）。
 * @param outros 自动识别出的片尾起点（uri → 毫秒），用于 [RecentItem.isFinished]。
 */
internal fun continueRows(
    rows: List<RecentItem>,
    slots: Map<String, SeriesSlot>,
    outros: Map<String, Long>,
): List<RecentItem> {
    if (rows.isEmpty()) return rows

    // 先算每条的身份与"看完没有"，两样都只算一次
    val prepared = rows.map { item ->
        val slot = slots[item.uri]
        ContinueRow(
            item = item,
            // 认不出剧名的（key 为空）拿 uri 自己当一组：绝不和别的片子并成一部剧
            key = slot?.seriesKey?.takeIf { it.isNotEmpty() } ?: item.uri,
            finished = item.isFinished(outros[item.uri]),
            hasNext = slot?.hasNext == true,
        )
    }
    // 这部剧只要还有一集没看完，"继续观看"里就已经有它的位置了 —— 看完的那几条不必再留
    val pendingNames = prepared.filterNot { it.finished }.mapTo(HashSet()) { it.key }

    val shownNames = HashSet<String>()
    val out = ArrayList<RecentItem>(prepared.size)
    prepared.forEach { row ->
        when {
            !row.finished -> {
                out += row.item
                shownNames += row.key
            }
            // 同名的剧还在列表里（占着更靠前的位置），这条看完的不再重复显示
            row.key in pendingNames -> Unit
            row.key in shownNames -> Unit
            row.hasNext -> {
                out += row.item
                shownNames += row.key
            }
            // 看完且没有下一集：这部看完了，不占位
            else -> Unit
        }
    }
    return out
}

/** [continueRows] 的中间结果：一条记录的身份 + 两个判定。 */
private class ContinueRow(
    val item: RecentItem,
    val key: String,
    val finished: Boolean,
    val hasNext: Boolean,
)

/**
 * 「观看历史」的一行：一部剧（或一部单片）+ 看过的季号。
 *
 * 同一部剧的每一集都算一条进度记录，但面板里**只出一行** ——
 * 看过 `S01E01~E08` 和 `S02E01~E08` 时显示「Mobland　S01 S02」。
 * [seasons] 为空表示认不出季（单片 / `第03集` 这类没写季的命名），
 * 界面上就只显示名字。
 */
data class HistoryRow(
    val title: String,
    val seasons: List<Int>,
    /** 这部剧最后一次观看的时间，用来排序（最近看的在前）。 */
    val lastWatchedAt: Long,
)

/**
 * 把「标题 + 更新时间」的进度记录聚合成「观看历史」的行。
 *
 * 聚合键是 [EpisodeIndex.analyze] 的 `seriesKey`（同一部剧的稳定身份），
 * 不是显示名 —— 显示名会带上"第几季"以外的差异（比如某集文件名多一个后缀）。
 * 认不出剧名的（key 为空）各自成一行。
 *
 * 输出按最后观看时间倒序；[rows] 本身已按 `updated` 倒序，所以行的先后
 * 天然就是"最近看的在前"，这里再排一次只是不让调用方依赖输入顺序。
 */
internal fun historyRowsOf(rows: List<Pair<String, Long>>): List<HistoryRow> {
    if (rows.isEmpty()) return emptyList()

    val names = LinkedHashMap<String, String>()          // key → 显示名
    val seasons = LinkedHashMap<String, MutableSet<Int>>() // key → 季号
    val lastAt = HashMap<String, Long>()                 // key → 最后一次观看

    rows.forEach { (rawTitle, at) ->
        val info = EpisodeIndex.analyze(rawTitle)
        val key = info.seriesKey.ifBlank {
            info.displayTitle.ifBlank { rawTitle }
        }
        names.putIfAbsent(key, info.displayTitle.ifBlank { rawTitle })
        val set = seasons.getOrPut(key) { linkedSetOf() }
        info.season?.let { set += it }
        val previous = lastAt[key]
        if (previous == null || at > previous) lastAt[key] = at
    }

    return names.keys
        .map { key ->
            HistoryRow(
                title = names.getValue(key),
                seasons = seasons.getValue(key).sorted(),
                lastWatchedAt = lastAt[key] ?: 0L,
            )
        }
        .sortedByDescending { it.lastWatchedAt }
}

/**
 * 续播进度存储。
 *
 * 两张表的小项目，所以没用 Room —— 省掉 KSP 插件和它的版本矩阵，
 * 也让第一次构建少一个可能失败的环节。db 本身由 [AppDatabase] 统一持有。
 */
class ProgressStore(context: Context) {

    private val appContext = context.applicationContext
    private val db get() = AppDatabase.db(appContext)

    /**
     * 保存进度。两个刻意的细节：
     * - 前 5 秒不记，避免"刚点开就退出"污染最近列表；
     * - 片尾（≥95%）**照样记录**，只把位置压到"时长 − 1 秒"。
     *   以前这里直接删记录，结果是一个看到 98% 的片子下次点进去从头开始、
     *   也没有任何"重播/继续"的选择。现在保留进度，由播放页在中央给出
     *   「从头播放」按钮，用户想怎么选都行。
     */
    suspend fun save(uri: String, title: String, positionMs: Long, durationMs: Long) =
        withContext(Dispatchers.IO) {
            if (positionMs < 5_000) {
                // 只撤掉"接着看"的那条进度，**不动观看历史** ——
                // 一集早看完了、这次点开 3 秒就退出，不该把历史里的记录也抹掉
                db.delete("progress", "uri = ?", arrayOf(uri))
                return@withContext
            }
            // 位置永远不写满：seek 到正好等于 duration 会让 ExoPlayer 落到端点外
            val pos = if (durationMs > 1_000) {
                positionMs.coerceIn(0L, durationMs - 1_000L)
            } else {
                positionMs.coerceAtLeast(0L)
            }
            val now = System.currentTimeMillis()
            val cv = ContentValues().apply {
                put("uri", uri)
                put("title", title)
                put("position", pos)
                put("duration", durationMs)
                put("updated", now)
            }
            db.insertWithOnConflict(
                "progress", null, cv, SQLiteDatabase.CONFLICT_REPLACE
            )
            // 观看历史单独记一份：清进度（内存清理）不会波及它
            recordWatched(uri, title, now)
        }

    /**
     * 往观看历史里补一条（同一 uri 覆盖成最新时间）。
     *
     * 除了 [save] 之外没有别的调用点：历史只反映"真的看过一会儿"的片子，
     * 和进度记录同一个 5 秒门槛 —— 那样两边不会出现"历史里有一部、进度里没有"的错位。
     */
    private fun recordWatched(uri: String, title: String, at: Long) {
        runCatching {
            db.insertWithOnConflict(
                "watch_history",
                null,
                ContentValues().apply {
                    put("uri", uri)
                    put("title", title)
                    put("updated", at)
                },
                SQLiteDatabase.CONFLICT_REPLACE,
            )
        }
    }

    /** 上次的进度（位置 + 时长）；没记录返回 [ResumePoint] 的 0/0。 */
    suspend fun resumeOf(uri: String): ResumePoint = withContext(Dispatchers.IO) {
        db.rawQuery(
            "SELECT position, duration FROM progress WHERE uri = ?", arrayOf(uri)
        ).use { c ->
            if (c.moveToFirst()) ResumePoint(c.getLong(0), c.getLong(1)) else ResumePoint(0L, 0L)
        }
    }

    suspend fun recent(limit: Int = 20): List<RecentItem> = withContext(Dispatchers.IO) {
        val out = mutableListOf<RecentItem>()
        db.rawQuery(
            "SELECT uri, title, position, duration, updated FROM progress ORDER BY updated DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                out += RecentItem(
                    uri = c.getString(0),
                    title = c.getString(1),
                    positionMs = c.getLong(2),
                    durationMs = c.getLong(3),
                    updatedAt = c.getLong(4),
                )
            }
        }
        out
    }

    /**
     * `uri → 最后更新时间`。
     *
     * 主页分类视图用它判断"这部剧上次看到第几季"：取这部剧里 `updated` 最新的那一集，
     * 它属于哪一季，那一季就是默认选中的季。
     *
     * 读的是 [watch_history] 而不是 progress：清理过进度之后，观众"上次看到第几季"
     * 这件事仍然成立（观看历史还留着 S01 S02），默认季不该跟着退回第一季。
     *
     * 一次查回全表（几十到几百行），比"每部剧各查一次"省掉几十次游标往返；
     * 主页本来就要在刷新时读一次 [recent]，顺手一并取。
     */
    suspend fun lastPlayedByUri(): Map<String, Long> = withContext(Dispatchers.IO) {
        val out = HashMap<String, Long>()
        db.rawQuery("SELECT uri, updated FROM watch_history", null).use { c ->
            while (c.moveToNext()) out[c.getString(0)] = c.getLong(1)
        }
        out
    }

    /**
     * 看过的片子（标题 + 最后观看时间），按时间倒序。
     *
     * 「观看历史」卡片用它聚合：一个 uri 只有一条记录，也就是"看过哪些片子"的
     * 完整清单（点开 5 秒内退出、或者被手动删掉的不算）。
     *
     * 数据来自 [watch_history]，与 progress 是两份 —— 「内存清理」清掉 progress
     * （继续观看 / 续播进度）之后，这份清单原样保留。
     */
    suspend fun watchedTitles(limit: Int = 1_000): List<Pair<String, Long>> =
        withContext(Dispatchers.IO) {
            val out = ArrayList<Pair<String, Long>>()
            db.rawQuery(
                "SELECT title, updated FROM watch_history ORDER BY updated DESC LIMIT ?",
                arrayOf(limit.toString()),
            ).use { c ->
                while (c.moveToNext()) out += c.getString(0) to c.getLong(1)
            }
            out
        }

    /** 聚合好的「观看历史」（同一部剧一行，只到季号）。 */
    suspend fun history(): List<HistoryRow> {
        val rows = watchedTitles()
        // 每条都要跑一遍文件名正则，几百条也别占着主线程
        return withContext(Dispatchers.Default) { historyRowsOf(rows) }
    }

    /**
     * 删掉一条观看记录（进度 + 历史一起删）。
     *
     * 「继续观看」右侧的「删除」用它：这条片子从「继续观看」里消失，也不会再自动续播
     * （进度没了，下次点进去就是从头开始）；同时它在「观看历史」里的那一条也一并消失 ——
     * 用户的动作是"删掉这部的观看记录"，只删一半会让两处对不上。
     */
    suspend fun delete(uri: String) = withContext(Dispatchers.IO) {
        db.delete("progress", "uri = ?", arrayOf(uri))
        db.delete("watch_history", "uri = ?", arrayOf(uri))
    }
}
