package com.allplayer.subtitle

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.media3.common.MimeTypes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/**
 * 外挂字幕加载。
 *
 * 关键点：ExoPlayer 的 SubRip/SSA 解析器一律按 UTF-8 读字节流，
 * 而中文外挂字幕大量是 GBK/GB18030，直接喂进去就是一屏乱码。
 * 所以这里先探测编码、转成 UTF-8 落到 cacheDir，再把临时文件交给播放器。
 */
object SubtitleLoader {

    private val GB18030: Charset = Charset.forName("GB18030")

    /** 把任意编码的字幕转成 UTF-8 缓存文件，返回可播放的 Uri；失败返回 null。 */
    suspend fun toUtf8Cache(context: Context, source: Uri): Uri? = withContext(Dispatchers.IO) {
        val bytes = runCatching {
            context.contentResolver.openInputStream(source)?.use { it.readBytes() }
        }.getOrNull() ?: return@withContext null

        val name = displayName(context, source) ?: "external.srt"
        writeCache(context, name, bytes)
    }

    /** 同一目录找到的字幕是普通 File，直接读（file:// 仍走 openInputStream 也行，但没有 MIME 信息）。 */
    suspend fun cacheFromFile(context: Context, file: File): Uri? = withContext(Dispatchers.IO) {
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return@withContext null
        writeCache(context, file.name, bytes)
    }

    /**
     * 用户主动「从文件加载」的字幕：转成 UTF-8 落到 **filesDir**，长期有效。
     *
     * 不能复用 cacheDir 那一份：系统随时会清缓存，SAF 授权在重启后也可能失效，
     * 结果就是"昨天加的字幕今天点开报读取失败"。返回文件名与文件本体。
     */
    suspend fun toPersistentUtf8(context: Context, source: Uri): Pair<String, File>? =
        withContext(Dispatchers.IO) {
            val bytes = runCatching {
                context.contentResolver.openInputStream(source)?.use { it.readBytes() }
            }.getOrNull() ?: return@withContext null
            val name = displayName(context, source) ?: "external.srt"
            val text = decode(bytes)
            if (text.isBlank()) return@withContext null
            val dir = File(context.filesDir, "subtitles").apply { mkdirs() }
            val out = File(dir, sanitize(name))
            runCatching { out.writeText(text, Charsets.UTF_8) }.getOrNull() ?: return@withContext null
            name to out
        }

    /** 在 filesDir 里按绝对路径找到之前保存的那份副本；已经被删掉就返回 null。 */
    fun existingPersistent(context: Context, path: String): File? {
        val dir = File(context.filesDir, "subtitles").absolutePath + File.separator
        if (!path.startsWith(dir)) return null
        return File(path).takeIf { it.isFile && it.length() > 0L }
    }

    /** 删除自行加载的那份副本（DB 记录由调用方负责）。 */
    fun deletePersistent(context: Context, path: String) {
        val dir = File(context.filesDir, "subtitles").absolutePath + File.separator
        if (!path.startsWith(dir)) return
        runCatching { File(path).delete() }
    }

    private fun writeCache(context: Context, name: String, bytes: ByteArray): Uri? {
        if (bytes.isEmpty()) return null
        val text = decode(bytes)
        if (text.isBlank()) return null
        val dir = File(context.cacheDir, "subtitles").apply { mkdirs() }
        val out = File(dir, sanitize(name))
        out.writeText(text, Charsets.UTF_8)
        return Uri.fromFile(out)
    }

    /** BOM → 严格 UTF-8 试解码 → 兜底 GB18030。中文字幕 99% 落在三种情况里。 */
    fun decode(bytes: ByteArray): String {
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
        ) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        return if (isStrictUtf8(bytes)) String(bytes, Charsets.UTF_8)
        else String(bytes, GB18030)
    }

    private fun isStrictUtf8(bytes: ByteArray): Boolean = runCatching {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
        true
    }.getOrDefault(false)

    /** 按扩展名推断 mimeType，决定交给哪个解析器。 */
    fun mimeTypeOf(fileName: String): String =
        when (fileName.substringAfterLast('.', "").lowercase()) {
            "ass", "ssa" -> MimeTypes.TEXT_SSA
            "vtt" -> MimeTypes.TEXT_VTT
            "ttml", "dfxp", "xml" -> MimeTypes.APPLICATION_TTML
            else -> MimeTypes.APPLICATION_SUBRIP
        }

    private fun displayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()

    private fun sanitize(name: String) = name.replace(Regex("[^\\w.\\-\\u4e00-\\u9fa5]"), "_")
}
