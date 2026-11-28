package com.allplayer.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 进度条小窗的「预取帧」。
 *
 * 之前是拖到哪儿现解哪一帧：`MediaMetadataRetriever` 要 seek + 解码，
 * 一帧几十毫秒起步（4K 更久），手指停下要等半秒才看到画面。
 *
 * 现在改成**起播后就在后台把整部片按固定间隔取一遍**，压成小 JPEG 落到磁盘；
 * 拖动时直接读对应区间的那张，读 + 解码一轮通常几毫秒，手感是即时的。
 *
 * ## 间隔为什么是 30 秒
 *
 * 三个量互相拉扯：拖动精度、磁盘占用、后台解码耗时。
 *
 * | 间隔 | 45 分钟一集 | 2 小时电影 | 最大偏差 | 预取耗时（约） |
 * |------|------------|-----------|---------|--------------|
 * | 10s  | 270 张     | 720 张    | ±5s     | 10~20s       |
 * | 30s  | 90 张      | 240 张    | ±15s    | 3~7s         |
 * | 60s  | 45 张      | 120 张    | ±30s    | 2~4s         |
 *
 * 10 秒太密：2 小时电影要解 720 帧，后台一直在抢解码器，缓存也翻三倍。
 * 60 秒太疏：小窗里的画面可能和手指位置差半分钟，"拖到爆炸场面却看到爆炸前"很出戏。
 * 30 秒是折中：一集约 1MB、一部两小时电影约 3MB，预取几秒钟跑完，
 * 而且拖动时**先用缓存立刻出图**，不需要再等精确解码（见 PlayerScreen）。
 *
 * 单张按 400px 宽、JPEG 72 压，约 10~15KB —— 比原尺寸帧（4K 一张 8MB）小三个数量级。
 *
 * ## 落盘而不是只放内存
 *
 * 一集 90 张解码后的位图约 32MB（400×225×4），全放内存会直接把 App 顶到 OOM；
 * 落成 JPEG 只有 1MB 量级，下次再打开同一集还能直接命中，不用重解。
 * 目录在 `cacheDir` 下（系统"清除缓存"也能收走），另有 64MB 上限，
 * 超了按目录最后写入时间删最旧的那几集。
 */
object FrameCache {

    /** 采样间隔：每 30 秒一张。 */
    const val STEP_MS = 30_000L

    /** 缓存帧的宽度（px）。小窗最宽约 168dp，3 倍屏 504px，400 略软但够用。 */
    private const val FRAME_WIDTH = 400

    private const val QUALITY = 72

    /**
     * 磁盘上限。一集 45 分钟约 1MB、两小时电影约 3MB，
     * 64MB 大约能留住 20~60 部片子的进度条预览。
     */
    private const val MAX_DISK_BYTES = 64L * 1024 * 1024

    /** 已解码位图的内存缓存。按字节计（一帧 400×225 约 360KB），12MB 约 33 帧。 */
    private const val MAX_MEM_BYTES = 12 * 1024 * 1024

    /** 每帧之间歇一下：别和 ExoPlayer 抢解码器，播放优先。 */
    private const val THROTTLE_MS = 40L

    /** 一部片最多取这么多帧（约 3.3 小时）。再长的片子后半段就现解。 */
    private const val MAX_FRAMES = 400

    /** 连续失败这么多次就收手（解码器被播放器占满 / 片源坏了），下次起播再续。 */
    private const val MAX_CONSECUTIVE_FAILURES = 6

    private const val DIR_NAME = "scrub_frames"

