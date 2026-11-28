package com.allplayer.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * 全 App 唯一的 SQLite 入口。
 *
 * 一开始只有 progress 一张表，ProgressStore 自己握着一个 SQLiteOpenHelper。
 * 加第二张表（每部片子的播放状态）时必须合并：同一个 db 文件开两个 Helper、
 * 版本号还不一样的话，后打开的那个会把自己当"新版本"，
 * onUpgrade 里干的事完全不可预期（严重时把已有表 drop 掉）。
 *
 * 版本 2 = progress + playback_state。
 * 版本 3 = playback_state 增加字幕位置的横屏 / 竖屏两份（各片各存一份）。
 * 版本 4 = 字幕外观（颜色 / 描边 / 底衬）与副字幕（双语）。
 * 版本 5 = subtitle_extra：用户自己从文件加载的字幕（按视频 + 主/副角色存）。
 * 版本 6 = subtitle_hidden：同目录字幕的"隐藏"记录（**已废弃** —— 界面上不再给同目录字幕
 *          删除按钮，这张表只是留在库里，供旧版本升上来的数据被"内存清理"一并扫掉）。
 * 版本 7 = episode_marks（自动识别出的片头 / 片尾时间点）；playback_state 增加
 *          fill_screen_user（画面大小是不是用户自己调过的）。
 * 版本 8 = 删除废弃的 subtitle_hidden 表（功能早已下线，表本身也一并清掉）。
 * 版本 9 = watch_history：**独立的**观看历史。以前历史是从 progress 表现算的，
 *          「内存清理」把 progress 清空就等于把历史也清了；现在把它单独存一份，
 *          清理只动 progress（继续观看 / 续播），历史照旧保留。
 */
internal object AppDatabase {

    internal const val NAME = "allplayer.db"
    private const val VERSION = 9

    @Volatile
    private var instance: Helper? = null

    fun db(context: Context): SQLiteDatabase {
        val helper = instance ?: synchronized(this) {
            instance ?: Helper(context.applicationContext).also { instance = it }
        }
        return helper.writableDatabase
    }

