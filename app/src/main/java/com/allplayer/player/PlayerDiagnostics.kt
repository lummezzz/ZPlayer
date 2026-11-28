package com.allplayer.player

import android.app.Activity
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodecList
import android.os.Build
import android.view.Display
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import java.util.Locale

data class DiagRow(val label: String, val value: String)

data class DiagSection(val title: String, val rows: List<DiagRow>)

/**
 * 媒体诊断：把"这部片子实际走的解码路径"摊开给人看。
 *
 * 之所以值得做：Dolby Vision / HDR / Atmos 这些格式能不能兑现，
 * 完全取决于机型的解码器和屏幕，看设置项是看不出来的。
 * 这里用系统 MediaCodecList 直接列出真实解码器名，
 * 比任何文档推断都准。
 *
 * 注意：全部使用 framework API（MediaCodecList / AudioTrack），
 * 不碰 Media3 的 @UnstableApi，避免版本升级时编译炸掉。
 */
object PlayerDiagnostics {

    private const val DV_MIME = "video/dolby-vision"

    fun build(activity: Activity, player: Player): List<DiagSection> {
        val groups = player.currentTracks.groups
        val video = firstFormat(groups, C.TRACK_TYPE_VIDEO)
        val audio = firstFormat(groups, C.TRACK_TYPE_AUDIO)
        val text = firstFormat(groups, C.TRACK_TYPE_TEXT)

        return listOf(
            DiagSection("视频", videoRows(video)),
            DiagSection("音频", audioRows(audio)),
            DiagSection("字幕", textRows(text)),
            DiagSection("设备与输出", deviceRows(activity, audio)),
        )
    }

    // ------------------------------------------------------------------
    // 视频
    // ------------------------------------------------------------------

    private fun videoRows(format: Format?): List<DiagRow> {
        if (format == null) return listOf(DiagRow("状态", "尚未识别到视频轨道（可能还在加载）"))
        val rows = mutableListOf<DiagRow>()

        rows += DiagRow("sampleMimeType", format.sampleMimeType ?: "未知")
        rows += DiagRow("codecs 字符串", format.codecs ?: "无")
        rows += DiagRow(
            "分辨率",
            buildString {
                append("${format.width} × ${format.height}")
                if (format.frameRate > 0f) {
                    append(String.format(Locale.US, "  %.3f fps", format.frameRate))
                }
                if (format.rotationDegrees != 0) append("  (旋转 ${format.rotationDegrees}°)")
            },
        )
        if (format.bitrate > 0) {
            rows += DiagRow("码率", String.format(Locale.US, "%.1f Mbps", format.bitrate / 1_000_000f))
        }
        rows += DiagRow("色彩", colorSummary(format))
        rows += DiagRow("HDR", hdrSummary(format))

        dvProfile(format)?.let { rows += DiagRow("Dolby Vision", it) }

        val mime = format.sampleMimeType
        val decoders = decoderNames(mime)
        rows += DiagRow(
            "候选视频解码器",
            if (decoders.isEmpty()) "未找到可解码器（会直接报错）"
            else decoders.take(3).joinToString("\n"),
        )
        if (decoders.size > 3) rows += DiagRow("", "另有 ${decoders.size - 3} 个候选")

        if (mime == DV_MIME) {
            val hasDv = decoderNames(DV_MIME).isNotEmpty()
            val fallback = fallbackMime(format)
            rows += DiagRow(
                "DV 解码路径",
                if (hasDv) "本机存在 DV 解码器，可原生解码"
                else "无 DV 解码器 → 回退 $fallback 基础层，RPU 动态元数据丢弃",
            )
            rows += DiagRow("DV 解码器", decoderNames(DV_MIME).firstOrNull() ?: "不存在")
        }
        return rows
    }

    /** 无 DV 解码器时 Media3 会退到 HEVC 基础层（P5 的 AV1/AVC 基础层同理）。 */
    private fun fallbackMime(format: Format): String =
        if (format.codecs?.lowercase()?.startsWith("dva") == true) "video/av01" else "video/hevc"

