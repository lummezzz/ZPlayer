package com.allplayer.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 一部片子的"播放状态"快照。
 *
 * 为什么要按片存：同一套字号 / 位置 / 时差放到所有片子上并不成立 ——
 * 动漫的外挂字幕要放大，电影的 4:3 老片要往上提，而字幕时差更是逐个文件不同
 * （不同片源、不同字幕组的偏移完全没关系）。
 *
 * 首次打开某部片子才会回落到 [SettingsStore] 里的全局默认值；
 * 一旦这部片子有了记录，就永远用自己那份。
 */
data class PlaybackState(
    /** 字幕来源：0 关闭 / 1 内嵌轨道 / 2 外挂文件。 */
    val subtitleMode: Int = MODE_NONE,
    /** 内嵌轨道的 label，或外挂字幕的文件名 —— 用来在轨道 / 候选列表里认出来。 */
    val subtitleLabel: String? = null,
    /** 外挂字幕的绝对路径：候选列表为空时用它直接读文件。 */
    val subtitlePath: String? = null,
    /** 内嵌轨道在同类轨道里的序号（label 对不上时的兜底）。 */
    val subtitleTrack: Int = 0,
    val subtitleScale: Float = 1f,
    /** 兼容旧列（v2）：只写不读，降级装旧 APK 时还能看出大致位置。 */
    val subtitleBottom: Float = 0.08f,
    val subtitleOffset: Float = 0f,
    /*
     * 画面大小（放大 / 原比例）**不在这里存**：它只由当前屏幕方向决定
     * （横屏开、竖屏关，旋转即切换），不是某部片子的偏好。
     * 表里那两列（fill_screen / fill_screen_user）留着只为兼容旧库，代码不再读写。
     */
    val audioLabel: String? = null,
    val audioIndex: Int = 0,
    val speed: Float = 1f,
    /** 字幕位置：横屏 / 竖屏各一份（同一部片子在两种方向下的最佳位置不一样）。 */
    val subtitleBottomPortrait: Float = 0.08f,
    val subtitleBottomLandscape: Float = 0.08f,
    /** 字幕文字颜色（ARGB）。HDR 亮画面上纯白容易糊，所以做成可调。 */
    val subtitleColor: Int = 0xFFFFFFFF.toInt(),
    /** 描边强度，单位是字号的比例（0 = 无描边）。 */
    val subtitleOutline: Float = 0.11f,
    /** 底衬不透明度（0 = 关闭）。 */
    val subtitleBackground: Float = 0f,
    /** 副字幕（双语）的文件名与绝对路径；副字幕只支持外挂文件。 */
    val subtitleSecondaryLabel: String? = null,
    val subtitleSecondaryPath: String? = null,
) {
    val usesExternalSubtitle: Boolean get() = subtitleMode == MODE_EXTERNAL
    val usesEmbeddedSubtitle: Boolean get() = subtitleMode == MODE_EMBEDDED

    companion object {
        const val MODE_NONE = 0
        const val MODE_EMBEDDED = 1
        const val MODE_EXTERNAL = 2
    }
}

/**
 * 「每部片子一份播放状态」的读写。
 *
 * 和 [ProgressStore] 共用 allplayer.db，但各管一张表 ——
 * 进度是高频写的（每几秒一次），状态是低频写的（人点了才写），
 * 混在一行里会互相覆盖。
 */
class PlaybackStateStore(context: Context) {

    private val appContext = context.applicationContext
    private val db get() = AppDatabase.db(appContext)

    /** 没有记录（第一次看这部片）返回 null，调用方回落到全局默认值。 */
    suspend fun load(uri: String): PlaybackState? = withContext(Dispatchers.IO) {
        runCatching {
            db.rawQuery(SELECT, arrayOf(uri)).use { c ->
                if (!c.moveToFirst()) return@use null
                PlaybackState(
                    subtitleMode = c.getInt(1),
                    subtitleLabel = c.getString(2),
                    subtitlePath = c.getString(3),
                    subtitleTrack = c.getInt(4),
                    subtitleScale = c.getFloat(5),
                    subtitleBottom = c.getFloat(6),
                    subtitleOffset = c.getFloat(7),
                    audioLabel = c.getString(8),
                    audioIndex = c.getInt(9),
                    speed = c.getFloat(10),
                    subtitleBottomPortrait = c.getFloat(11),
                    subtitleBottomLandscape = c.getFloat(12),
                    subtitleColor = c.getInt(13),
                    subtitleOutline = c.getFloat(14),
                    subtitleBackground = c.getFloat(15),
                    subtitleSecondaryLabel = c.getString(16),
                    subtitleSecondaryPath = c.getString(17),
                )
            }
        }.getOrNull()
    }

    suspend fun save(uri: String, state: PlaybackState) = withContext(Dispatchers.IO) {
        runCatching {
            val cv = ContentValues().apply {
                put("uri", uri)
                put("subtitle_mode", state.subtitleMode)
                put("subtitle_label", state.subtitleLabel)
                put("subtitle_path", state.subtitlePath)
                put("subtitle_track", state.subtitleTrack)
                put("subtitle_scale", state.subtitleScale)
                put("subtitle_bottom", state.subtitleBottom)
                put("subtitle_offset", state.subtitleOffset)
                put("audio_label", state.audioLabel)
                put("audio_index", state.audioIndex)
                put("speed", state.speed)
                put("subtitle_bottom_portrait", state.subtitleBottomPortrait)
                put("subtitle_bottom_landscape", state.subtitleBottomLandscape)
                put("subtitle_color", state.subtitleColor)
                put("subtitle_outline", state.subtitleOutline)
                put("subtitle_background", state.subtitleBackground)
                put("subtitle_secondary_label", state.subtitleSecondaryLabel)
                put("subtitle_secondary_path", state.subtitleSecondaryPath)
                put("updated", System.currentTimeMillis())
            }
            db.insertWithOnConflict(
                "playback_state", null, cv, SQLiteDatabase.CONFLICT_REPLACE
            )
        }
        Unit
    }

    private companion object {
        const val SELECT = """
            SELECT uri, subtitle_mode, subtitle_label, subtitle_path, subtitle_track,
                   subtitle_scale, subtitle_bottom, subtitle_offset,
                   audio_label, audio_index, speed,
                   subtitle_bottom_portrait, subtitle_bottom_landscape,
                   subtitle_color, subtitle_outline, subtitle_background,
                   subtitle_secondary_label, subtitle_secondary_path
            FROM playback_state WHERE uri = ?
        """
    }
}
