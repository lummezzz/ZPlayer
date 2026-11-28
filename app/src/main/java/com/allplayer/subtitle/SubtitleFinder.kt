package com.allplayer.subtitle

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.allplayer.data.EpisodeIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/** 一个候选外挂字幕。score 越高越可能是这个视频的。 */
data class SubtitleCandidate(
    val file: File,
    val score: Float,
) {
    val label: String get() = file.name
}

/**
 * 在视频所在目录里找同名/近名外挂字幕。
 *
 * 匹配不是简单的 `startsWith`，因为片源命名普遍是
 * `Movie.2024.2160p.WEB-DL.DDP5.1.DV.HDR.H.265.mkv`，
 * 而字幕叫 `Movie.2024.chs.srt` —— 两者原始字符串毫无包含关系。
 * 所以先把两边的"技术标签"（分辨率/编码/HDR/音轨/语言）全部剥掉，
 * 再按规范化后的相似度排序。
 *
 * 目录取法三种都覆盖：file:// 直读、MediaStore 的 DATA 列、
 * SAF 的 documentId（primary:Movies/xxx）。拿不到目录就安静返回空列表，
 * 不影响播放，用户仍可手动加载字幕。
 */
object SubtitleFinder {

    private val EXTS = setOf("srt", "ass", "ssa", "vtt", "ttml", "dfxp", "smi", "sub")

    /** 常见字幕子目录（蓝光原盘/压制组习惯把字幕放子文件夹）。 */
    private val SUB_DIRS = listOf("", "Subs", "Sub", "Subtitles", "subtitles", "字幕", "字幕文件")

    private const val MIN_SCORE = 0.55f

    /** 视频文件自身的扩展名，用于从显示名里判断是否需要去掉后缀。 */
    private val VIDEO_EXTS = setOf(
        "mkv", "mp4", "m4v", "avi", "ts", "m2ts", "mov", "wmv", "flv", "webm", "rmvb", "rm", "mpg", "mpeg",
    )

    suspend fun find(
        context: Context,
        videoUri: Uri,
        videoTitle: String,
    ): List<SubtitleCandidate> = withContext(Dispatchers.IO) {
        val dir = runCatching { resolveDir(context, videoUri) }.getOrNull()
            ?: return@withContext emptyList()
        if (!dir.isDirectory) return@withContext emptyList()

        val videoKey = normalize(videoTitle)
        if (videoKey.isEmpty()) return@withContext emptyList()
        // "名称 + 季 + 集"这一套用原始文件名算（normalize 会把 `[01]` 这种括号段整段删掉）
        val videoTitleKey = titleKey(videoTitle)

        val out = mutableListOf<SubtitleCandidate>()
        SUB_DIRS.forEach { sub ->
            val target = if (sub.isEmpty()) dir else File(dir, sub)
            if (!target.isDirectory) return@forEach
            val children = runCatching { target.listFiles() }.getOrNull() ?: return@forEach
            children.forEach { f ->
                if (!f.isFile) return@forEach
                if (f.extension.lowercase() !in EXTS) return@forEach
                // 不用 length() == 0 过滤：分区存储下读不到内容的文件 length 也是 0，
                // 会把能读的字幕一起误杀；canRead() 才是真的能不能打开
                if (!f.canRead()) return@forEach
                // 先按"名称 + 季 + 集"判一次；对不上再退回原来的字符串相似度
                val score = keyScore(videoTitleKey, titleKey(f.name))
                    ?: score(videoKey, normalize(f.name))
                if (score >= MIN_SCORE) out += SubtitleCandidate(f, score)
            }
        }

        out.distinctBy { it.file.absolutePath }
            .sortedWith(
                compareByDescending<SubtitleCandidate> { it.score }
                    .thenByDescending { chineseHint(it.file.name) }
                    .thenBy { it.file.name.length }
            )
    }

    // ------------------------------------------------------------------
    // 目录定位
    // ------------------------------------------------------------------

