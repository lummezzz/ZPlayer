package com.allplayer.data

import java.text.CollationKey
import java.text.Collator
import java.util.Locale

/**
 * 「选集」条目：同目录里同一部剧的某个视频文件。
 *
 * [label] 是从文件名里抠出来的集号（`S01E03` / `第3集`），识别不到就是 null；
 * [number] 是**季内集号**（`S01E03` → 3，`第3集` → 3），只用来排序和显示。
 *
 * 排序不靠把季号拼进集号（`季 × 1000 + 集`）—— 那套编码在"季号缺失"的条目上
 * 和"有季号"的条目量纲不同（`第11集` 是 11，`S01E11` 是 1011），混在一处排序
 * 会把 `第11集` 排到 `S01E01` 前面。改成「先比季号、再比季内集号」就一致了。
 */
data class Episode(
    val item: VideoItem,
    val label: String?,
    val number: Int?,
    /** 季号；文件名里没有季信息（`第3集` / `EP03`）时为 null。 */
    val season: Int? = null,
) {
    /**
     * 选集网格里显示的集号：`01`、`02`……
     *
     * **不带 `E` 前缀**：格子本来就排在「S01」季标题下面，前面再加个 E 反而重复。
     * 识别不到集号时退回 [label]（再不行就空）。
     */
    val episodeCode: String?
        get() {
            val n = number ?: return label
            return EpisodeIndex.episodeCodeOf(n)
        }
}

/** 从文件名里解析出来的信息。 */
internal data class NameInfo(
    val seriesKey: String,
    val label: String?,
    /**
     * **季内集号**（`S01E03` → 3，`第3集` → 3），不掺季号。
     *
     * 早先这里存的是「季 × 1000 + 集」，但"没季号"的条目存的是裸集号，
     * 两种量纲混在一处比大小会乱序（`第11集`=11 会排到 `S01E01`=1001 前面）。
     * 现在统一成季内集号，季号由 [season] 单独负责。
     */
    val number: Int?,
    val season: Int? = null,
    /** 去掉集号、清晰度、发布组之后的"干净"名字，分类视图拿它当剧名 / 片名。 */
    val displayTitle: String = "",
    /**
     * **分集名**：集号之后、第一个发布标记之前的那一段（`The.Beast.in.Me`）。
     *
     * 认不出集号、或者集号后面紧跟着发布信息时都是空串。
     * 它跟 [displayTitle] 分开存，因为两者在界面上是分开显示的：
     * `MobLand S01 E10 The Beast in Me` —— 剧名、季集、分集名三段。
     */
    val episodeTitle: String = "",
    /**
     * 集号是不是"强信号"：`S01E01` / `第3集` / `EP03` 算强，
     * 结尾孤零零的数字（`Dune.Part.2`）和括号数字算弱。
     *
     * 分组时只有强信号能凭**单个文件**判定成剧集 —— 否则《Dune Part 2》
     * 会被当成"第 2 集"，然后画成一排只有一个方框的选集。
     */
    val strong: Boolean = false,
)

/**
 * 从文件名里识别「同一部剧」和「第几集」。
 *
 * 做法：先用正则把集号挖出来并从文件名里删掉，剩下的部分去掉清晰度 / 编码 / 语言标记，
 * 归一化成「剧名 key」，两个文件 key 相同才算同一部剧。
 * 不依赖 MediaStore 的 bucket —— 同一个目录里经常堆了好几部剧，按目录分组会串台。
 */
object EpisodeIndex {

