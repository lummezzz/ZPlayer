package com.allplayer.data

import com.allplayer.ui.i18n.I18n
import java.util.Locale

/**
 * 分类视图里的一部剧。
 *
 * [seasons] 是这部剧**真实识别到**的季号（升序）。界面上的季切换一律用它：
 * 只有一季也照样画（`S01` 红字），认不出季时为空 —— 文件名里根本没写季，
 * 编一个 `S01` 出来只会让人误以为文件是分季的。
 *
 * [episodes] 的 `season` 已经归一过：文件名没写季的按第一季归档，
 * 保证它一定能在某一季的网格里被点到，而不是永远消失。
 */
data class SeriesEntry(
    val title: String,
    val episodes: List<Episode>,
    val seasons: List<Int>,
)

/** 分类视图里的一部单片（电影 / 认不出剧名的视频）。 */
data class SingleEntry(
    val item: VideoItem,
    /** 去掉扩展名、集号、清晰度标记之后的名字。 */
    val displayName: String,
)

/** 主页分类视图的分组结果：先剧集，再单片。 */
data class LibraryGroups(
    val series: List<SeriesEntry> = emptyList(),
    val singles: List<SingleEntry> = emptyList(),
)

/** 一部剧在「季 × 集」方向上的位置；季号进高位，集号进低位。 */
private const val SEASON_STRIDE = 10_000L

/**
 * 一条视频在它所属那部剧里的位置。
 *
 * 「继续观看」只关心一件事：**这一集后面还有没有下一集**（[hasNext]）。
 * 有的话，哪怕这集已经看完，也值得留在列表里当"接着往下看"的入口；
 * 没有的话（片尾 / 电影 / 认不出集号），看完了就没什么可继续的了。
 */
data class SeriesSlot(
    /** 同剧的稳定身份（归一化剧名 key），也用来判"继续观看里有没有同名剧"。 */
    val seriesKey: String,
    /** 本条的位置；认不出集号（电影 / `1.mkv`）时为 null。 */
    val order: Long?,
    /** 同剧最靠后的位置；[order] 为 null 时无意义。 */
    val maxOrder: Long,
) {
    /** 后面还有没有一集。认不出集号的一律当"没有"。 */
    val hasNext: Boolean get() = order != null && order < maxOrder
}

/**
 * 把平铺的视频列表分成「剧集」和「单片」，供主页的分类视图使用。
 *
 * 判据全在文件名上（[EpisodeIndex] 那套正则）：
 * - 同一部剧 = 去掉集号 / 清晰度标记后剩下的「剧名 key」相同；
 * - 一个 key 有 **2 个以上**文件、且其中至少一个认得出集号 → 剧集；
 * - 只有 **1 个**文件时，看集号是不是"强信号"（`S01E01` / `第3集` / `EP03`）——
 *   是就当剧集（只有一集也照样画 `S01` + 一个方框），
 *   不是就等于认不出集号（`Dune.Part.2.mkv`），按单片列。
 *
 * 组与片都保持**输入顺序**（媒体库是按修改时间倒序给的），
 * 所以最近放进来的剧 / 片自然排在前面，不需要再排序。
 */
object LibraryIndex {

    /** 认成剧集的最少文件数。 */
    private const val MIN_EPISODES = 2

    fun group(videos: List<VideoItem>): LibraryGroups {
        if (videos.isEmpty()) return LibraryGroups()

        val analyzed = videos.map { it to EpisodeIndex.analyze(it.title) }
        return groupAnalyzed(analyzed)
    }

    /**
     * 同 [group]，但直接吃已经解析好的结果（与输入一一对应）。
     *
     * 主页的流程是「排序 → 分组」，两步用的是同一份文件名解析结果 ——
     * 以前排序算一遍、分组又算一遍，等于每个文件名都跑两遍那七八个正则。
     */
    internal fun groupAnalyzed(analyzed: List<Pair<VideoItem, NameInfo>>): LibraryGroups {
        if (analyzed.isEmpty()) return LibraryGroups()

        val series = mutableListOf<SeriesEntry>()
        val singles = mutableListOf<SingleEntry>()
        // 用 LinkedHashMap 是为了保住"第一次出现"的顺序 —— 剧集块也跟着最近修改走
        val buckets = LinkedHashMap<String, MutableList<Pair<VideoItem, NameInfo>>>()

        analyzed.forEach { (item, info) ->
            if (info.seriesKey.isEmpty()) {
                // 文件名归一化后一个字都不剩（`1.mkv`、`02.mp4`），没法归组
                singles += SingleEntry(item, EpisodeIndex.displayNameOf(info, item.title))
            } else {
                buckets.getOrPut(info.seriesKey) { mutableListOf() } += item to info
            }
        }

        buckets.forEach { (_, group) ->
            // 只有一个文件时，只有"强集号"（S01E01 / 第3集 / EP03）才算剧集 ——
            // 让 `Stranger.Things.S01E01.mkv` 单独一个文件也画成选集；
            // 而 `Dune.Part.2.mkv` 的结尾 2 只是弱信号，不能凭它就变"第 2 集"
            val looksLikeSeries = if (group.size >= MIN_EPISODES) {
                group.any { it.second.number != null }
            } else {
                group.single().second.strong
            }
            if (!looksLikeSeries) {
                group.forEach { (item, info) ->
                    singles += SingleEntry(item, EpisodeIndex.displayNameOf(info, item.title))
                }
                return@forEach
            }

            val knownSeasons = group.mapNotNull { it.second.season }.distinct().sorted()
            // 文件名没写季的（`第3集` / `EP03`）归到最小的那一季：不归的话它永远不出现在
            // 任何一季的网格里，点了「全部视频」反而看不见这一集
            val fallbackSeason = knownSeasons.firstOrNull() ?: 1

            val episodes = group
                .map { (item, info) ->
                    Episode(item, info.label, info.number, info.season ?: fallbackSeason)
                }
                .sortedWith(
                    compareBy(
                        { it.season ?: Int.MAX_VALUE },
                        { it.number ?: Int.MAX_VALUE },
                        { it.item.title.lowercase(Locale.US) },
                    )
                )

            series += SeriesEntry(
                title = pickTitle(group.map { it.second.displayTitle }),
                episodes = episodes,
                seasons = knownSeasons,
            )
        }

        return LibraryGroups(series = series, singles = singles)
    }

