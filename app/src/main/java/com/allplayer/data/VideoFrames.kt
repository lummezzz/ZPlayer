package com.allplayer.data

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import kotlin.math.roundToInt

/**
 * 从视频里"取某个时刻的画面"。
 *
 * 两处用它：
 * - 播放页拖动进度条时的小窗预览（[com.allplayer.ui.player.ScrubPreview]）；
 * - 退出播放时给「继续观看」生成一张缩略图（[ThumbnailStore]）。
 *
 * 三条刻意的取舍：
 * 1. **只留一个 [MediaMetadataRetriever]**。新建一个 retriever 要重新打开容器、读索引，
 *    几十毫秒起步；拖进度条时每秒要取好几帧，反复新建会卡成幻灯片。
 *    同一个 uri 复用，换片时才重建。
 * 2. **结果按「1 秒一桶」缓存**。手指在一小段里来回蹭时不会重复解码；
 *    桶粒度粗一点是有意的 —— 预览窗口本来就只是"大概那一秒的画面"。
 * 3. **只缓存缩略后的小图**（宽 ≤ maxWidthPx）。原尺寸帧在 4K 片源上是 8MB 一张，
 *    缓存几十张就是几百兆。
 *
 * 取帧用 [MediaMetadataRetriever.OPTION_CLOSEST] 而不是 `OPTION_CLOSEST_SYNC`：
 * 后者直接跳到最近的关键帧，关键帧间隔大的片源（10 秒一个）会显示"离目标十秒开外"的画面，
 * 小窗的意义就没了。多花的解码时间靠"拖动停顿 120ms 后再取"来吸收。
 */
object VideoFrames {

    /** 缓存几张。一屏小窗最多看一张，留几十张够手指来回蹭。 */
    private const val CACHE_ENTRIES = 32

    /** 缓存粒度：同一秒内的多次请求共用一张图。 */
    private const val BUCKET_MS = 1_000L

    private val cache = object : LruCache<String, Bitmap>(CACHE_ENTRIES) {
        override fun sizeOf(key: String, value: Bitmap): Int = 1
    }

    private var retriever: MediaMetadataRetriever? = null
    private var retrieverUri: String? = null

    /**
     * [timeMs] 处的画面，等比缩到 [maxWidthPx] 宽。
     *
     * **会阻塞**：调用方放到 IO 线程上。取不到（文件被删 / 编码不支持 / 权限没了）返回 null。
     * 返回的 Bitmap 由缓存持有，**调用方不要 recycle**。
     */
    @Synchronized
    fun frame(context: Context, uri: Uri, timeMs: Long, maxWidthPx: Int): Bitmap? {
        val width = maxWidthPx.coerceAtLeast(1)
        val key = keyOf(uri, timeMs, width)
        cache.get(key)?.let { return it }

        val reader = open(context, uri) ?: return null
        val raw = runCatching {
            reader.getFrameAtTime(
                timeMs.coerceAtLeast(0L) * 1_000L,
                MediaMetadataRetriever.OPTION_CLOSEST,
            )
        }.getOrNull() ?: return null

        // 只缩不放：小片源不会为了填满小窗被糊成马赛克
        val scaled = if (raw.width > width) {
            val height = (raw.height.toFloat() * width / raw.width).roundToInt().coerceAtLeast(1)
            runCatching { Bitmap.createScaledBitmap(raw, width, height, true) }.getOrNull()
                .also { if (it != null) raw.recycle() }
                ?: raw
        } else {
            raw
        }
        cache.put(key, scaled)
        return scaled
    }

    /** 丢掉缓存与 retriever（内存清理 / 换片时调用都行，代价只是下次重新打开容器）。 */
    @Synchronized
    fun release() {
        cache.evictAll()
        runCatching { retriever?.release() }
        retriever = null
        retrieverUri = null
    }

    private fun open(context: Context, uri: Uri): MediaMetadataRetriever? {
        val text = uri.toString()
        retriever?.let { if (retrieverUri == text) return it }
        // 换片：老的必须 release，否则底层文件句柄一直开着
        runCatching { retriever?.release() }
        retriever = null
        retrieverUri = null
        val fresh = MediaMetadataRetriever()
        val ok = runCatching { fresh.setDataSource(context, uri) }.isSuccess
        if (!ok) {
            runCatching { fresh.release() }
            return null
        }
        retriever = fresh
        retrieverUri = text
        return fresh
    }

    private fun keyOf(uri: Uri, timeMs: Long, width: Int): String =
        "$uri#${timeMs.coerceAtLeast(0L) / BUCKET_MS}#$width"
}