    /**
     * 从同目录的其它视频里挑出和 [currentTitle] 同一部剧的，按集号升序。
     *
     * 命名乱到完全对不上时（比如 `1.mkv` / `2.mkv`）退化成「整个目录」，
     * 至少卡片不会是空的。
     */
    fun build(siblings: List<VideoItem>, currentTitle: String): List<Episode> {
        if (siblings.isEmpty()) return emptyList()

        val currentKey = analyze(currentTitle).seriesKey
        val analyzed = siblings.map { it to analyze(it.title) }
        val sameSeries = analyzed.filter { (_, info) ->
            currentKey.isNotEmpty() && info.seriesKey == currentKey
        }
        val chosen = if (sameSeries.isNotEmpty()) sameSeries else analyzed

        /*
         * 没写季号的条目（第 04 集 / EP04）归到本组已知的最小季号。
         *
         * 不归的话它会变成 season=null，在播放器的选集面板里被单独拆成一个
         * "其他"分组，和同一部的其它集分开显示 —— 主页分类视图那边已经按
         * 同样的规则归一了，两处不一致。整组都没写季号时保持 null，
         * 面板因此不画季标题（那部片子本来就没有季的概念）。
         */
        val knownSeason = chosen.mapNotNull { it.second.season }.minOrNull()
        val episodes = chosen.map { (item, info) ->
            Episode(item, info.label, info.number, info.season ?: knownSeason)
        }

        return episodes.sortedWith(
            compareBy(
                { it.season ?: Int.MAX_VALUE },
                { it.number ?: Int.MAX_VALUE },
                { it.item.title.lowercase(Locale.US) },
            )
        )
    }

    /**
     * 主页行里显示的片名：**剧名 + 季数 + 集数 + 分集名**，其余全不要。
     *
     * `MobLand.S01E10.The.Beast.in.Me.2160p.AMZN.WEB-DL.DDP5.1.Atmos.H.265.mkv`
     * → `MobLand S01 E10 The Beast in Me`；
     * `Dune.Part.2.2024.2160p.mkv` → `Dune Part 2`
     * （认不出**强**集号时不硬塞一个「第2集」，那个 2 本来就是片名的一部分）。
     *
     * 四段之间一律用空格分隔：季与集之间留空是刻意的（`S01 E10` 而不是 `S01E10`），
     * 肉眼看过去能一眼分清"第几季"和"第几集"。
     *
     * 列表模式 / 继续观看都用它 —— 用户在这些地方只想认片，不想看发布信息。
     */
    fun displayName(title: String): String = displayNameOf(analyze(title), title)

    /**
     * 同 [displayName]，但直接吃已经解析好的结果（与 [NameInfo] 一一对应）。
     *
     * 主页分类视图分组时手里已经有解析结果了，不用再跑一遍那七八个正则。
     */
    internal fun displayNameOf(info: NameInfo, fallback: String): String {
        val parts = ArrayList<String>(4)
        info.displayTitle.trim().takeIf { it.isNotEmpty() }?.let { parts += it }
        // 只有"强"集号才显示：结尾孤零零的数字（`Dune.Part.2`）不是集号
        info.label?.takeIf { info.strong }?.let { raw ->
            val spaced = spacedLabel(raw)
            val season = info.season
            // 集号自带季号时（`S01E03` → `S01 E03`）已经有了；
            // 中文季 / 英文季认出来的季号要自己补一个（`第一季.第03集` → `S01 E03`）
            parts += if (season != null && season > 0 && !spaced.contains(' ')) {
                "${seasonLabel(season)} $spaced"
            } else {
                spaced
            }
        }
        info.episodeTitle.trim().takeIf { it.isNotEmpty() }?.let { parts += it }
        return if (parts.isEmpty()) fallback else parts.joinToString(" ")
    }

    /** `1` → `S01`。跟发布命名一致，比「第一季」短，一排季号也不挤。 */
    private fun seasonLabel(season: Int): String =
        String.format(Locale.US, "S%02d", season)

    /**
     * 集号文字：`1` → `01`，`12` → `12`，`100` → `100`。
     *
     * 两位起步补齐，但不截断 —— 超过 99 集的长篇照样显示 `100`，
     * 老写法用 `%1000` 编码时 `100` 会变成 `00`，那是另一个时代的事。
     */
    internal fun episodeCodeOf(n: Int): String = String.format(Locale.US, "%02d", n)

    /**
     * 显示用的集号：`S01E03` → `S01 E03`。
     *
     * 季与集之间留一个空格，肉眼扫的时候能一眼分出"第几季"和"第几集"；
     * 认不出来的集号（`第3集`，已经统一成 `E03`）原样返回。
     *
     * 注意 `E` 必须自己拼回去 —— 它在正则的捕获组外面（`([Ss]\d+)E(\d+)`），
     * 只拼两个组会得到 `S01 03`。
     */
    private fun spacedLabel(label: String): String =
        SXX_EXX.replace(label) { "${it.groupValues[1]} E${it.groupValues[2]}" }

