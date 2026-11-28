package com.allplayer.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * 「继续观看」的缩略图：**退出播放那一刻的画面**，存成一张小 JPEG。
 *
 * 为什么落盘而不是每次进主页现取：取一帧要开容器 + 解码，几百部片的列表里
 * 每行现取一帧，滚动会直接卡死；而这里一集只会写一次（退出时覆盖上一张），
 * 读的时候只是 `decodeFile`。
 *
 * 文件名用 uri 的 SHA-1 —— uri 里有斜杠、冒号、中文，直接当文件名不合法，
 * 转义规则各系统还不一样。
 *
 * 谁来清：[delete]（删掉某条「继续观看」）、[clear]（内存清理），
 * 以及 MediaStore 里已经没有的片子会被 `LibraryMaintenance.purgeMissing` 带走。
 */
class ThumbnailStore(context: Context) {

    private val appContext = context.applicationContext
    private val dir = File(appContext.filesDir, DIR_NAME)

    /**
     * 存一张"退出时的画面"。
     *
     * [positionMs] 太靠前（< 5 秒）就不存 —— 和进度记录同一个门槛：
     * 那种"点开看了一眼就退"的片子本来也进不了「继续观看」。
     */
    suspend fun save(uri: Uri, positionMs: Long): Boolean =
        withContext(Dispatchers.IO) {
            if (positionMs < MIN_POSITION_MS) return@withContext false
            /*
             * 优先用进度条预取好的那一帧（[FrameCache]）：起播后已经按 30 秒一格取过全片，
             * 退出时直接拿最近的一格，省掉一次"打开容器 + 解码"。
             *
             * 但只接受 15 秒以内的：再远就与"当前进度"对不上了（比如刚看 20 秒就退出，
             * 最近的一格还是片头），那种情况老老实实现解一帧。
             */
            val cached = FrameCache.frameNear(
                context = appContext,
                uri = uri,
                timeMs = positionMs,
                maxGapMs = FrameCache.STEP_MS / 2,
            )
            val frame = cached
                ?: VideoFrames.frame(appContext, uri, positionMs, WIDTH)
                ?: return@withContext false
            val file = fileFor(uri.toString())
            runCatching {
                if (!dir.exists()) dir.mkdirs()
                // 先写临时文件再改名：写到一半被杀掉时，不会留下一张残缺的图
                val tmp = File(dir, file.name + ".tmp")
                tmp.outputStream().use { out ->
                    frame.compress(Bitmap.CompressFormat.JPEG, QUALITY, out)
                }
                if (file.exists()) file.delete()
                tmp.renameTo(file)
            }.isSuccess
        }

    /** 读回来给列表用；没有图（还没退出过 / 被清了）返回 null。 */
    suspend fun load(uri: String): Bitmap? = withContext(Dispatchers.IO) {
        val file = fileFor(uri)
        if (!file.isFile) return@withContext null
        runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    fun delete(uri: String) {
        runCatching { fileFor(uri).delete() }
    }

    /** 缩略图目录占多大（「内存清理」里显示用）。 */
    fun sizeBytes(): Long =
        runCatching { dir.walkTopDown().filter { it.isFile }.sumOf { it.length() } }
            .getOrDefault(0L)

    fun clear() {
        runCatching { dir.listFiles()?.forEach { it.delete() } }
    }

    private fun fileFor(uri: String): File = File(dir, "${hashOf(uri)}.jpg")

    private fun hashOf(text: String): String {
        val bytes = MessageDigest.getInstance("SHA-1").digest(text.toByteArray())
        // 20 字节 → 40 个十六进制字符，取前 32 个就够（碰撞概率远低于"同一台手机上撞见"）
        return bytes.joinToString("") { "%02x".format(it) }.take(32)
    }

    private companion object {
        const val DIR_NAME = "continue_thumbs"

        /** 缩略图宽（px）。列表里那一格约 96dp 宽，2 倍屏 192px，留一点余量。 */
        const val WIDTH = 320
        const val QUALITY = 82
        const val MIN_POSITION_MS = 5_000L
    }
}