    private val memory = object : LruCache<String, Bitmap>(MAX_MEM_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    /**
     * 后台把 [uri] 的画面按 [STEP_MS] 取一遍。
     *
     * [fromMs] 决定从哪一格开始：从**当前播放位置**往后取，取到片尾再回头补开头。
     * 用户拖动多半是往前找剧情，先备好"后面"比从 0 开始顺序扫更有用。
     * 已经存在的格子直接跳过，所以重复调用（同一集退出再进）几乎不花时间。
     *
     * **会被取消**：调用方把它挂在 `LaunchedEffect(current.uri)` 里，换集自动停。
     */
    suspend fun prefetch(
        context: Context,
        uri: Uri,
        durationMs: Long,
        fromMs: Long = 0L,
    ) = withContext(Dispatchers.IO) {
        if (durationMs < STEP_MS) return@withContext
        // 向上取整：45 分钟 = 90 格，最后一格落在 44:30，不必再为 45:00 多解一帧
        val total = (((durationMs + STEP_MS - 1) / STEP_MS).toInt()).coerceAtMost(MAX_FRAMES)

        val dir = dirFor(context, uri)
        if (!dir.isDirectory && !dir.mkdirs()) return@withContext

        val reader = MediaMetadataRetriever()
        if (runCatching { reader.setDataSource(context, uri) }.isFailure) {
            runCatching { reader.release() }
            return@withContext
        }
        val size = frameSize(reader)

        var failures = 0
        // 先量一次总量，之后按写入量累加 —— 每写几张就遍历一遍所有集的文件太费 I/O
        var bytesOnDisk = sizeBytes(context)
        try {
            for (index in frameOrder(fromMs, total)) {
                currentCoroutineContext().ensureActive()
                val file = File(dir, fileName(index))
                // 已经备过的格子跳过：同一集看第二遍时几乎零开销
                if (file.isFile && file.length() > 0) continue

                val frame = decode(reader, index, size.first, size.second)
                if (frame == null) {
                    // 片子坏了就一路都是 null，别把整段时间耗在失败重试上
                    if (++failures >= MAX_CONSECUTIVE_FAILURES) break
                    continue
                }
                failures = 0
                if (write(file, frame)) {
                    bytesOnDisk += file.length()
                }
                // 越过上限就收缩一次（删最旧的几集），随后重新量一遍
                if (bytesOnDisk > MAX_DISK_BYTES) {
                    trim(context, keep = dir)
                    bytesOnDisk = sizeBytes(context)
                }
                // 让出解码器：播放流畅比预取快几秒重要
                delay(THROTTLE_MS)
            }
        } finally {
            runCatching { reader.release() }
        }
        dir.setLastModified(System.currentTimeMillis())
        trim(context, dir)
    }

    /**
     * [timeMs] 附近缓存好的那一帧；没有返回 null。
     *
     * 先查内存，再查磁盘（最多向外找 3 格）。**会阻塞**，调用方放到 IO 线程。
     * 返回的 Bitmap 归缓存所有，**调用方不要 recycle**。
     *
     * @param maxGapMs 允许的最大时间偏差；超过宁可不给（比如退出时那张要贴近当前位置）
     */
    suspend fun frameNear(
        context: Context,
        uri: Uri,
        timeMs: Long,
        maxGapMs: Long = Long.MAX_VALUE,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val at = timeMs.coerceAtLeast(0L)
        val base = (at / STEP_MS).toInt()
        val dir = dirFor(context, uri)

        for (distance in 0..3) {
            for (index in intArrayOf(base - distance, base + distance)) {
                if (index < 0) continue
                if (abs(index * STEP_MS - at) > maxGapMs) continue

                val key = memKey(uri, index)
                memory.get(key)?.let { return@withContext it }

                val file = File(dir, fileName(index))
                if (!file.isFile || file.length() <= 0L) continue
                val bitmap = runCatching { BitmapFactory.decodeFile(file.absolutePath) }
                    .getOrNull() ?: continue
                memory.put(key, bitmap)
                return@withContext bitmap
            }
        }
        null
    }

    /** 缓存占用（字节）。「内存清理」按钮上显示的就是这个。 */
    fun sizeBytes(context: Context): Long = dirSize(File(context.cacheDir, DIR_NAME))

    /** 全清（内存清理时调用）。 */
    fun clear(context: Context) {
        memory.evictAll()
        runCatching { File(context.cacheDir, DIR_NAME).deleteRecursively() }
    }

    /** 删掉某部片的预取（删除观看记录时顺手清，别留没人会再看的帧）。 */
    fun delete(context: Context, uri: String) {
        memory.evictAll()
        runCatching { File(File(context.cacheDir, DIR_NAME), hashOf(uri)).deleteRecursively() }
    }

    // ---------- 内部 ----------

    /**
     * 缩略帧的尺寸。
     *
     * 竖拍视频的元数据宽高是"没转之前"的，要按旋转角换过来 ——
     * 否则 9:16 的片子会被取成 16:9，人物横向压扁。
     */
    private fun frameSize(reader: MediaMetadataRetriever): Pair<Int, Int> {
        val w = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            ?.toIntOrNull() ?: 0
        val h = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            ?.toIntOrNull() ?: 0
        val rotation = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
            ?.toIntOrNull() ?: 0
        val portrait = rotation % 180 != 0
        val srcW = if (portrait) h else w
        val srcH = if (portrait) w else h
        if (srcW <= 0 || srcH <= 0) return FRAME_WIDTH to (FRAME_WIDTH * 9 / 16)

        val width = minOf(FRAME_WIDTH, srcW)
        val height = (srcH.toFloat() * width / srcW).roundToInt().coerceAtLeast(1)
        return width to height
    }

    private fun decode(
        reader: MediaMetadataRetriever,
        index: Int,
        width: Int,
        height: Int,
    ): Bitmap? = runCatching {
        val timeUs = index * STEP_MS * 1_000L
        if (Build.VERSION.SDK_INT >= 27) {
            // 直接按目标尺寸解码，比"解全尺寸再缩"快一个量级（4K 尤其明显）
            reader.getScaledFrameAtTime(
                timeUs,
                MediaMetadataRetriever.OPTION_CLOSEST,
                width,
                height,
            )
        } else {
            reader.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)?.let { raw ->
                if (raw.width <= width) return@let raw
                val scaledHeight = (raw.height.toFloat() * width / raw.width)
                    .roundToInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(raw, width, scaledHeight, true)
                    .also { raw.recycle() }
            }
        }
    }.getOrNull()

