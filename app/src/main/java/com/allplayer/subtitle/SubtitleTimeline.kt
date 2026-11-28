package com.allplayer.subtitle

import java.io.File

/**
 * 自解析的外挂字幕时间轴。
 *
 * 为什么要自己解析：ExoPlayer 只把**当前时刻该显示**的字幕通过 `onCues` 推过来，
 * 没有任何时间偏移接口 —— 想"提前 0.1 秒"就必须在字幕还没到点时就拿到它，做不到。
 * 所以外挂字幕（我们自己缓存成 UTF-8 的那份）额外解析一遍，保留每条字幕的时间区间，
 * 再按 `播放位置 + 偏移` 查表，偏移就是瞬时的，不用重新 prepare。
 *
 * 顺带把 ASS 的 `\an` / `\pos` / `\move` / `\fad` 解析出来（见 [SubtitleTags]）：
 * ExoPlayer 的 ASS 解析会丢掉这些定位信息，特效字幕只能全部堆在底部居中。
 *
 * 解析不认扩展名、只认内容：`.ass` 里装 SRT、`.srt` 里装 ASS 的情况都真实存在，
 * 缓存文件名也可能被 SAF 弄丢扩展名。ASS 走两遍（先按 `Format:` 列定位，
 * 一条都解析不出来就退化成"抓一行里的两个时间戳"），尽量别让时差功能悄悄失效。
 *
 * TTML / DFXP 不解析，返回 null，调用方自动退回 `onCues`（这类字幕就没有时间调整能力）。
 */
class SubtitleTimeline private constructor(private val entries: List<Entry>) {

    private class Entry(val startMs: Long, val endMs: Long, val line: SubtitleLine)

    /** [timeMs] 时刻应该显示的字幕，没有就返回空列表。 */
    fun linesAt(timeMs: Long): List<SubtitleLine> {
        var out: MutableList<SubtitleLine>? = null
        // entries 按开始时间升序，超过当前位置就可以提前退出
        for (entry in entries) {
            if (entry.startMs > timeMs) break
            if (timeMs <= entry.endMs) {
                if (out == null) out = ArrayList(2)
                out.add(entry.line)
            }
        }
        return out ?: emptyList()
    }

    val isEmpty: Boolean get() = entries.isEmpty()
    val size: Int get() = entries.size