    /**
     * 「全部视频」按片名从小到大排。
     *
     * 先比干净片名（`MobLand` / `漫长的季节`），同名再比季号、集号 ——
     * 纯字符串比较会把 `S01 E10` 排到 `S01 E09` 前面。
     *
     * 每条的解析结果只算一次（[analyze] 要跑好几个正则，放进比较器里会算成
     * O(n log n) 次），所以先映射成 (item, 名字, 季, 集) 再排。
     */
    fun sortedByName(videos: List<VideoItem>): List<VideoItem> =
        sortedWithInfo(videos).map { it.first }

    /**
     * 同 [sortedByName]，但把解析结果一并返回（与输入一一对应）。
     *
     * 主页接着还要做分类分组，那一步用的是同一份解析结果 ——
     * 以前两边各跑一遍 [analyze]，等于每个文件名都过两遍那七八个正则。
     */
    internal fun sortedWithInfo(videos: List<VideoItem>): List<Pair<VideoItem, NameInfo>> {
        if (videos.size < 2) return videos.map { it to analyze(it.title) }
        // 用 ICU 的排序规则而不是 compareTo：中文按拼音（`阿凡达` 在 `变形金刚` 前）、
        // 英文按字母、数字按数值感觉走，比按 Unicode 码位排更接近"从小到大"的直觉。
        // Collator 不是线程安全的，所以每次调用自己造一个，排序键也只算一遍
        val collator = Collator.getInstance(Locale.CHINA)

        val rows = videos.map { item -> item to analyze(item.title) }

        /*
         * 同一剧名下的"最小已知季号"，用来给没写季号的条目兜底。
         *
         * 一部剧里混着两种命名很常见（`MobLand.S01E03` 和 `MobLand 第04集`），
         * 后者认不出季号。不兜底的话它会被当成"第 0 季"，排到所有 S01 前面去。
         */
        val minSeasonByName = HashMap<String, Int>()
        rows.forEach { (_, info) ->
            val season = info.season ?: return@forEach
            val key = info.displayTitle
            if (key.isEmpty()) return@forEach
            val current = minSeasonByName[key]
            if (current == null || season < current) minSeasonByName[key] = season
        }

        val sorted = rows
            .map { (item, info) ->
                val key = info.displayTitle
                SortRow(
                    item = item,
                    info = info,
                    name = collator.getCollationKey(key.ifBlank { item.title }),
                    season = info.season ?: (if (key.isEmpty()) 0 else minSeasonByName[key] ?: 0),
                    number = info.number ?: Int.MAX_VALUE,
                )
            }
            .sortedWith(
                compareBy(
                    { it.name },
                    { it.season },
                    { it.number },
                    { it.item.title.lowercase(Locale.US) },
                )
            )
        return sorted.map { it.item to it.info }
    }

    /** [sortedWithInfo] 的中间结果，只为少算几遍正则、少造几个排序键。 */
    private data class SortRow(
        val item: VideoItem,
        val info: NameInfo,
        val name: CollationKey,
        val season: Int,
        val number: Int,
    )