    /** 落盘：先写 .tmp 再改名，写到一半被杀不会留下半张图。 */
    private fun write(file: File, bitmap: Bitmap): Boolean = runCatching {
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.outputStream().buffered().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, out)
        }
        if (file.exists()) file.delete()
        tmp.renameTo(file)
    }.getOrDefault(false)

    /** 超过 [MAX_DISK_BYTES] 就按"这集最后一次写入"从旧到新删。 */
    private fun trim(context: Context, keep: File) {
        val root = File(context.cacheDir, DIR_NAME)
        val dirs = root.listFiles()?.filter { it.isDirectory } ?: return
        var total = dirs.sumOf { dirSize(it) }
        if (total <= MAX_DISK_BYTES) return

        dirs.filter { it != keep }
            .sortedBy { it.lastModified() }
            .forEach { old ->
                if (total <= MAX_DISK_BYTES) return
                val size = dirSize(old)
                if (old.deleteRecursively()) total -= size
            }
    }

    private fun dirFor(context: Context, uri: Uri): File =
        File(File(context.cacheDir, DIR_NAME), hashOf(uri.toString()))

    private fun fileName(index: Int): String =
        String.format(java.util.Locale.US, "%05d.jpg", index)

    private fun memKey(uri: Uri, index: Int): String = "$uri#$index"

    private fun dirSize(dir: File): Long =
        dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    private fun hashOf(text: String): String =
        MessageDigest.getInstance("SHA-1").digest(text.toByteArray())
            .joinToString("") { "%02x".format(it) }
            .take(32)
}

/**
 * 预取的顺序：从 [fromMs] 所在的那一格开始，一直取到片尾，再回头补 0..start。
 *
 * 单独拎出来是为了能单测 —— 顺序错了不会崩，只是"后面的剧情没备好"，
 * 而那种问题在真机上极难看出来。
 */
internal fun frameOrder(fromMs: Long, total: Int): List<Int> {
    if (total <= 0) return emptyList()
    val start = (fromMs.coerceAtLeast(0L) / FrameCache.STEP_MS).toInt().coerceIn(0, total - 1)
    return ArrayList<Int>(total).apply {
        for (i in start until total) add(i)
        for (i in 0 until start) add(i)
    }
}