    companion object {

        private val UNSUPPORTED = setOf("ttml", "dfxp", "xml")

        /** ASS 没写 PlayRes 时的历史默认值。 */
        private const val DEFAULT_PLAY_RES_X = 384
        private const val DEFAULT_PLAY_RES_Y = 288

        /** 解析 UTF-8 缓存文件；不认识的格式或解析失败返回 null。 */
        fun parse(file: File, fileName: String = file.name): SubtitleTimeline? = runCatching {
            val text = file.readText().removePrefix("\uFEFF")
            val ext = fileName.substringAfterLast('.', "").lowercase()
            if (ext in UNSUPPORTED) return null

            // 扩展名只作参考，真正按内容判断（缓存文件可能没有扩展名）
            val assLike = ext == "ass" || ext == "ssa" ||
                text.contains("[Events]", ignoreCase = true) ||
                text.contains("Dialogue:", ignoreCase = true)

            val primary = if (assLike) parseAss(text) else parseBlocks(text)
            if (!primary.isEmpty) return@runCatching primary

            // 主策略一条都没解析出来：换另一种结构再试一次（别因为格式误判就让时差失效）
            val secondary = if (assLike) parseBlocks(text) else parseAss(text)
            if (!secondary.isEmpty) secondary else primary
        }.getOrNull()?.takeIf { !it.isEmpty }

        // ------------------------------------------------------------------
        // SRT / VTT：时间行 + 若干文本行 + 空行
        // ------------------------------------------------------------------

        private val TIME_LINE = Regex(
            """^\s*((?:\d{1,2}:)?\d{1,2}:\d{1,2}[.,]\d{1,3})\s*-->\s*((?:\d{1,2}:)?\d{1,2}:\d{1,2}[.,]\d{1,3})"""
        )

        private fun parseBlocks(text: String): SubtitleTimeline {
            val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
            val entries = ArrayList<Entry>(lines.size / 4 + 8)
            var i = 0
            while (i < lines.size) {
                val match = TIME_LINE.find(lines[i])
                if (match == null) {
                    i++
                    continue
                }
                val start = parseTime(match.groupValues[1])
                val end = parseTime(match.groupValues[2])
                i++
                val body = StringBuilder()
                // 有的 VTT 不写空行分隔，靠"下一根时间行"或纯序号行断开，
                // 否则会把下一条的时间/序号吞进正文
                while (i < lines.size) {
                    val line = lines[i]
                    if (line.isBlank()) break
                    if (TIME_LINE.containsMatchIn(line)) break
                    // VTT 的纯序号行：只有当它后面紧跟时间行时才算"下一条开始的标志"，
                    // 否则正文里恰好是数字的一行会被误删
                    if (line.trim().toIntOrNull() != null &&
                        i + 1 < lines.size && TIME_LINE.containsMatchIn(lines[i + 1])
                    ) break
                    if (body.isNotEmpty()) body.append('\n')
                    body.append(cleanInline(line))
                    i++
                }
                if (start != null && end != null && end >= start && body.isNotBlank()) {
                    // SRT 里也会出现 `{\an8}`（压制组从 ASS 转过来时留下的），
                    // 交给同一个标签解析器，位置信息才不会丢
                    val parsed = SubtitleTags.parse(
                        body.toString(), DEFAULT_PLAY_RES_X, DEFAULT_PLAY_RES_Y, start, end
                    )
                    if (parsed != null) entries += Entry(start, end, parsed)
                }
            }
            entries.sortBy { it.startMs }
            return SubtitleTimeline(entries)
        }

        /** 去掉 `<i>` / `<c.xxx>` 这类标记与常见实体，保留换行和 `{...}`（交给标签解析器）。 */
        private fun cleanInline(raw: String): String =
            raw.replace(Regex("""</?[a-zA-Z][^>]*>"""), "")
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .trim()

        // ------------------------------------------------------------------
        // ASS / SSA：靠 [Events] 里的 Format 行定位 Start / End / Text 列
        // ------------------------------------------------------------------

        /** 一行里出现的 ASS 时间戳（`0:00:01.00` / `0:00:01,000`）。 */
        private val ASS_TIME = Regex("""\d{1,2}:\d{1,2}:\d{1,2}[.,]\d{1,3}""")

        private fun parseAss(text: String): SubtitleTimeline {
            val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
            val entries = ArrayList<Entry>(lines.size / 3 + 8)

            // \pos 用的是脚本坐标系，必须先拿到 PlayRes，否则位置全错
            var playResX = DEFAULT_PLAY_RES_X
            var playResY = DEFAULT_PLAY_RES_Y
            lines.forEach { raw ->
                val line = raw.trim()
                if (line.startsWith("PlayResX", ignoreCase = true)) {
                    line.substringAfter('=', "").trim().toIntOrNull()?.let { playResX = it }
                } else if (line.startsWith("PlayResY", ignoreCase = true)) {
                    line.substringAfter('=', "").trim().toIntOrNull()?.let { playResY = it }
                }
            }
            if (playResX <= 0) playResX = if (playResY > 0) playResY * 4 / 3 else DEFAULT_PLAY_RES_X
            if (playResY <= 0) playResY = if (playResX > 0) playResX * 9 / 16 else DEFAULT_PLAY_RES_Y

            var inEvents = false
            var startCol = 1
            var endCol = 2
            var textCol = 9
            var columns = 10

            for (raw in lines) {
                val line = raw.trim()
                if (line.startsWith("[")) {
                    inEvents = line.equals("[Events]", ignoreCase = true)
                    continue
                }
                if (!inEvents) continue

                if (line.startsWith("Format", ignoreCase = true) &&
                    line.drop(6).trimStart().startsWith(":")
                ) {
                    val cols = line.substringAfter(':')
                        .split(',')
                        .map { it.trim().lowercase() }
                    columns = cols.size
                    cols.indexOf("start").takeIf { it >= 0 }?.let { startCol = it }
                    cols.indexOf("end").takeIf { it >= 0 }?.let { endCol = it }
                    cols.indexOf("text").takeIf { it >= 0 }?.let { textCol = it }
                    continue
                }
                if (!line.startsWith("Dialogue:", ignoreCase = true)) continue

                // Text 是最后一列，用 limit 保证正文里的逗号不被拆开
                val fields = line.substringAfter(':').split(',', limit = maxOf(columns, 1))
                if (fields.size > maxOf(startCol, endCol, textCol)) {
                    val start = parseTime(fields[startCol].trim())
                    val end = parseTime(fields[endCol].trim())
                    if (start != null && end != null && end >= start) {
                        val parsed = SubtitleTags.parse(
                            fields[textCol], playResX, playResY, start, end
                        )
                        if (parsed != null) {
                            entries += Entry(start, end, parsed)
                            continue
                        }
                    }
                }

                // 兜底：Format 缺失 / 列数不对 / 多了分隔符时，直接从行里抓两个时间戳，
                // 正文取第二个时间戳之后的最后一列。宁可粗糙一点，也别让整份字幕不可调。
                val lenient = parseAssLine(line, playResX, playResY) ?: continue
                entries += lenient
            }
            entries.sortBy { it.startMs }
            return SubtitleTimeline(entries)
        }

        /** 宽松解析一条 `Dialogue:`：前两个时间戳是起止，剩下的最后一列当正文。 */
        private fun parseAssLine(line: String, playResX: Int, playResY: Int): Entry? {
            val stamps = ASS_TIME.findAll(line).take(2).toList()
            if (stamps.size < 2) return null
            val start = parseTime(stamps[0].value) ?: return null
            val end = parseTime(stamps[1].value) ?: return null
            if (end < start) return null
            val rest = line.substring(stamps[1].range.last + 1).trimStart(',', ' ')
            // End 之后还有 Style / Name / MarginL / MarginR / MarginV / Effect / Text，
            // 正文是最后一列；字段数不够就整段当正文（括号标签随后会被清掉）
            val pieces = rest.split(',', limit = 7)
            val parsed = SubtitleTags.parse(pieces.last(), playResX, playResY, start, end)
                ?: return null
            return Entry(start, end, parsed)
        }

        // ------------------------------------------------------------------
        // 通用
        // ------------------------------------------------------------------

        /**
         * `H:MM:SS.cc` / `HH:MM:SS,mmm` / `MM:SS.mmm` → 毫秒。
         * 小数位数决定单位：2 位是 1/100 秒（ASS），3 位是毫秒（SRT）。
         */
        private fun parseTime(raw: String): Long? {
            val parts = raw.trim().split(':')
            if (parts.isEmpty() || parts.size > 3) return null
            var seconds = 0.0
            var scale = 1.0
            for (i in parts.indices.reversed()) {
                val piece = parts[i].replace(',', '.')
                val value = piece.toDoubleOrNull() ?: return null
                seconds += value * scale
                scale *= 60
            }
            return (seconds * 1000).toLong()
        }
    }
}