    /**
     * 解析单个文件名。
     *
     * 同一份结果被两处用：`EpisodeIndex.build` 靠 [NameInfo.seriesKey] 判断"是不是同一部剧"，
     * 主页的分类视图靠 [NameInfo.displayTitle] 当剧名 / 片名。
     */
    internal fun analyze(title: String): NameInfo {
        val hit = findEpisode(title)
        val base = if (hit == null) title else title.removeRange(hit.start, hit.end)
        // 集号之前 / 之后的两段：前者是剧名，后者是分集名（再往后就是发布信息了）
        val prefix = if (hit == null) "" else title.substring(0, hit.start)
        val suffix = if (hit == null) "" else title.substring(hit.end)

        /*
         * 季号有三种写法：
         * ① 集号自带 —— `S01E03`；
         * ② 剧名里的中文季 —— `第一季`；
         * ③ 剧名里的英文季 —— `Season 2`、单独的 `S01`。
         *
         * ② ③ 要**从剧名里摘掉**，否则片名会变成「剧名 第一季 E03」这种别扭的样子。
         * 摘掉之后同一部的第一季、第二季也就归到同一个剧名下，分类视图能合成一季一季地选。
         */
        val seasonHit = if (hit != null && hit.strong && hit.season == null) findSeason(prefix) else null
        val namePrefix = if (seasonHit == null) prefix else prefix.removeRange(seasonHit.start, seasonHit.end)
        val season = hit?.season ?: seasonHit?.number

        /*
         * 剧名 key 取「**集号之前**的那一段」，而不是整条去掉集号后的剩余文本。
         *
         * 集号后面常常还跟着两样东西：
         * ① 集标题 —— `S01E10.The.Beast.in.Me`；
         * ② 发布信息 —— `S01E02.2160p.PMTP.WEB-DL`。
         * 这两样每一集都不一样，拿它们进 key 就会把同一部剧拆成好几组：
         * 实测 `MobLand` 的 5 个文件被分成了 3 组，播放器的选集面板更只列得出 1 集。
         * 集号之前那段才是稳定的剧名。
         */
        val seriesKey = normalize(cleanName(namePrefix).ifBlank { cleanName(base) }.ifBlank { base })

        /*
         * 显示用的片名拆成三段：剧名 / 季集号 / 分集名。
         *
         * 剧名同样只取「集号之前」那段 —— 之前是把整条（去掉集号）一起洗干净的，
         * 结果 `MobLand.S01E10.The.Beast.in.Me` 洗出来是 `MobLand The Beast in Me`，
         * 集标题被当成了剧名的一部分，排序也因此按集标题乱排。
         */
        val seriesName: String
        val episodeTitle: String
        when {
            hit == null -> {
                seriesName = cleanName(title).ifBlank { title }
                episodeTitle = ""
            }
            hit.strong -> {
                // 强集号：集号之前是剧名，集号之后（到第一个发布标记）是分集名
                seriesName = cleanName(namePrefix)
                episodeTitle = cleanEpisodeTitle(suffix)
            }
            else -> {
                /*
                 * 弱信号（结尾孤零零的数字 / 括号数字）：那个数字本来就是片名的一部分，
                 * 不能从片名里挖走 —— `Dune.Part.2` 会被吃成 `Dune Part`。
                 * 所以整条一起洗，集号（也不显示它）留着。
                 */
                seriesName = cleanName(title).ifBlank { title }
                episodeTitle = ""
            }
        }

        return NameInfo(
            seriesKey = seriesKey,
            label = hit?.label,
            number = hit?.number,
            season = season,
            displayTitle = seriesName,
            episodeTitle = episodeTitle,
            strong = hit?.strong == true,
        )
    }

    /**
     * 批量解析：一次算好一批文件名，结果与输入**一一对应**。
     *
     * 主页要先排序再分组，两步用的是同一份解析结果 —— 以前各算一遍，
     * 等于每个文件名都跑两次那七八个正则。改成先批量算一次、后面只传结果。
     */
    internal fun analyzeAll(titles: List<String>): List<NameInfo> =
        titles.map { analyze(it) }