    private fun colorSummary(format: Format): String {
        val info = format.colorInfo ?: return "未标注（按 BT.709 / SDR 处理）"
        val space = when (info.colorSpace) {
            C.COLOR_SPACE_BT2020 -> "BT.2020"
            C.COLOR_SPACE_BT709 -> "BT.709"
            else -> "未知(${info.colorSpace})"
        }
        val range = if (info.colorRange == C.COLOR_RANGE_FULL) "Full" else "Limited"
        return "$space / $range"
    }

    private fun hdrSummary(format: Format): String {
        val info = format.colorInfo ?: return "SDR"
        val transfer = when (info.colorTransfer) {
            C.COLOR_TRANSFER_ST2084 -> "PQ (HDR10 / HDR10+ / DV BL)"
            C.COLOR_TRANSFER_HLG -> "HLG"
            C.COLOR_TRANSFER_SDR -> "SDR (BT.709)"
            else -> "未标注(${info.colorTransfer})"
        }
        val static = if (info.hdrStaticInfo != null) "，含静态元数据" else ""
        return transfer + static
    }

    /** 从 codecs 字符串（如 dvhe.08.06）解析 DV Profile。 */
    private fun dvProfile(format: Format): String? {
        val codecs = format.codecs?.lowercase() ?: return null
        if (!codecs.startsWith("dv")) return null
        val profile = codecs.split('.').getOrNull(1)?.toIntOrNull()
        return when (profile) {
            5 -> "Profile 5（IPT 色域，无 HDR10 兼容层；缺解码器会紫绿或黑屏）"
            7 -> "Profile 7（BL+EL+RPU 双层，UHD 原盘常见）"
            8 -> "Profile 8（BL+RPU，兼容 HDR10/SDR，手机可退回基础层观看）"
            9 -> "Profile 9（AVC 基础层）"
            10 -> "Profile 10（AV1 基础层）"
            else -> "Profile 未知（$codecs）"
        }
    }

    // ------------------------------------------------------------------
    // 音频
    // ------------------------------------------------------------------

    private fun audioRows(format: Format?): List<DiagRow> {
        if (format == null) return listOf(DiagRow("状态", "尚未识别到音频轨道"))
        val rows = mutableListOf<DiagRow>()
        val mime = format.sampleMimeType
        rows += DiagRow("sampleMimeType", mime ?: "未知")
        rows += DiagRow("codecs 字符串", format.codecs ?: "无")
        rows += DiagRow(
            "声道 / 采样率",
            "${channelLabel(format.channelCount)} / ${format.sampleRate} Hz",
        )
        if (format.bitrate > 0) {
            rows += DiagRow("码率", String.format(Locale.US, "%d kbps", format.bitrate / 1000))
        }
        rows += DiagRow("轨道", listOfNotNull(format.label, format.language?.uppercase()).joinToString(" · ").ifEmpty { "—" })

        rows += DiagRow(
            "Atmos",
            if (mime == MimeTypes.AUDIO_E_AC3_JOC) {
                "Dolby Atmos (JOC)。无 JOC 解码器时按普通 E-AC-3 解，对象元数据丢失"
            } else "无（非 JOC 轨道）",
        )
        rows += DiagRow("可选音频解码器", decoderNames(mime).take(3).joinToString("\n").ifEmpty { "系统内置解码器" })
        return rows
    }

    private fun channelLabel(count: Int): String = when (count) {
        1 -> "单声道"
        2 -> "立体声"
        6 -> "5.1"
        8 -> "7.1"
        else -> if (count > 0) "$count 声道" else "未知"
    }

    // ------------------------------------------------------------------
    // 字幕 / 设备
    // ------------------------------------------------------------------

    private fun textRows(format: Format?): List<DiagRow> {
        if (format == null) return listOf(DiagRow("状态", "无字幕轨道"))
        return listOf(
            DiagRow("sampleMimeType", format.sampleMimeType ?: "未知"),
            DiagRow("语言", format.language ?: "未标注"),
            DiagRow("轨道名", format.label ?: "—"),
        )
    }

