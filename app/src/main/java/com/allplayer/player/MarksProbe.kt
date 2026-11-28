package com.allplayer.player

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.allplayer.data.EpisodeMarks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 片头 / 片尾的自动识别。
 *
 * 没有现成的"章节"可用（MKV 里大多没写 chapter，写了也不一定标 OP/ED），
 * 所以这里用**画面亮度**做启发式判断：
 *
 * - **片尾**：正片结束切到黑底滚字幕，最后几分钟会是一段连续的近黑画面。
 *   从文件末尾往回走，只要末尾连续一段都是黑的（≥ 25 秒），就把这段的起点当片尾。
 *   这个信号很干净 —— 现代片子的夜间戏也很少长时间压到接近纯黑。
 * - **片头**：电视剧的通例是「冷开场 → 黑场 → 片头曲」。在开头 8 分钟里找
 *   一段 1.5~15 秒的黑场，且**黑场之后画面明显变亮**（片头曲几乎都是亮画面，
 *   这条用来排除夜戏里的暗场），再把黑场起点当片头起点。
 *   片头结束点取"黑场之后 35 秒起、第一次明显的画面切换"（片头曲→正片通常是硬切）；
 *   找不到切换就按 90 秒算（美剧 60s、日剧/番剧 90s 左右）。
 *
 * 识别不到就返回全 0 —— 界面上不画点、不弹「跳过片头」，
 * 「下一集」退回"播到 97%"的规则。宁可没有，也别给一个乱跳的按钮。
 *
 * 全部在 IO 线程跑，一次要抽几百张 64×36 的缩略图，几秒钟；
 * 结果由 [com.allplayer.data.EpisodeMarksStore] 缓存，同一部片只分析一次。
 */
internal object MarksProbe {

    /** 低于这个亮度（0-255）算"黑场"。 */
    private const val BLACK = 22f

    /** 黑场之后画面得比这个亮，才认为后面是片头而不是夜戏。 */
    private const val BRIGHT_AFTER_GAP = 45f

    /** 相邻两个采样点之间亮度变化超过这个值，认为是一次"硬切"。 */
    private const val CUT_DELTA = 48f

    private const val HEAD_WINDOW_MS = 8 * 60_000L
    private const val TAIL_WINDOW_MS = 8 * 60_000L
    private const val HEAD_STEP_MS = 2_000L
    private const val TAIL_STEP_MS = 3_000L

    /** 太短的片子（短片 / 样片）不做分析，避免把整片当成片头。 */
    private const val MIN_DURATION_MS = 5 * 60_000L

    /** 片尾至少要有这么长，才敢认为是"滚字幕"。 */
    private const val MIN_OUTRO_MS = 25_000L

    private const val FRAME_W = 64
    private const val FRAME_H = 36

    /**
     * @param stillNeeded 还在等这份结果吗（用户可能已经切到下一集了）。
     *   抽帧是阻塞调用，协程取消打断不了它，所以每抽一帧问一次，早点收手。
     *   返回 null 表示"中途被放弃"，调用方不要落盘。
     */
    suspend fun probe(
        context: Context,
        uri: Uri,
        durationHint: Long,
        stillNeeded: () -> Boolean = { true },
    ): EpisodeMarks? = withContext(Dispatchers.IO) {
        // getScaledFrameAtTime 是 API 27 才有的；26 上退化成"不识别"，
        // 「下一集」走 97% 的兜底规则，功能不受影响
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) {
            return@withContext EpisodeMarks(probed = true)
        }
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val duration = durationHint.takeIf { it > 0L }
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()
                ?: 0L
            if (duration < MIN_DURATION_MS) return@withContext EpisodeMarks(probed = true)