    /**
     * 把文件名收成"能当标题的一段字"。
     *
     * 规则只有一条：**从第一个发布标记开始，后面全都不是片名**。
     * 发布标记 = 分辨率 / 片源 / 编码 / 音轨 / 语言 / 容器 / 平台
     * （`2160p` `WEB-DL` `x265` `DDP5.1` `Atmos` `AMZN` …）。
     *
     * 早先只砍**尾部**散着的标记，遇到
     * `MobLand.S01E01.2160p.AMZN.WEB-DL.DDP5.1.Atmos.H.265.mkv`
     * 会在 `Atmos` 处停下（它后面才是 X265），于是剧名拖着一长串后缀。
     * 现在倒过来找第一个标记，砍掉它和它后面的一切。
     *
     * 开头 / 结尾的 `[发布组]`、`(1080p)` 先整段去掉；片名末尾的年份也去掉
     * （`流浪地球2.2023` → `流浪地球2`，但 `1917` 这种整名就是数字的不动）。
     *
     * 主页的显示名、分类视图的剧名、字幕匹配用的名字都走它 ——
     * 用户在这些地方只想认片，不想看发布信息。
     */
    private fun cleanName(raw: String): String {
        var text = raw

        // 开头可能连着好几层：[Group][SubGroup] Movie.xxx
        // 全部剥掉会一个字不剩时（`[Movie].S01E01`）就保留原样，宁可难看也不给空
        val stripped = LEADING_GROUP.replace(text, " ")
        if (stripped.isNotBlank()) text = stripped

        // 尾部的括号段一般是发布组 / 清晰度，可能连着好几层
        while (true) {
            val trimmed = text.trimEnd()
            val last = trimmed.lastOrNull() ?: break
            if (last != ']' && last != ')' && last != '】' && last != '）') break
            val open = trimmed.indexOfLast { it == '[' || it == '(' || it == '【' || it == '（' }
            // open <= 0 说明整串都在括号里，再砍就什么都不剩
            if (open <= 0) break
            text = trimmed.substring(0, open)
        }

        // 被点号拆散的标记先合回来，否则 `H.265` 会变成 `H` + `265` 两个"正常单词"
        text = H_DOT_CODEC.replace(text) { " ${it.groupValues[1]}${it.groupValues[2]} " }
        text = DDP_DOT.replace(text, " ddp ")
        text = BARE_CHANNEL.replace(text, " ")      // 单独出现的 5.1 / 7.1

        val tokens = text.trim().split(TOKEN_SEP).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return ""

        // 第一个标记之前的才是片名；首 token 就是标记的话（`1080p.movie.mkv`）
        // 整串里只把标记滤掉，不整段砍，避免给出空名字
        val first = tokens.indexOfFirst { isCutMarker(it) }
        val kept = if (first > 0) tokens.take(first) else tokens.filterNot { isCutMarker(it) }

        // 末尾的年份（`Dexter.Resurrection.2025`）也属于发布信息。只删 4 位数，
        // 且删完还有内容 —— `1917` / `2012` 这种整名就是年份的片名不能被吃光
        val trimmed = if (kept.size > 1 && kept.last().toIntOrNull()?.let(::isYear) == true) {
            kept.dropLast(1)
        } else {
            kept
        }

        return trimmed.joinToString(" ").trim().trimEnd('-', '_', '.', '·', ' ')
    }

    /**
     * **分集名**：集号之后、第一个发布标记之前的那一段。
     *
     * 比 [cleanName] 严格一档：分集名里**一个发布标记都不该有**，
     * 所以连"软标记"（`WEB` / `DL` / `HD` / `TS` …）也当成分界 ——
     * 否则 `Show.S01E01.1080p.WEB-DL` 的分集名会变成 `WEB DL`。
     *
     * 开头就是标记的（`1080p.…`）说明压根没有分集名，返回空串；
     * 末尾的年份（`Pilot.2008`）跟年份一样属于发布信息，去掉。
     */
    private fun cleanEpisodeTitle(raw: String): String {
        if (raw.isBlank()) return ""

        // 被点号拆散的标记先合回来，否则 `H.265` 会变成 `H` + `265` 两个"正常单词"
        var text = H_DOT_CODEC.replace(raw) { " ${it.groupValues[1]}${it.groupValues[2]} " }
        text = DDP_DOT.replace(text, " ddp ")
        text = BARE_CHANNEL.replace(text, " ")

        val tokens = text.trim().split(TOKEN_SEP)
            // 纯标点的词（`Show - 03 - Title` 里那个孤零零的 `-`）丢掉
            .filter { it.isNotBlank() && it.any { ch -> ch.isLetterOrDigit() } }
        if (tokens.isEmpty()) return ""

        // 第一个标记之前的就是分集名
        val cut = tokens.indexOfFirst { isMarker(it) || isCutMarker(it) }
        val kept = if (cut < 0) tokens else tokens.take(cut)
        if (kept.isEmpty()) return ""

        val trimmed = if (kept.size > 1 && kept.last().toIntOrNull()?.let(::isYear) == true) {
            kept.dropLast(1)
        } else {
            kept
        }
        return trimmed.joinToString(" ").trim().trimEnd('-', '_', '.', '·', ' ')
    }

    // ------------------------------------------------------------------
    // 集号识别
    // ------------------------------------------------------------------

