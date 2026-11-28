package com.allplayer.data

import android.content.Context
import android.net.Uri

/** 极轻量的设置存储：只放"上次用的值"，不值得上 DataStore。 */
class SettingsStore(context: Context) {

    private val sp = context.applicationContext
        .getSharedPreferences("allplayer_settings", Context.MODE_PRIVATE)

    /** 上次的播放倍速，默认 1.0。 */
    var speed: Float
        get() = sp.getFloat(KEY_SPEED, 1.0f).coerceIn(0.25f, 4.0f)
        set(value) = sp.edit().putFloat(KEY_SPEED, value).apply()

    /** 字幕字号倍率，默认 1.0（滑杆上显示为 80%）。 */
    var subtitleScale: Float
        get() = sp.getFloat(KEY_SUBTITLE_SCALE, 1.0f).coerceIn(0.4f, 1.6f)
        set(value) = sp.edit().putFloat(KEY_SUBTITLE_SCALE, value).apply()

    /**
     * 字幕距屏幕底部的距离（0 = 贴底，越大越往上）。
     * 单位是屏幕高度的比例，0.08 约等于 VLC 的默认位置。
     *
     * **横竖屏各存一份**：竖屏可视高度是横屏的两倍多，同一个比例在两种方向下
     * 视觉位置差很多 —— 用户在横屏把字幕压到最低、竖屏放到 40% 都该被记住。
     */
    var subtitleBottomLandscape: Float
        get() = sp.getFloat(KEY_SUBTITLE_BOTTOM_LANDSCAPE, legacyBottom()).coerceIn(0f, 0.45f)
        set(value) = sp.edit().putFloat(KEY_SUBTITLE_BOTTOM_LANDSCAPE, value).apply()

    var subtitleBottomPortrait: Float
        get() = sp.getFloat(KEY_SUBTITLE_BOTTOM_PORTRAIT, legacyBottom()).coerceIn(0f, 0.45f)
        set(value) = sp.edit().putFloat(KEY_SUBTITLE_BOTTOM_PORTRAIT, value).apply()

    /** 老版本只有一个 globals `subtitle_bottom`，升级后横竖屏都从它继承，不丢用户设置。 */
    private fun legacyBottom(): Float =
        sp.getFloat(KEY_SUBTITLE_BOTTOM, 0.08f).coerceIn(0f, 0.45f)

    /** 字幕时间偏移（秒）。正数 = 字幕提前（快），负数 = 延后（慢）。 */
    var subtitleOffset: Float
        get() = sp.getFloat(KEY_SUBTITLE_OFFSET, 0f).coerceIn(-30f, 30f)
        set(value) = sp.edit().putFloat(KEY_SUBTITLE_OFFSET, value).apply()

    /**
     * 字幕外观的"全局默认值"：第一次看的片子回落到这三个值，
     * 用户在某部片上调完之后，那份设置同时写回这里当新片默认。
     */
    var subtitleColor: Int
        get() = sp.getInt(KEY_SUBTITLE_COLOR, 0xFFFFFFFF.toInt())
        set(value) = sp.edit().putInt(KEY_SUBTITLE_COLOR, value).apply()

    var subtitleOutline: Float
        get() = sp.getFloat(KEY_SUBTITLE_OUTLINE, 0.11f).coerceIn(0f, 0.3f)
        set(value) = sp.edit().putFloat(KEY_SUBTITLE_OUTLINE, value).apply()

    var subtitleBackground: Float
        get() = sp.getFloat(KEY_SUBTITLE_BACKGROUND, 0f).coerceIn(0f, 0.7f)
        set(value) = sp.edit().putFloat(KEY_SUBTITLE_BACKGROUND, value).apply()

    /**
     * 是否允许后台播放。
     *
     * 开：按 Home / 锁屏继续播，通知栏与控制中心能控制；
     * 关：一离开播放页（或锁屏）就暂停并收掉通知。
     */
    var backgroundPlay: Boolean
        get() = sp.getBoolean(KEY_BACKGROUND_PLAY, true)
        set(value) = sp.edit().putBoolean(KEY_BACKGROUND_PLAY, value).apply()

    /** 是否已经提示过"所有文件访问"权限，避免每次进播放页都弹。 */
    var promptedFileAccess: Boolean
        get() = sp.getBoolean(KEY_PROMPTED_FILE_ACCESS, false)
        set(value) = sp.edit().putBoolean(KEY_PROMPTED_FILE_ACCESS, value).apply()

    /**
     * 「全部视频」的显示方式：false = 列表（默认），true = 分类。
     *
     * 存下来而不是只放 `rememberSaveable`：用户把一部剧切成分类视图，
     * 下次打开 App 还要再点一次，纯属给自己添活。
     */
    var libraryCategory: Boolean
        get() = sp.getBoolean(KEY_LIBRARY_CATEGORY, false)
        set(value) = sp.edit().putBoolean(KEY_LIBRARY_CATEGORY, value).apply()

    /**
     * 首页的搜索范围（SAF tree uri）。null = 全库。
     * 存字符串而不是 Uri 对象，SharedPreferences 只认基本类型。
     */
    var folderScope: FolderScope?
        get() {
            val raw = sp.getString(KEY_SCOPE_URI, null) ?: return null
            val uri = runCatching { Uri.parse(raw) }.getOrNull() ?: return null
            return FolderScope(uri, sp.getString(KEY_SCOPE_LABEL, null) ?: "已选文件夹")
        }
        set(value) = sp.edit()
            .putString(KEY_SCOPE_URI, value?.uri?.toString())
            .putString(KEY_SCOPE_LABEL, value?.label)
            .apply()

    /**
     * 界面语言：`zh` / `en`。默认中文（这个 App 本来就是中文界面）。
     *
     * 存在 SharedPreferences 而不是 SQLite：`AppLanguage` 要在一进 App 就能读到，
     * 没必要为两个字等一次数据库查询。
     */
    var language: String
        get() = sp.getString(KEY_LANGUAGE, "zh") ?: "zh"
        set(value) = sp.edit().putString(KEY_LANGUAGE, value).apply()

    private companion object {
        const val KEY_SPEED = "speed"
        const val KEY_SUBTITLE_SCALE = "subtitle_scale"
        /** 旧版唯一的位置设置，只读不写：用作横竖屏两份新值的迁移来源。 */
        const val KEY_SUBTITLE_BOTTOM = "subtitle_bottom"
        const val KEY_SUBTITLE_BOTTOM_LANDSCAPE = "subtitle_bottom_landscape"
        const val KEY_SUBTITLE_BOTTOM_PORTRAIT = "subtitle_bottom_portrait"
        const val KEY_SUBTITLE_OFFSET = "subtitle_offset"
        const val KEY_SUBTITLE_COLOR = "subtitle_color"
        const val KEY_SUBTITLE_OUTLINE = "subtitle_outline"
        const val KEY_SUBTITLE_BACKGROUND = "subtitle_background"
        const val KEY_LIBRARY_CATEGORY = "library_category"
        const val KEY_BACKGROUND_PLAY = "background_play"
        const val KEY_PROMPTED_FILE_ACCESS = "prompted_file_access"
        const val KEY_SCOPE_URI = "folder_scope_uri"
        const val KEY_SCOPE_LABEL = "folder_scope_label"
        const val KEY_LANGUAGE = "app_language"
    }
}