    private fun resolveDir(context: Context, uri: Uri): File? = when {
        uri.scheme == "file" -> uri.path?.let { File(it).parentFile }
        uri.scheme == "content" && isDocumentUri(uri) -> documentDir(uri)
        uri.scheme == "content" -> mediaStoreDir(context, uri)
        else -> null
    }

    /** SAF / MediaDocumentsProvider 的 authority 里都带 documents，MediaStore 的是 "media"。 */
    private fun isDocumentUri(uri: Uri): Boolean =
        uri.authority?.contains("documents") == true

    private fun mediaStoreDir(context: Context, uri: Uri): File? {
        // 首选 DATA（绝对路径），很多 ROM 仍会给；Android 10+ 官方不保证
        runCatching {
            context.contentResolver
                .query(uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
                ?.takeIf { it.isNotBlank() }
                ?.let { return File(it).parentFile }
        }
        // 兜底：RELATIVE_PATH（`Movies/MobLand/`）+ 主存储根目录。
        // DATA 为空的机型上不加这一步，目录直接是 null，同目录字幕永远搜不到
        return runCatching {
            context.contentResolver
                .query(uri, arrayOf(MediaStore.MediaColumns.RELATIVE_PATH), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
                ?.takeIf { it.isNotBlank() }
                ?.let { rel -> File(Environment.getExternalStorageDirectory(), rel) }
        }.getOrNull()
    }

    /** SAF 的 documentId 形如 `primary:Movies/sub/a.mkv`，据此还原真实路径。 */
    private fun documentDir(uri: Uri): File? = runCatching {
        val docId = DocumentsContract.getDocumentId(uri)
        val parts = docId.split(":", limit = 2)
        if (parts.size != 2) return@runCatching null
        val rel = parts[1]
        val root = when {
            parts[0].equals("primary", true) -> Environment.getExternalStorageDirectory()
            parts[0].equals("home", true) -> Environment.getExternalStorageDirectory()
            else -> File("/storage", parts[0])
        }
        File(root, rel).parentFile
    }.getOrNull()

    // ------------------------------------------------------------------
    // 「名称 + 季 + 集」匹配
    // ------------------------------------------------------------------

    /**
     * 片子 / 字幕的「名称 + 季 + 集」三元组。
     *
     * 用户定的规则就这一条：三项对得上就算同一个字幕，分辨率 / 编码 / 语言 /
     * 发布组一概不参与判断。名称清洗复用 [EpisodeIndex] 那套正则，
     * 它认得 `S01E01` / `S01.E01` / `第3集` / `EP03` / `Show - 03`，
     * 所以 `MobLand.S01E01.2160p.mkv` 和 `MobLand 第01集.chs.ass` 能配上
     * （旧的字符串相似度在"季号写法不同"时会直接把分打到 0）。
     */
    private data class TitleKey(val name: String, val season: Int?, val episode: Int?)

    private fun titleKey(raw: String): TitleKey {
        // 字幕文件名带着 .srt / .ass —— 片名清洗那套不认识字幕容器名，
        // 不先去掉的话会算出 `MobLand srt` 这种带脏字的名字
        val base = if (raw.substringAfterLast('.', "").lowercase() in EXTS) {
            raw.substringBeforeLast('.')
        } else {
            raw
        }
        val info = EpisodeIndex.analyze(base)
        return TitleKey(
            // 用 seriesKey（集号之前的那段剧名）而不是 displayTitle ——
            // displayTitle 会把集标题（`The.Beast.in.Me`）也带上，
            // 视频和字幕两边的集标题不一样时名字就永远对不上。
            name = info.seriesKey.ifBlank {
                info.displayTitle.lowercase(Locale.US)
            }.filter { it.isLetterOrDigit() },
            season = info.season,
            // number 现在就是"季内集号"，不用再取余
            episode = info.number,
        )
    }

    /**
     * 名称对得上、季集不冲突时给分，否则返回 null 交给下面的相似度兜底。
     *
     * 三种情况：
     * 1. 名字完全相同、两边集号都认得出 → 0.98（最确定）；
     * 2. 名字完全相同、有一边没写季 / 没写集（电影、只写 `第3集` 的字幕）→ 0.9；
     * 3. **一方是另一方的前缀** → 0.97。字幕文件名常带"集标题"：
     *    `MobLand.S01E10.The.Beast.in.Me.1080p.AMZN...srt` 的干净名是
     *    `MobLand The Beast in Me`，而视频只有 `MobLand` —— 两者其实是同一集，
     *    旧的"必须完全相等"会直接判成对不上，然后掉进整串相似度（被集标题 +
     *    发布组名拖到 0.55 的阈值以下，搜不到字幕）。
     *    前缀这条路只在两边集号都识别得出时走，否则"某剧"和"某剧 特别篇"
     *    会被错误地拼到一起。
     */
    private fun keyScore(video: TitleKey, sub: TitleKey): Float? {
        if (video.name.isEmpty() || sub.name.isEmpty()) return null
        if (video.season != null && sub.season != null && video.season != sub.season) return null
        if (video.episode != null && sub.episode != null && video.episode != sub.episode) return null

        val bothEpisodes = video.episode != null && sub.episode != null
        if (video.name == sub.name) return if (bothEpisodes) 0.98f else 0.9f
        if (!bothEpisodes) return null

        val (short, long) = if (video.name.length <= sub.name.length) {
            video.name to sub.name
        } else {
            sub.name to video.name
        }
        // 长度下限 3：`a` / `tv` 这类名字前缀会匹配到一切
        if (short.length >= 3 && long.startsWith(short)) return 0.97f
        return null
    }

    // ------------------------------------------------------------------
    // 名称相似度（"名称 + 季 + 集"对不上时的兜底）
    // ------------------------------------------------------------------

    private val BRACKET = Regex("\\[[^\\]]*]")
    private val PAREN = Regex("\\([^)]*\\)")
    private val NOISE = Regex(
        "\\b(2160p|1080p|1080i|720p|576p|480p|4k|8k|uhd|bluray|blu-ray|bdrip|brrip|webrip|web-dl|webdl|" +
            "hdtv|dvdrip|remux|hdr10\\+|hdr10|hdr|dolby|vision|dv|atmos|truehd|ddp|dd\\+|dd|dts|dts-hd|" +
            "aac|ac3|eac3|flac|5\\.1|7\\.1|2\\.0|x264|x265|h264|h265|hevc|avc|av1|10bit|8bit|" +
            "proper|repack|internal|complete|extended|uncut|chs|cht|eng|chi|zho|zh|jpn|kor|multi|sub|subs)\\b",
        RegexOption.IGNORE_CASE,
    )
    private val PUNCT = Regex("[.\\-_\\s\\[\\](){}·,，、&+/|]+")
    private val CN_NOISE = Regex("(简体|繁体|简中|繁中|中字|中英|双语|字幕|中文|英文)")

    /** 去掉扩展名与技术标签，只留"片名 + 年份"这类有辨识度的部分。 */
    internal fun normalize(name: String): String {
        var s = name.trim()
        val ext = s.substringAfterLast('.', "").lowercase()
        if (ext in VIDEO_EXTS || ext in EXTS) s = s.substringBeforeLast('.')
        s = s.lowercase()
        s = s.replace(BRACKET, " ")
        s = s.replace(PAREN, " ")
        s = s.replace(CN_NOISE, " ")
        s = s.replace(NOISE, " ")
        s = s.replace(PUNCT, " ")
        return s.trim().replace(Regex("\\s+"), " ")
    }

    internal fun score(video: String, sub: String): Float {
        if (video.isEmpty() || sub.isEmpty()) return 0f
        if (video == sub) return 1f

        // 剧集必须对得上集数：S01E02 的字幕绝不能配给 S01E03，
        // 这两个名字的字符串相似度高达 0.9，不做硬性拦截一定会错配。
        val videoEp = episodeKey(video)
        val subEp = episodeKey(sub)
        if (videoEp != null && subEp != null && videoEp != subEp) return 0f

        // 集号一致时，集号之前那一段就是剧名，只比这一段。
        //
        // 典型场景：`MobLand.S01E10.2160p.PMTP.WEB-DL...mkv` 对
        // `MobLand.S01E10.The.Beast.in.Me.1080p.AMZN...chs&eng.srt`。
        // 集标题（The Beast in Me）和无法穷举的发布组名（PMTP / FLUX / RAWR）
        // 会把整串的编辑距离相似度压到 0.547 —— 刚好低于 0.55 的阈值，
        // 于是明明是同一集却搜不到字幕。切掉集号之后的部分就没有这些噪音了。
        if (videoEp != null && videoEp == subEp) {
            val vHead = headBeforeEpisode(video)
            val sHead = headBeforeEpisode(sub)
            if (vHead.isNotEmpty() && sHead.isNotEmpty()) {
                if (vHead == sHead) return 0.96f
                val (shortHead, longHead) = if (vHead.length <= sHead.length) {
                    vHead to sHead
                } else {
                    sHead to vHead
                }
                if (shortHead.length >= 4 && longHead.startsWith(shortHead)) return 0.9f
            }
        }

        // 一边是另一边的前缀（字幕常只写到片名），按覆盖比例给分
        val (short, long) = if (video.length <= sub.length) video to sub else sub to video
        if (short.length >= 4 && long.startsWith(short)) {
            return (0.72f + 0.28f * short.length / long.length).coerceAtMost(0.99f)
        }
        val dist = levenshtein(video, sub)
        return (1f - dist.toFloat() / maxOf(video.length, sub.length)).coerceIn(0f, 1f)
    }

    /** 集号之前的那一段（normalize 之后是 `mobland s01e10 ...`，取 `mobland`）。 */
    private fun headBeforeEpisode(text: String): String {
        SXXEXX.find(text)?.let { return text.substring(0, it.range.first).trim() }
        CN_EPISODE.find(text)?.let { return text.substring(0, it.range.first).trim() }
        return ""
    }

    private val SXXEXX = Regex("s(\\d{1,2})e(\\d{1,3})", RegexOption.IGNORE_CASE)
    private val CN_EPISODE = Regex("第\\s*(\\d{1,3})\\s*[集话話]")

    /** 抽出集数标识；电影返回 null。 */
    private fun episodeKey(name: String): String? {
        SXXEXX.find(name)?.let { m ->
            val season = m.groupValues[1].toIntOrNull()
            val episode = m.groupValues[2].toIntOrNull()
            if (season != null && episode != null) return "s${season}e$episode"
        }
        CN_EPISODE.find(name)?.let { m ->
            val episode = m.groupValues[1].toIntOrNull()
            if (episode != null) return "e$episode"
        }
        return null
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            val tmp = prev
            prev = cur
            cur = tmp
        }
        return prev[b.length]
    }

    /** 同一片名有多个语言版本时优先中文。 */
    private fun chineseHint(name: String): Int {
        val n = name.lowercase()
        var hit = 0
        if (SIMPLIFIED.containsMatchIn(n)) hit += 2
        if (TRADITIONAL.containsMatchIn(n)) hit += 1
        if (CHINESE.containsMatchIn(n)) hit += 1
        if (ENGLISH.containsMatchIn(n)) hit -= 1
        return hit
    }

    // 正则提到外面：chineseHint 每次扫描都会对每个候选跑一遍，
    // 在方法里 new Regex 等于每条字幕都重新编译四次
    private val SIMPLIFIED = Regex("chs|zh-cn|zh_cn|简体|简中|中字")
    private val TRADITIONAL = Regex("cht|zh-tw|繁体|繁中")
    private val CHINESE = Regex("chi|zho|zh|中文")
    private val ENGLISH = Regex("eng|english|英文")
}