    private data class Hit(
        val label: String,
        val number: Int,
        val start: Int,
        val end: Int,
        val season: Int? = null,
        /** 见 [NameInfo.strong]：`S01E01` / `第3集` / `EP03` 是强信号，纯数字结尾不是。 */
        val strong: Boolean = false,
    )
    /** S01E03 / S01.E03 / s1e3 */
    private val SXXEXX = Regex("""(?i)(?:^|[^a-z0-9])S(\d{1,2})[\s._-]*E(?:P)?(\d{1,4})(?![0-9])""")

    /** 已经拼好的集号 `S01E03`（[spacedLabel] 用来在季与集之间插空格）。 */
    private val SXX_EXX = Regex("""^([Ss]\d{1,2})[Ee](\d{1,4})$""")

    /** 第01集 / 第十二话 / 第3回 */
    private val ZH_EP = Regex("""第\s*([0-9]{1,4}|[零〇一二三四五六七八九十百两]{1,4})\s*[集话話回期]""")

    /** EP03 / E03 / Episode 3 */
    private val EN_EP = Regex("""(?i)(?:^|[^a-z0-9])E(?:P|PISODE)?[\s._-]*(\d{1,4})(?![0-9])""")

    /** "Sousou no Frieren - 03"：空格 + 连字符 + 集号（限 3 位，不会把年份当集号） */
    private val DASH_EP = Regex("""[\s._]-[\s._]*(\d{1,3})(?![0-9])""")

    /** [03] / （03） */
    private val BRACKET_EP = Regex("""[\[\(【]\s*(\d{1,4})\s*[\]\)】]""")

    /** 末尾的 03 / - 03 / .03 */
    private val TRAIL_EP = Regex("""[\s._-]+(\d{1,4})\s*$""")

    private fun findEpisode(title: String): Hit? {
        SXXEXX.find(title)?.let { m ->
            val season = m.groupValues[1].toIntOrNull() ?: 0
            val ep = m.groupValues[2].toIntOrNull() ?: 0
            return Hit(
                label = String.format(Locale.US, "S%02dE%02d", season, ep),
                number = ep,
                start = m.range.first,
                end = m.range.last + 1,
                season = season,
                strong = true,
            )
        }
        ZH_EP.find(title)?.let { m ->
            val n = zhToInt(m.groupValues[1]) ?: return@let
            return Hit(epLabel(n), n, m.range.first, m.range.last + 1, strong = true)
        }
        EN_EP.find(title)?.let { m ->
            val n = m.groupValues[1].toIntOrNull() ?: return@let
            return Hit(epLabel(n), n, m.range.first, m.range.last + 1, strong = true)
        }
        // `Show - 03` 这种是番剧惯例，单文件也认；后面两条（括号数字 / 结尾数字）
        // 只是"猜"，单文件时不足以证明这是剧集
        DASH_EP.find(title)?.let { m ->
            val n = m.groupValues[1].toIntOrNull() ?: return@let
            return Hit(epLabel(n), n, m.range.first, m.range.last + 1, strong = true)
        }
        BRACKET_EP.find(title)?.let { m ->
            val n = m.groupValues[1].toIntOrNull() ?: return@let
            // 「流浪地球2 (2023)」里的括号数字是年份。认成集号会让一部电影
            // 混进分类视图的剧集里，还会把片名截成「流浪地球2」
            if (isYear(n)) return@let
            return Hit(epLabel(n), n, m.range.first, m.range.last + 1)
        }
        TRAIL_EP.find(title)?.let { m ->
            val n = m.groupValues[1].toIntOrNull() ?: return@let
            // 同上：「xxx.2023.mkv」结尾的四位数是年份
            if (isYear(n)) return@let
            return Hit(epLabel(n), n, m.range.first, m.range.last + 1)
        }
        return null
    }

    /** 认不出季号的集号：`第12集` / `EP12` 统一写成 `E12`，和 `S01 E12` 是同一套写法。 */
    private fun epLabel(n: Int): String = String.format(Locale.US, "E%02d", n)

    // ------------------------------------------------------------------
    // 季号识别（集号没自带季时，从剧名里找）
    // ------------------------------------------------------------------