            val outro = detectOutroStart(retriever, duration, stillNeeded)
            if (!stillNeeded()) return@withContext null
            val intro = detectIntro(retriever, duration, outro, stillNeeded)
            if (!stillNeeded()) return@withContext null
            EpisodeMarks(
                introStartMs = intro.first,
                introEndMs = intro.second,
                outroStartMs = outro,
                probed = true,
            )
        } catch (e: CancellationException) {
            // 协程被取消不是"分析失败"，往上抛让调用方正常收尾
            throw e
        } catch (_: Throwable) {
            // 解不出帧（损坏文件 / 不支持的编码）就当作"没有片头片尾"，
            // 但**不能**当成"分析过了"：probed=true 会被永久缓存，
            // 一次解码器抽风就让这部片子以后再也认不出片头了。
            // 留 probed=false，下次打开还会再试一次。
            EpisodeMarks(probed = false)
        } finally {
            runCatching { retriever.release() }
        }
    }

    private data class Sample(val timeMs: Long, val luma: Float)

    /**
     * 从后往前找"一直黑到结尾"的那一段，起点就是片尾。
     *
     * 必须严格连续：只要末尾是亮的（片尾压在正片画面上、或者片子本身没黑场），
     * 就直接返回 0 —— 这时用 97% 的兜底规则更稳。
     */
    private fun detectOutroStart(
        retriever: MediaMetadataRetriever,
        duration: Long,
        stillNeeded: () -> Boolean,
    ): Long {
        val from = maxOf(duration - TAIL_WINDOW_MS, (duration * 0.55f).toLong())
        val samples = sample(retriever, from, duration, TAIL_STEP_MS, stillNeeded)
        if (samples.size < 8) return 0L

        var i = samples.lastIndex
        while (i >= 0 && samples[i].luma < BLACK) i--
        // i 停在了最后一个"非黑"样本上；它后面全是黑的
        val firstDark = samples.getOrNull(i + 1) ?: return 0L
        val length = samples.last().timeMs - firstDark.timeMs
        if (length < MIN_OUTRO_MS) return 0L
        // 片尾不可能占掉大半个片子
        if (firstDark.timeMs < duration * 0.55f) return 0L
        return firstDark.timeMs
    }

    /**
     * 片头：先找「黑场 → 变亮」，再从变亮之后找第一次硬切当片头结束。
     *
     * 返回 (start, end)，识别不到就是 (0, 0)。
     */
    private fun detectIntro(
        retriever: MediaMetadataRetriever,
        duration: Long,
        outroStart: Long,
        stillNeeded: () -> Boolean,
    ): Pair<Long, Long> {
        val to = minOf(duration, HEAD_WINDOW_MS)
        // 片头不可能越过片尾
        if (outroStart in 1 until to) return 0L to 0L

        val samples = sample(retriever, 0L, to, HEAD_STEP_MS, stillNeeded)
        if (samples.size < 12) return 0L to 0L

        var i = 0
        while (i < samples.size) {
            if (samples[i].luma >= BLACK) {
                i++
                continue
            }
            // 一段连续黑场
            var j = i
            while (j + 1 < samples.size && samples[j + 1].luma < BLACK) j++
            val gapStart = samples[i].timeMs
            val gapEnd = samples[j].timeMs
            val gapLength = gapEnd - gapStart + HEAD_STEP_MS

            val after = samples.drop(j + 1).take(3)
            val brightAfter = after.isNotEmpty() &&
                after.map { it.luma }.average() >= BRIGHT_AFTER_GAP

            // 位置太靠前（片头 logo）/ 太靠后（正片里的夜戏）/ 太长（黑屏转场）都不算
            val plausible = gapStart in 15_000..(6 * 60_000L) &&
                gapLength in 1_500..15_000L &&
                brightAfter
            if (!plausible) {
                i = j + 1
                continue
            }

            val introEnd = findIntroEnd(samples, j + 1, gapEnd, duration)
            return gapStart to introEnd
        }
        return 0L to 0L
    }

    /**
     * 片头结束点：黑场之后 35 秒起，第一次明显的硬切。
     *
     * 取不到（片头曲是一镜到底 / 切得不够狠）就按 90 秒算，再夹进 [25s, 180s]。
     */
    private fun findIntroEnd(
        samples: List<Sample>,
        fromIndex: Int,
        gapEnd: Long,
        duration: Long,
    ): Long {
        val minEnd = gapEnd + 25_000L
        val maxEnd = minOf(gapEnd + 180_000L, (duration * 0.35f).toLong())

        var cut: Long? = null
        for (k in (fromIndex + 1) until samples.size) {
            val current = samples[k]
            if (current.timeMs < gapEnd + 35_000L) continue
            if (current.timeMs > maxEnd) break
            if (kotlin.math.abs(current.luma - samples[k - 1].luma) >= CUT_DELTA) {
                cut = current.timeMs
                break
            }
        }

        val end = cut ?: (gapEnd + 90_000L)
        return end.coerceIn(minEnd, maxOf(minEnd, maxEnd))
    }

    /**
     * 按固定步长抽帧，算每帧的平均亮度。
     *
     * 抽不到帧的采样点直接跳过；跳过的比例太高说明这个文件 seek 不动，返回空列表。
     */
    private fun sample(
        retriever: MediaMetadataRetriever,
        fromMs: Long,
        toMs: Long,
        stepMs: Long,
        stillNeeded: () -> Boolean,
    ): List<Sample> {
        if (toMs <= fromMs) return emptyList()
        val out = ArrayList<Sample>()
        var attempted = 0
        var time = fromMs
        while (time <= toMs) {
            if (!stillNeeded()) return emptyList()
            attempted++
            lumaAt(retriever, time)?.let { out += Sample(time, it) }
            time += stepMs
        }
        return if (attempted > 0 && out.size < attempted * 0.6f) emptyList() else out
    }

    /** 一帧的平均亮度（Rec.601 灰度）。缩到 64×36 再算，成本可以忽略。 */
    private fun lumaAt(retriever: MediaMetadataRetriever, timeMs: Long): Float? {
        val bitmap: Bitmap = runCatching {
            retriever.getScaledFrameAtTime(
                timeMs * 1000L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                FRAME_W,
                FRAME_H,
            )
        }.getOrNull() ?: return null
        return try {
            val w = bitmap.width
            val h = bitmap.height
            if (w <= 0 || h <= 0) return null
            val pixels = IntArray(w * h)
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
            var sum = 0L
            var count = 0
            var index = 0
            while (index < pixels.size) {
                val p = pixels[index]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                sum += (r * 299 + g * 587 + b * 114) / 1000
                count++
                // 每 4 个像素取一个就够判断明暗了
                index += 4
            }
            if (count == 0) null else sum.toFloat() / count
        } finally {
            bitmap.recycle()
        }
    }
}
