package com.allplayer.ui.home

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.allplayer.data.CleanupStats
import com.allplayer.data.EpisodeIndex
import com.allplayer.data.EpisodeMarksStore
import com.allplayer.data.FolderScope
import com.allplayer.data.FrameCache
import com.allplayer.data.HistoryRow
import com.allplayer.data.LibraryGroups
import com.allplayer.data.LibraryIndex
import com.allplayer.data.LibraryMaintenance
import com.allplayer.data.MediaStoreRepository
import com.allplayer.data.NameInfo
import com.allplayer.data.ProgressStore
import com.allplayer.data.RecentItem
import com.allplayer.data.SettingsStore
import com.allplayer.data.ThumbnailStore
import com.allplayer.data.VideoItem
import com.allplayer.data.continueRows
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class HomeViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = MediaStoreRepository(app)
    private val progress = ProgressStore(app)
    private val settings = SettingsStore(app)
    private val marks = EpisodeMarksStore(app)

    /** 当前搜索范围；null 表示搜全库。 */
    var scope by mutableStateOf(settings.folderScope)
        private set

    /** 本次刷新扫到的全部视频（已按片名从小到大排好），搜索时的全集。 */
    private var allVideos: List<VideoItem> = emptyList()

    /**
     * 与 [allVideos] 一一对应的文件名解析结果。
     *
     * 排序、分组、搜索三处都要用同一份解析 —— 以前每处各跑一遍
     * `EpisodeIndex.analyze`（七八个正则），几百条视频就是几千次正则匹配。
     */
    private var allInfos: List<NameInfo> = emptyList()

    var videos by mutableStateOf<List<VideoItem>>(emptyList())
        private set

    /** 分类视图用的分组（剧集 / 单片），跟 [videos] 同一次刷新算出来。 */
    var groups by mutableStateOf(LibraryGroups())
        private set

    /** 「全部视频」是不是分类视图。初值取自设置，所以上次的显示方式能续上。 */
    var categoryMode by mutableStateOf(settings.libraryCategory)
        private set

    var recents by mutableStateOf<List<RecentItem>>(emptyList())
        private set

    /**
     * 每条视频的 `uri → 最后更新时间`，分类视图用它决定「默认选中哪一季」。
     *
     * 与 [recents] 同一次读取：`recents` 只取最近 20 条、且滤掉了看完的，
     * 拿它推季号会漏（看了 30 集之后，上次那季的记录早被挤出 20 条以外了）。
     */
    var playedAt by mutableStateOf<Map<String, Long>>(emptyMap())
        private set

    /**
     * 「观看历史」卡片的内容：同一部剧一行，只到季号。
     *
     * 不在 [refresh] 里算 —— 那个方法每次回主页都会跑一遍，而这张卡片大多数时候没人打开。
     * 打开时调 [loadHistory] 现取，数据永远是最新的。
     */
    var history by mutableStateOf<List<HistoryRow>>(emptyList())
        private set

    var historyLoading by mutableStateOf(false)
        private set

    /** 「继续观看」的缩略图（退出播放时那一帧）。 */
    private val thumbs = ThumbnailStore(app)

    /**
     * 「内存清理」面板上的占用统计。
     *
     * null = 还没算（面板刚打开那一瞬），这时界面显示「…」而不是 0 B ——
     * 先画个 0 B 再跳成 12 MB 会像"数据在变"。
     * 打开面板时才算：遍历几个目录而已，但没必要每次回主页都做。
     */
    var cleanupStats by mutableStateOf<CleanupStats?>(null)
        private set

    /** 搜索框里的字。空串 = 不搜索。 */
    var query by mutableStateOf("")
        private set

    /**
     * 正在扫媒体库。
     *
     * 主页用它决定要不要摆骨架屏：**只有列表还是空的时候**才显示骨架，
     * 否则刷新时旧列表直接跳成新列表，画面闪一下。
     */
    var loading by mutableStateOf(false)
        private set

    /** 每次输入都取消上一次的过滤，避免快速打字时互相覆盖。 */
    private var searchJob: Job? = null

    fun refresh() {
        viewModelScope.launch {
            loading = true
            try {
                val currentScope = scope
                // MediaStore 查询失败（比如权限被拒）不应该崩，列表留空即可
                val result = runCatching { repo.queryVideos(currentScope) }
                val list = result.getOrDefault(emptyList())
                // 按片名从小到大：分类的分组也吃这一份顺序，所以两种视图的排列是一致的
                val sorted = withContext(Dispatchers.Default) { EpisodeIndex.sortedWithInfo(list) }
                allVideos = sorted.map { it.first }
                allInfos = sorted.map { it.second }

                /*
                 * 顺手清掉"已经不在媒体库里"的片子的记录。
                 *
                 * 只有三个前提同时成立才动手：
                 * ① 这次是**全库**刷新（限定文件夹时列表只有一部分，删了就是误伤）；
                 * ② 查询确实成功了（失败时列表是兜底的空列表，不能当"全都没了"）；
                 * ③ 列表非空（权限被撤销时媒体库也会返回空，这时清空等于把记录全毁）。
                 */
                if (currentScope == null && result.isSuccess && list.isNotEmpty()) {
                    LibraryMaintenance.purgeMissing(
                        getApplication(),
                        list.mapTo(HashSet()) { it.uri.toString() },
                    )
                }

                // 限定文件夹时，"继续观看"也要跟着受限，否则会点到一个已经不在范围内的片子
                val allowed = if (currentScope == null) null else list.mapTo(HashSet()) { it.uri.toString() }
                /*
                 * 「继续观看」的取舍（[continueRows]）：看完的不再一律消失 ——
                 * 后面还有下一集、且列表里没有同名的剧时留着当"往下看"的入口。
                 *
                 * 判"有没有下一集"要用**全库**的解析结果（[sorted]），不能用当前搜索结果：
                 * 搜到某部剧时，没被搜到的下一集不能因此"不存在"。
                 * 进度记录本身不删 —— 从列表点进去还要能接着播，「从头播放」的提示也靠它。
                 */
                val outros = runCatching { marks.outroStarts() }.getOrDefault(emptyMap())
                val slots = withContext(Dispatchers.Default) { LibraryIndex.seriesSlots(sorted) }
                recents = runCatching { progress.recent() }.getOrDefault(emptyList())
                    .filter { allowed == null || it.uri in allowed }
                    .let { continueRows(it, slots, outros) }
                // 分类视图的"默认季"靠它：必须在 applyFilter 之前赋值 ——
                // 分组一出来 SeriesRow 就会读这个 map，晚一步就是先画第一季再跳过去
                playedAt = runCatching { progress.lastPlayedByUri() }.getOrDefault(emptyMap())

                // 刷新后按当前的搜索词重算一遍（比如搜索状态下点了刷新）
                applyFilter(query)
            } finally {
                // 放在 finally 里：中途抛异常也得把骨架屏撤掉，
                // 否则列表会永远卡在"正在加载"的样子
                loading = false
            }
        }
    }

    /** 搜索框的 onValueChange。停顿 140ms 再算，连打不会每个字都跑一遍分组。 */
    fun onQueryChange(text: String) {
        if (text == query) return
        query = text
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (text.isNotBlank()) delay(140)
            applyFilter(text)
        }
    }

    /** 清空搜索词（搜索框右侧的 ×）。 */
    fun clearQuery() = onQueryChange("")

    private suspend fun applyFilter(text: String) {
        val base = allVideos
        val infos = allInfos
        // 过滤时连同解析结果一起筛，保持两者一一对应
        val picked = withContext(Dispatchers.Default) {
            if (text.isBlank()) base.indices.toList()
            else base.indices.filter { matches(base[it].title, text) }
        }
        videos = picked.map { base[it] }
        // 分组是一次纯计算（每条文件名都过一遍正则），几百条也就十几毫秒，
        // 但它不该占着主线程 —— 放在 Default 上算，算完再切回来赋值
        groups = withContext(Dispatchers.Default) {
            LibraryIndex.groupAnalyzed(picked.map { base[it] to infos[it] })
        }
    }

    fun setScope(uri: Uri, label: String) {
        settings.folderScope = FolderScope(uri, label)
        scope = settings.folderScope
        refresh()
    }

    fun clearScope() {
        settings.folderScope = null
        scope = null
        refresh()
    }

    /** 切换列表 / 分类视图，顺手落盘（下次打开 App 还用这个）。 */
    fun setViewCategory(category: Boolean) {
        categoryMode = category
        settings.libraryCategory = category
    }

    /**
     * 删掉「继续观看」里的一条记录。
     *
     * 进度记录一并删除 —— 只把它从列表里藏起来的话，下次点进同一集还会接着播，
     * 用户会以为"删除"没生效。删掉之后这部片子从「继续观看」消失、也不再续播。
     */
    fun deleteRecent(uri: String) {
        viewModelScope.launch {
            progress.delete(uri)
            recents = recents.filterNot { it.uri == uri }
            // 记录删了，"上次看到第几季"也不能再拿它算；缩略图一并删掉，别留孤儿文件
            playedAt = playedAt - uri
            thumbs.delete(uri)
            FrameCache.delete(getApplication(), uri)
        }
    }

    /** 读「观看历史」（卡片打开时调一次）。 */
    fun loadHistory() {
        viewModelScope.launch {
            historyLoading = true
            try {
                history = runCatching { progress.history() }.getOrDefault(emptyList())
            } finally {
                historyLoading = false
            }
        }
    }

    /** 「继续观看」某条缩略图；没有就返回 null（列表画一个占位）。 */
    suspend fun thumbnail(uri: String) = thumbs.load(uri)

    /** 读一次「内存清理」的占用统计（打开面板时调）。 */
    fun loadCleanupStats() {
        cleanupStats = null
        viewModelScope.launch {
            cleanupStats = runCatching { LibraryMaintenance.stats(getApplication()) }
                .getOrDefault(CleanupStats())
        }
    }

    /**
     * 「内存清理」：清空进度 / 播放设置 / 字幕副本 / 缩略图缓存。
     *
     * **观看历史不清**（[com.allplayer.data.ProgressStore.watchedTitles] 读的是独立的
     * `watch_history` 表），所以这里也不用把 [history] 置空 —— 那份数据本来就是对的。
     */
    fun clearAllRecords(onDone: () -> Unit) {
        viewModelScope.launch {
            LibraryMaintenance.clearAll(getApplication())
            cleanupStats = null
            refresh()
            onDone()
        }
    }
}