    /** 剧名里单独写出来的季号。 */
    private data class SeasonHit(val number: Int, val start: Int, val end: Int)

    /** `第一季` / `第 2 季` / `第十季` —— 中文剧名最常见的季写法。 */
    private val ZH_SEASON = Regex("""第\s*([0-9]{1,2}|[零〇一二三四五六七八九十]{1,3})\s*季""")

    /** `Season 2` / `Season2`。 */
    private val EN_SEASON = Regex("""(?i)(?:^|[^a-z0-9])Season[\s._-]*([0-9]{1,2})(?![0-9])""")

    /**
     * 单独的 `S01`（后面不跟 `E`）：`剧名.S01.第03集`。
     *
     * 只在集号已经认出来、但集号里没带季时才找它，所以 `S01E03` 不会走这条路。
     */
    private val S_ONLY = Regex("""(?i)(?:^|[^a-z0-9])S(\d{1,2})(?![0-9Ee])""")

    /**
     * 在剧名里找季号，返回它在 [text] 里的位置。
     *
     * 中文写法优先 —— `第一季` 比 `Season 1` 更常见，也更不容易误伤。
     */
    private fun findSeason(text: String): SeasonHit? {
        ZH_SEASON.find(text)?.let { m ->
            val n = zhToInt(m.groupValues[1]) ?: return@let
            return SeasonHit(n, m.range.first, m.range.last + 1)
        }
        EN_SEASON.find(text)?.let { m ->
            val n = m.groupValues[1].toIntOrNull() ?: return@let
            return SeasonHit(n, m.range.first, m.range.last + 1)
        }
        S_ONLY.find(text)?.let { m ->
            val n = m.groupValues[1].toIntOrNull() ?: return@let
            return SeasonHit(n, m.range.first, m.range.last + 1)
        }
        return null
    }

    /** 四位数里的 19xx / 20xx 一律当成年份，不当集号。 */
    private fun isYear(n: Int): Boolean = n in 1900..2099

    // ------------------------------------------------------------------
    // 剧名归一化
    // ------------------------------------------------------------------

    /** 开头的 `[发布组]` / `(字幕组)`，允许连着好几层。 */
    private val LEADING_GROUP = Regex("""^\s*(?:[\[\(【（{][^\]\)】）}]*[\]\)】）}]\s*)+""")

    /** 按空白 / 下划线 / 点切词。**不切连字符** —— `Spider-Man` 是一个词，`HEVC-PSA` 另外判。 */
    private val TOKEN_SEP = Regex("""[\s._]+""")

    /** `H.265` / `H264` / `x.265` —— 点号被当分隔符会把编码拆成两截。 */
    private val H_DOT_CODEC = Regex("""(?i)\b([xh])\.(26[45])\b""")

    /** `DDP5.1` / `DD5.1` / `DTS7.1`。 */
    private val DDP_DOT = Regex("""(?i)\b(ddp?|dts|ac3|eac3)\.?[257]\.1\b""")

    /** 单独出现的 `5.1` / `7.1` / `2.0`（声道）。前后必须是分隔符，否则 `2019.1080p` 里的 `9.1` 也会中招。 */
    private val BARE_CHANNEL = Regex("""(?i)(?:^|[\s._])[0-9]\.[0-9](?:$|[\s._])""")

    /** 1080p / 720i / 480p —— 三位或四位的行数 + p/i。 */
    private val RESOLUTION = Regex("""^\d{3,4}[pi]$""")

    /** 6CH / 2CH。 */
    private val CHANNELS = Regex("""^\d{1,2}ch$""")

    /** DDP5 / AAC2 / DD5 —— 音轨名后跟声道数。 */
    private val AUDIO = Regex("""^(dd|ddp|dts|ac3|eac3|aac|truehd|atmos|flac|opus|mp3|pcm)\d{0,2}$""")

