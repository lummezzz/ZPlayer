package com.allplayer.ui.i18n

/**
 * 中文原文 → 英文。
 *
 * key 必须和界面里写的那句中文**一模一样**（含标点、省略号、`%s` 占位符）。
 * 查不到时 [I18n.t] 会回落中文，所以这里漏一条不会崩，只是那一句没翻。
 */
internal val EnStrings: Map<String, String> = mapOf(

    // ---------- 主页 ----------
    "继续观看" to "Continue watching",
    "已看 %s / %s" to "Watched %s / %s",
    "删除" to "Delete",
    "取消" to "Cancel",
    "打开" to "Open",
    "选择视频文件" to "Choose a video file",
    "搜索片名" to "Search titles",
    "清空搜索" to "Clear search",
    "搜索结果" to "Results",
    "搜索结果 · %d" to "Results · %d",
    "全部视频 · %d" to "All videos · %d",
    "视频" to "Videos",
    "列表模式" to "List view",
    "分类模式" to "Category view",
    "设置" to "Settings",
    "关闭" to "Close",
    "没有找到「%s」" to "No results for “%s”",
    "还没有读取视频的权限" to "No permission to read videos yet",
    "所选文件夹里没有视频" to "No videos in the selected folder",
    "媒体库里没找到视频" to "No videos found in the media library",
    "换个关键词试试，或清空搜索框" to "Try another keyword, or clear the search",
    "可以在设置里换一个文件夹，或恢复搜索全部文件夹" to
        "Pick another folder in settings, or search all folders",
    "也可以直接用「打开」选一个视频播放" to "Or tap “Open” to play a video file",
    "已删除「%s」的观看记录" to "Removed the watch record for “%s”",

    // ---------- 设置抽屉 ----------
    "搜索范围" to "Search range",
    "全部文件夹" to "All folders",
    "恢复全部文件夹" to "Search all folders",
    "刷新" to "Refresh",
    "观看历史" to "Watch history",
    "内存清理" to "Clean up",
    "语言" to "Language",
    "关于" to "About",

    // ---------- 语言卡片 ----------
    "切换后界面立即生效" to "Applies immediately",

    // ---------- 内存清理 ----------
    "将清除进度与缓存" to "Clears progress and cache",
    "可释放 %s" to "Frees %s",
    "正在统计…" to "Calculating…",
    "进度与播放设置" to "Progress and playback settings",
    "字幕副本" to "Subtitle copies",
    "缩略图缓存" to "Thumbnail cache",
    "进度、字幕与播放设置会被删除\n观看历史会保留" to
        "Progress, subtitles and playback settings will be deleted.\nWatch history is kept.",
    "确认" to "Confirm",
    "已清除进度与缓存" to "Progress and cache cleared",

    // ---------- 关于 ----------
    "版本号" to "Version",
    "开发者" to "Developer",

    // ---------- 观看历史 ----------
    "正在读取…" to "Loading…",
    "还没有观看记录" to "No watch history yet",
    "没有匹配的片子" to "No matching titles",

    // ---------- 播放页：状态与提示 ----------
    "未授予「所有文件访问」，同目录字幕无法自动匹配，可在字幕面板里授权" to
        "“All files access” isn’t granted, so sidecar subtitles can’t be matched. " +
        "You can grant it in the subtitle panel.",
    "播放遇到问题：%s" to "Playback problem: %s",
    "字幕读取失败" to "Couldn’t read the subtitle file",
    "副字幕读取失败" to "Couldn’t read the secondary subtitle file",
    "这条字幕解析不出时间轴" to "No timeline could be parsed from this subtitle",
    "已允许后台播放" to "Background playback on",
    "关闭后台播放：离开界面即暂停" to "Background playback off: pauses when you leave",
    "后台播放已开启" to "Background playback is on",
    "后台播放已关闭" to "Background playback is off",
    "已解除方向锁定" to "Orientation unlocked",

    // ---------- 播放页：按钮 ----------
    "播放" to "Play",
    "暂停" to "Pause",
    "继续播放" to "Resume",
    "返回" to "Back",
    "媒体诊断" to "Media diagnostics",
    "画中画" to "Picture in picture",
    "字幕" to "Subtitles",
    "音轨" to "Audio",
    "倍速 %sx" to "%sx speed",
    "旋转" to "Rotate",
    "旋转（长按解除方向锁定）" to "Rotate (long-press to unlock orientation)",
    "画面大小" to "Fill screen",
    "选集" to "Episodes",
    "锁定" to "Lock",
    "解锁" to "Unlock",
    "从头播放" to "Play from start",
    "跳过片头" to "Skip intro",
    "下一集" to "Next episode",
    "%sx 倍速播放" to "%sx speed",
    "播放速度" to "Playback speed",
    "这个视频没有可用的音轨" to "No audio tracks available",
    "%d 秒" to "%d s",
    "轨道 %d" to "Track %d",

    // ---------- 字幕面板 ----------
    "打开字幕" to "Turn subtitles on",
    "关闭字幕" to "Turn subtitles off",
    "打开副字幕" to "Turn secondary subtitles on",
    "关闭副字幕" to "Turn secondary subtitles off",
    "这个文件没有自带字幕" to "This file has no built-in subtitles",
    "删除字幕 %s" to "Remove subtitle %s",
    "删除副字幕 %s" to "Remove secondary subtitle %s",
    "同目录没有与视频同名的字幕" to "No sidecar subtitle with the same name",
    "需要「所有文件访问」权限才能读取同目录字幕" to
        "“All files access” is required to read sidecar subtitles",
    "去授权" to "Grant access",
    "从文件加载字幕…" to "Load a subtitle file…",
    "字幕样式" to "Subtitle style",
    "字号" to "Size",
    "位置" to "Position",
    "最低" to "Lowest",
    "颜色" to "Color",
    "描边" to "Outline",
    "底衬" to "Background",
    "字幕时间" to "Subtitle timing",
    "重置" to "Reset",
    "字幕延后 0.1 秒" to "Delay subtitles by 0.1 s",
    "字幕提前 0.1 秒" to "Advance subtitles by 0.1 s",
    "＋ 提前 / － 延后 · 当前未加载字幕" to "+ advance / − delay · no subtitles loaded",
    "＋ 提前 / － 延后 · 内嵌字幕不支持时间调整" to
        "+ advance / − delay · embedded subtitles can’t be shifted",
    "＋ 提前 / － 延后 · 已识别 %d 条字幕" to "+ advance / − delay · %d cues detected",
    "＋ 提前 / － 延后 · 这条字幕未能识别时间轴" to
        "+ advance / − delay · timeline not recognised",
    "0.0 秒" to "0.0 s",
    "%+.1f 秒" to "%+.1f s",
    "正在扫描同目录…" to "Scanning the folder…",
    "没能从媒体库找到所在目录（从「打开文件」进入的视频不支持选集）" to
        "Couldn’t find this video’s folder in the media library " +
        "(videos opened via “Open” have no episode list)",
    "其他" to "Other",

    // ---------- 字幕外观档位 ----------
    "纯白" to "Pure white",
    "暖白" to "Warm white",
    "淡黄" to "Pale yellow",
    "淡青" to "Pale cyan",
    "无" to "None",
    "细" to "Thin",
    "标准" to "Normal",
    "粗" to "Bold",
    "关" to "Off",
    "轻" to "Light",
    "中" to "Medium",
    "重" to "Heavy",
    "字幕预览效果 Subtitle Preview" to "Subtitle preview",

    // ---------- 兜底名字 ----------
    "正在播放" to "Now playing",
    "未命名" to "Untitled",
)