/**
 * 片名模糊匹配。
 *
 * 比之前先把标点、空格、大小写全抹掉（`mob-land.s01e01` → `moblands01e01`），
 * 这样输入 `mobland` / `mob land` / `S01E01` 都能命中；抹掉之后还查不到，
 * 再退一步按"字按顺序出现"算（`ml` → `MobLand`），也就是常见的模糊搜索。
 */
internal fun matches(title: String, rawQuery: String): Boolean {
    val q = fold(rawQuery)
    if (q.isEmpty()) return true
    val name = fold(title)
    if (name.contains(q)) return true
    if (fold(EpisodeIndex.displayName(title)).contains(q)) return true
    // 单字不做子序列匹配，否则随便一个字母都能命中一大片
    return q.length >= 2 && isSubsequence(q, name)
}

/** 去掉空白与标点，统一小写 —— 只留下真正参与比较的字符。 */
private fun fold(text: String): String =
    text.lowercase(Locale.US).filter { it.isLetterOrDigit() }

/** [query] 的字符是不是按顺序出现在 [text] 里。 */
private fun isSubsequence(query: String, text: String): Boolean {
    var i = 0
    for (ch in text) {
        if (i < query.length && ch == query[i]) i++
        if (i == query.length) return true
    }
    return i == query.length
}