    /**
     * 出现这些就说明"片名到此为止"：分辨率、片源、编码、音轨、HDR、语言、
     * 容器、流媒体平台。原文里的 `.` `-` 在比较前都会被抹掉（`WEB-DL` ≡ `webdl`）。
     */
    private val CUT = setOf(
        "2160p", "1440p", "1080p", "1080i", "720p", "576p", "480p", "4k", "8k", "uhd", "fullhd",
        "hdr", "hdr10", "hdr10plus", "dv", "dovi", "dolby", "vision", "sdr",
        "bluray", "blu", "bdrip", "brrip", "bdremux", "webrip", "webdl", "hdtv",
        "dvdrip", "remux", "hdrip", "hdcam", "hdts",
        "x264", "x265", "h264", "h265", "hevc", "avc", "av1", "vp9",
        "10bit", "8bit", "hi10p",
        "aac", "ac3", "eac3", "dd", "ddp", "dts", "truehd", "atmos", "flac", "opus", "mp3", "pcm", "lpcm",
        "chs", "cht", "chi", "zho", "eng", "jpn", "kor", "gb", "big5", "jpnchs", "chseng",
        "mkv", "mp4", "m4v", "avi", "mov", "wmv", "flv", "m2ts", "mts", "webm",
        "amzn", "nf", "dsnp", "hmax", "atvp", "pcok", "itunes", "hulu",
    )

    /**
     * 只在归一化时过滤、**不当作截断点**的标记。
     *
     * 这些词片名里真的会出现（`Web of Lies`、`HD`…），一旦拿来截断就会把片名砍掉半截；
     * 但 `WEB-DL` 被拆成 `WEB` + `DL` 之后，归一化又必须把它们滤掉，否则同一部剧
     * 因为片源不同就分成两组。
     */
    private val SOFT = setOf("web", "dl", "rip", "bd", "hd", "sd", "dvd", "ts", "cam", "tc")

    /** 单个词是不是发布标记（用于归一化过滤）。 */
    private fun isMarker(token: String): Boolean {
        val flat = token.lowercase(Locale.US).filter { it.isLetterOrDigit() }
        if (flat.isEmpty()) return false
        if (flat in CUT || flat in SOFT) return true
        if (RESOLUTION.matches(flat)) return true
        if (CHANNELS.matches(flat)) return true
        if (AUDIO.matches(flat)) return true
        return false
    }

    /** 能不能当"片名到此为止"的界标。`HEVC-PSA` 这种带发布组的，看连字符前半截。 */
    private fun isCutMarker(token: String): Boolean {
        if (isMarker(token) && token.lowercase(Locale.US).filter { it.isLetterOrDigit() } !in SOFT) {
            return true
        }
        val head = token.substringBefore('-')
        return head != token && isCutMarker(head)
    }

    /**
     * 去掉括号里的发布组 / 字幕组、所有标点、以及发布标记，转小写。
     * 中文没有空格分词，所以最后是"残留 token 拼起来"，不做任何语言处理。
     *
     * 先做和 [cleanName] 一样的点号合并：`H.265` 不并回来会被拆成 `h` + `265`，
     * 两个"非标记"留在 key 里 —— 同部剧两季用不同编码时，key 就不一样了。
     */
    private fun normalize(title: String): String {
        var text = title.lowercase(Locale.US)
        text = H_DOT_CODEC.replace(text) { " ${it.groupValues[1]}${it.groupValues[2]} " }
        text = DDP_DOT.replace(text, " ddp ")
        text = BARE_CHANNEL.replace(text, " ")
        return text
            .replace(Regex("""[\[\(（【{].*?[\]\)）】}]"""), " ")
            .replace(Regex("""[^\p{L}\p{N}]+"""), " ")  // 标点、下划线、点 → 空格
            .split(' ')
            .filter { it.isNotBlank() && !isMarker(it) }
            .joinToString(" ")
    }

    /** 中文数字（一到九十九，够用）→ Int。 */
    private fun zhToInt(raw: String): Int? {
        raw.toIntOrNull()?.let { return it }
        val digits = mapOf(
            '零' to 0, '〇' to 0, '一' to 1, '二' to 2, '两' to 2, '三' to 3,
            '四' to 4, '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9,
        )
        var value = 0
        for (ch in raw) {
            when {
                ch == '十' -> value = if (value == 0) 10 else value * 10
                ch == '百' -> value = if (value == 0) 100 else value * 100
                digits.containsKey(ch) -> value += digits.getValue(ch)
                else -> return null
            }
        }
        return value.takeIf { it > 0 }
    }
}