    /**
     * 这部剧**上次看到**的是第几季。
     *
     * [playedAt] 是 `uri → 最后更新时间`（[ProgressStore.lastPlayedByUri]）：在这部剧的
     * 各集里挑 `updated` 最新的那一集，它属于哪一季，哪一季就是主页默认选中的季
     * （用户看到 `S02E05`，重新打开 App 时 `S02` 就该是红的、下面直接列出第二季的集）。
     *
     * 没有任何进度记录、或记录都对不上（片子被移走 / 记录被删）时返回 null，
     * 由调用方回落到第一季 —— 这里不替它决定默认值。
     */
    fun lastWatchedSeason(episodes: List<Episode>, playedAt: Map<String, Long>): Int? =
        lastWatchedSeasonOf(episodes.map { it.item.uri.toString() to it.season }, playedAt)

    /**
     * [lastWatchedSeason] 的本体：输入换成「uri 字符串 + 季号」，不碰 `android.net.Uri`。
     *
     * 拆出来是为了能在普通 JVM 单测里跑（`Uri.parse` 在本地单测里只会返回 null）。
     */
    internal fun lastWatchedSeasonOf(
        entries: List<Pair<String, Int?>>,
        playedAt: Map<String, Long>,
    ): Int? {
        if (playedAt.isEmpty()) return null
        var season: Int? = null
        var latest = Long.MIN_VALUE
        entries.forEach { (uri, entrySeason) ->
            // 认不出季号的集不参与判断：它给不出"第几季"，跳过它去找更早一次能确定的观看。
            // （分类视图里这种集其实已经被归一过季号，这里只是兜底）
            if (entrySeason == null) return@forEach
            val at = playedAt[uri] ?: return@forEach
            // 严格大于：同一时间戳时保住先遇到的那一集，结果与列表顺序一致
            if (at > latest) {
                latest = at
                season = entrySeason
            }
        }
        return season
    }

    /**
     * `uri → 它在那部剧里的位置`（[SeriesSlot]），供「继续观看」判断"还有没有下一集"。
     *
     * 判据与分组一致：同一 [NameInfo.seriesKey] 算一部剧，位置是「季 × 10000 + 集」，
     * 没写季号的按该剧最小已知季归档（与 [groupAnalyzed] 同一套兜底），
     * 认不出集号的条目 [SeriesSlot.order] 为 null（电影没有"下一集"）。
     *
     * 必须吃**全库**的解析结果，而不是当前搜索结果的子集 —— 否则搜到《某剧》时，
     * 没被搜到的下一集会"不存在"，刚看完的这集就被误判成最后一集了。
     */
    internal fun seriesSlots(analyzed: List<Pair<VideoItem, NameInfo>>): Map<String, SeriesSlot> {
        if (analyzed.isEmpty()) return emptyMap()

        // 每部剧的最小已知季：给没写季号的集兜底，保证它和写了的季能排在同一条线上
        val minSeason = HashMap<String, Int>()
        analyzed.forEach { (_, info) ->
            val key = info.seriesKey
            val season = info.season ?: return@forEach
            if (key.isEmpty()) return@forEach
            val current = minSeason[key]
            if (current == null || season < current) minSeason[key] = season
        }

        val rows = ArrayList<Triple<String, String, Long?>>(analyzed.size)
        val maxOrder = HashMap<String, Long>()
        analyzed.forEach { (item, info) ->
            val key = info.seriesKey
            val number = info.number
            val order = if (key.isEmpty() || number == null) {
                null
            } else {
                val season = info.season ?: minSeason[key] ?: 1
                season * SEASON_STRIDE + number
            }
            if (order != null) {
                val current = maxOrder[key]
                if (current == null || order > current) maxOrder[key] = order
            }
            rows += Triple(item.uri.toString(), key, order)
        }

        return rows.associate { (uri, key, order) ->
            // maxOrder 此时已收全（上面那个循环先跑完），可以直接读
            uri to SeriesSlot(key, order, if (order == null) 0L else maxOrder[key] ?: order)
        }
    }

    /**
     * 剧名取组里出现最多的那个「干净名字」。
     *
     * 同一部剧各集的文件名常常只差集号，偶尔有一集带着别的后缀
     * （`Show 第二季`），少数服从多数比"拿第一集的名字"稳。
     */
    private fun pickTitle(titles: List<String>): String {
        val cleaned = titles.map { it.trim() }.filter { it.isNotBlank() }
        if (cleaned.isEmpty()) return I18n.t("未命名")
        return cleaned.groupingBy { it }.eachCount()
            .maxByOrNull { it.value }
            ?.key
            ?: cleaned.first()
    }
}