    private class Helper(ctx: Context) : SQLiteOpenHelper(ctx, NAME, null, VERSION) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(CREATE_PROGRESS)
            db.execSQL(CREATE_PLAYBACK_STATE)
            db.execSQL(CREATE_SUBTITLE_EXTRA)
            db.execSQL(CREATE_EPISODE_MARKS)
            db.execSQL(CREATE_WATCH_HISTORY)
        }

        // 老用户已经有 progress（version 1），这里只补新表。
        // 语句一律 IF NOT EXISTS，重复执行不会炸。
        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            if (oldVersion < 2) db.execSQL(CREATE_PLAYBACK_STATE)
            // 竖屏/横屏各存一份字幕位置：旧行把原来的 subtitle_bottom 抄到两列，
            // 升级后画面和升级前一模一样，用户不会觉得"设置被重置了"。
            //
            // 注意条件必须是 "从 2 升上来"：从版本 1 升上来的表是上面 onCreate 语句
            // 新建的，已经带了这两列，再 ALTER 会 duplicate column name 直接崩。
            if (oldVersion >= 2 && oldVersion < 3) {
                db.execSQL("ALTER TABLE playback_state ADD COLUMN subtitle_bottom_portrait REAL NOT NULL DEFAULT 0.08")
                db.execSQL("ALTER TABLE playback_state ADD COLUMN subtitle_bottom_landscape REAL NOT NULL DEFAULT 0.08")
                db.execSQL(
                    """
                    UPDATE playback_state
                    SET subtitle_bottom_portrait = subtitle_bottom,
                        subtitle_bottom_landscape = subtitle_bottom
                    """.trimIndent()
                )
            }
            // 版本 4：字幕外观 + 副字幕。
            // 同样只处理"从 2/3 升上来"的情况 —— 从 1 升上来时上面的建表语句已经是新表结构。
            if (oldVersion >= 2 && oldVersion < 4) {
                db.execSQL("ALTER TABLE playback_state ADD COLUMN subtitle_color INTEGER NOT NULL DEFAULT -1")
                db.execSQL("ALTER TABLE playback_state ADD COLUMN subtitle_outline REAL NOT NULL DEFAULT 0.11")
                db.execSQL("ALTER TABLE playback_state ADD COLUMN subtitle_background REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE playback_state ADD COLUMN subtitle_secondary_label TEXT")
                db.execSQL("ALTER TABLE playback_state ADD COLUMN subtitle_secondary_path TEXT")
            }
            // 版本 5：新增一张表（自建表，任何旧版本升上来都能直接建）
            if (oldVersion < 5) db.execSQL(CREATE_SUBTITLE_EXTRA)
            // 版本 7：片头片尾标记（自建表）+ 画面大小是否被用户手动调过。
            // 列只能在"从 6 升上来"时 ALTER —— 从 1/2 升上来的表已经由上面的建表语句建好
            if (oldVersion < 7) {
                db.execSQL(CREATE_EPISODE_MARKS)
                if (oldVersion >= 2) {
                    db.execSQL("ALTER TABLE playback_state ADD COLUMN fill_screen_user INTEGER NOT NULL DEFAULT 0")
                }
            }
            // 版本 8：subtitle_hidden 这张表的功能早已下线（界面上不再有"删除同目录字幕"），
            // 留着只是历史负担。直接从库里删掉 —— 里面的数据本来也没有任何地方会再读。
            // 用 IF EXISTS 是为了兼容"从 1/2 升上来、从来没建过这张表"的老库。
            if (oldVersion < 8) db.execSQL("DROP TABLE IF EXISTS subtitle_hidden")
            // 版本 9：独立的观看历史。
            // 建表之后把 progress 里已有的记录抄一份 —— 老用户升上来时历史不能突然变空；
            // 之后「内存清理」清掉 progress，这份仍然留着。
            if (oldVersion < 9) {
                db.execSQL(CREATE_WATCH_HISTORY)
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO watch_history(uri, title, updated)
                    SELECT uri, title, updated FROM progress
                    """.trimIndent()
                )
            }
        }

        // 降级安装旧 APK 时（db 是 2、代码是 1），默认实现会抛
        // "Can't downgrade database"。这里放行：旧代码只读 progress，多一张表不影响它。
        override fun onDowngrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }

    private val CREATE_PROGRESS = """
        CREATE TABLE IF NOT EXISTS progress(
            uri TEXT PRIMARY KEY,
            title TEXT NOT NULL,
            position INTEGER NOT NULL,
            duration INTEGER NOT NULL,
            updated INTEGER NOT NULL
        )
    """.trimIndent()

    /**
     * 每部片子一行。列名与 [PlaybackState] 字段一一对应，
     * 全部有默认值 —— 将来加字段时 onUpgrade 里补一列就行，老行读出来也是合法状态。
     */
    private val CREATE_PLAYBACK_STATE = """
        CREATE TABLE IF NOT EXISTS playback_state(
            uri TEXT PRIMARY KEY,
            subtitle_mode INTEGER NOT NULL DEFAULT 0,
            subtitle_label TEXT,
            subtitle_path TEXT,
            subtitle_track INTEGER NOT NULL DEFAULT 0,
            subtitle_scale REAL NOT NULL DEFAULT 1.0,
            subtitle_bottom REAL NOT NULL DEFAULT 0.08,
            subtitle_offset REAL NOT NULL DEFAULT 0.0,
            fill_screen INTEGER NOT NULL DEFAULT 0,
            audio_label TEXT,
            audio_index INTEGER NOT NULL DEFAULT 0,
            speed REAL NOT NULL DEFAULT 1.0,
            subtitle_bottom_portrait REAL NOT NULL DEFAULT 0.08,
            subtitle_bottom_landscape REAL NOT NULL DEFAULT 0.08,
            subtitle_color INTEGER NOT NULL DEFAULT -1,
            subtitle_outline REAL NOT NULL DEFAULT 0.11,
            subtitle_background REAL NOT NULL DEFAULT 0.0,
            subtitle_secondary_label TEXT,
            subtitle_secondary_path TEXT,
            fill_screen_user INTEGER NOT NULL DEFAULT 0,
            updated INTEGER NOT NULL DEFAULT 0
        )
    """.trimIndent()

    /**
     * 用户自己「从文件加载」的字幕。
     *
     * 和同目录扫描出来的候选不是一回事：那些每次都能重新扫到，这些只存在于用户的记忆里，
     * 所以必须落盘（[role] 区分主字幕 / 副字幕）。[path] 指向 filesDir 里的 UTF-8 副本，
     * 不是原始的 content:// —— SAF 授权会过期，缓存目录也会被系统清掉。
     */
    private val CREATE_SUBTITLE_EXTRA = """
        CREATE TABLE IF NOT EXISTS subtitle_extra(
            video_uri TEXT NOT NULL,
            role INTEGER NOT NULL DEFAULT 0,
            path TEXT NOT NULL,
            label TEXT NOT NULL,
            mime TEXT,
            added INTEGER NOT NULL DEFAULT 0,
            PRIMARY KEY(video_uri, role, path)
        )
    """.trimIndent()

    /**
     * 自动识别出来的片头 / 片尾时间点（毫秒）。
     *
     * [probed] 记的是"这段视频已经分析过了" —— 识别失败时三个时间点都是 0，
     * 但有了这个标记就不会每次打开都重新扫一遍帧（扫描要抽几十上百张图，很贵）。
     * 片子被换掉（uri 不变但内容变了）属于极少见的边角，先按 uri 缓存。
     */
    private val CREATE_EPISODE_MARKS = """
        CREATE TABLE IF NOT EXISTS episode_marks(
            uri TEXT PRIMARY KEY,
            intro_start INTEGER NOT NULL DEFAULT 0,
            intro_end INTEGER NOT NULL DEFAULT 0,
            outro_start INTEGER NOT NULL DEFAULT 0,
            probed INTEGER NOT NULL DEFAULT 0,
            updated INTEGER NOT NULL DEFAULT 0
        )
    """.trimIndent()

    /**
     * 看过的片子：一行一部（按 uri），只有"标题 + 最后观看时间"。
     *
     * 和 [CREATE_PROGRESS] 分开存是刻意的：progress 是"还能接着看什么"（位置、时长），
     * 会被「内存清理」整表清掉；而观看历史是"我看过什么"，属于更轻、更该留下的记录。
     * 合成一张表的后果就是清进度顺带把历史也清了。
     *
     * 不存季号 / 剧名：那两样在展示时由 [EpisodeIndex] 从标题里现算，
     * 规则改了之后历史里已有的行也跟着变，不用回填。
     */
    private val CREATE_WATCH_HISTORY = """
        CREATE TABLE IF NOT EXISTS watch_history(
            uri TEXT PRIMARY KEY,
            title TEXT NOT NULL,
            updated INTEGER NOT NULL
        )
    """.trimIndent()
}