    private fun deviceRows(activity: Activity, audio: Format?): List<DiagRow> {
        val rows = mutableListOf<DiagRow>()
        rows += DiagRow("机型", "${Build.MANUFACTURER} ${Build.MODEL}")
        rows += DiagRow("Android", "API ${Build.VERSION.SDK_INT} (${Build.VERSION.RELEASE})")

        val hdr = supportedHdrTypes(activity)
        rows += DiagRow(
            "屏幕 HDR",
            if (hdr.isEmpty()) "不支持（内容会被 tone map 成 SDR）"
            else hdr.joinToString(" / "),
        )

        rows += DiagRow("5.1 直通 (AC3)", if (directSupported(AudioFormat.ENCODING_AC3)) "支持" else "不支持")
        rows += DiagRow("5.1 直通 (EAC3)", if (directSupported(AudioFormat.ENCODING_E_AC3)) "支持" else "不支持")
        rows += DiagRow("5.1 直通 (DTS)", if (directSupported(AudioFormat.ENCODING_DTS)) "支持" else "不支持")

        val audioMime = audio?.sampleMimeType
        if (audioMime != null) {
            rows += DiagRow(
                "当前音频输出",
                if (isPassthroughCapable(audioMime)) "可直通（需 HDMI/eARC 链路）"
                else "解码为 PCM（多声道会被系统混成 2.0）",
            )
        }
        return rows
    }

    private fun isPassthroughCapable(mime: String): Boolean = when (mime) {
        MimeTypes.AUDIO_AC3 -> directSupported(AudioFormat.ENCODING_AC3)
        MimeTypes.AUDIO_E_AC3, MimeTypes.AUDIO_E_AC3_JOC -> directSupported(AudioFormat.ENCODING_E_AC3)
        MimeTypes.AUDIO_DTS, MimeTypes.AUDIO_DTS_HD, MimeTypes.AUDIO_DTS_EXPRESS ->
            directSupported(AudioFormat.ENCODING_DTS)
        else -> false
    }

    /** API 29+ 才有 isDirectPlaybackSupported，正好覆盖 minSdk 26 的大部分设备。 */
    @Suppress("DEPRECATION")
    private fun directSupported(encoding: Int): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return runCatching {
            AudioTrack.isDirectPlaybackSupported(
                AudioFormat.Builder()
                    .setEncoding(encoding)
                    .setSampleRate(48_000)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_5POINT1)
                    .build(),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                    .build(),
            )
        }.getOrDefault(false)
    }

    @Suppress("DEPRECATION")
    private fun supportedHdrTypes(activity: Activity): List<String> {
        val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity.display
        } else {
            activity.windowManager.defaultDisplay
        } ?: return emptyList()

        val types = runCatching { display.hdrCapabilities?.supportedHdrTypes }.getOrNull()
            ?: return emptyList()

        return types.toList().mapNotNull {
            when (it) {
                Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION -> "Dolby Vision"
                Display.HdrCapabilities.HDR_TYPE_HDR10 -> "HDR10"
                Display.HdrCapabilities.HDR_TYPE_HLG -> "HLG"
                4 -> "HDR10+" // HDR_TYPE_HDR10_PLUS 仅 API 29+ 有常量
                else -> null
            }
        }
    }

    // ------------------------------------------------------------------
    // 通用
    // ------------------------------------------------------------------

    private fun firstFormat(groups: List<Tracks.Group>, type: Int): Format? {
        groups.forEach { group ->
            if (group.type == type && group.length > 0) return group.getTrackFormat(0)
        }
        return null
    }

    /** 系统里的解码器名，按 MediaCodecList 的原始顺序（硬件通常在前）。 */
    private fun decoderNames(mime: String?): List<String> {
        if (mime.isNullOrBlank()) return emptyList()
        return runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
                .filter { !it.isEncoder }
                .filter { codec -> codec.supportedTypes.any { it.equals(mime, ignoreCase = true) } }
                .map { it.name }
        }.getOrDefault(emptyList())
    }
}
