package com.allplayer.ui.home

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.allplayer.BuildConfig
import com.allplayer.data.CleanupStats
import com.allplayer.data.Episode
import com.allplayer.data.EpisodeIndex
import com.allplayer.data.HistoryRow
import com.allplayer.data.LibraryIndex
import com.allplayer.data.RecentItem
import com.allplayer.data.SeriesEntry
import com.allplayer.data.SingleEntry
import com.allplayer.data.VideoItem
import com.allplayer.data.folderLabel
import com.allplayer.ui.PlayTarget
import com.allplayer.ui.ThinProgressBar
import com.allplayer.ui.common.pressable
import com.allplayer.ui.formatBytes
import com.allplayer.ui.formatDuration
import com.allplayer.ui.i18n.AppLanguage
import com.allplayer.ui.i18n.I18n
import com.allplayer.ui.i18n.tr
import com.allplayer.ui.player.PanelPlacement
import com.allplayer.ui.player.PlayerPanel
import com.allplayer.ui.queryDisplayName
import com.allplayer.ui.theme.Dimens
import com.allplayer.ui.theme.Motion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 分类视图里每排几集：**固定 6 个**。
 *
 * 从 8 个降到 6 个，格子宽度直接多出三成，配上加高后的方框才像一个能点准的按钮，
 * 而不是一排挤在一起的小方格。6 个在 360dp 的窄屏上也还留得住间距。
 */
private const val CATEGORY_EPISODES_PER_ROW = 6

/**
 * 搜索框下方的留白。
 *
 * 标题栏和搜索框都不在 LazyColumn 里，所以它们下面那一段是**死的**：
 * 列表滚到哪儿，这块黑都在原地。留 10dp 就够把"固定区"和"滚动区"分开，
 * 再多就变成一条空荡荡的黑带，占地方又不起作用。
 */
private val HEADER_GAP = 10.dp

/** 「继续观看」行首缩略图的尺寸（16:9）。比一行文字略高一点，一眼能认出画面。 */
private val RECENT_THUMB_WIDTH = 96.dp
private val RECENT_THUMB_HEIGHT = 54.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(onPlay: (PlayTarget) -> Unit) {
    val context = LocalContext.current
    val vm: HomeViewModel = viewModel()
    var hasPermission by remember { mutableStateOf(context.hasVideoPermission()) }
    // 设置抽屉 + 它下面的几张卡片（观看历史 / 内存清理确认 / 关于）
    var showSettings by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showCleanup by remember { mutableStateOf(false) }
    var showLanguage by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    // 显示方式存在 ViewModel 里（初值来自 SharedPreferences）—— 切到分类视图后
    // 杀掉 App 再打开，还是分类视图
    val categoryMode = vm.categoryMode

    // 搜索框是否被点选：点选时整个列表压一层暗幕，点别处只取消搜索
    var searchFocused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    fun endSearch() {
        focusManager.clearFocus()
        keyboard?.hide()
        searchFocused = false
    }

    val listState = rememberLazyListState()
    val uiScope = rememberCoroutineScope()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (granted) vm.refresh()
    }

    // SAF 兜底：媒体库扫不到的目录（比如某些 App 的私有导出目录）也能直接播
    val openLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            onPlay(PlayTarget(uri, queryDisplayName(context, uri)))
        }
    }

    // 选搜索范围。授权必须持久化，否则重启 App 后 MediaStore/DocumentsContract 就没权限了
    val folderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            vm.setScope(uri, folderLabel(context, uri))
        }
    }

    LaunchedEffect(Unit) {
        if (context.hasVideoPermission()) vm.refresh()
        else permissionLauncher.launch(requiredVideoPermission())
    }

    // 返回键逐层关闭：先取消搜索，再关抽屉，最后才退出 App
    BackHandler(
        enabled = searchFocused || showSettings || showHistory || showCleanup ||
            showLanguage || showAbout,
    ) {
        when {
            searchFocused -> endSearch()
            // 这三张卡片都开在设置之上，先关最上面那张才回到设置
            showHistory -> showHistory = false
            showLanguage -> showLanguage = false
            showAbout -> showAbout = false
            showCleanup -> showCleanup = false
            else -> showSettings = false
        }
    }

    // 打开时现读一遍：刚看过的片子要立刻出现在历史里
    LaunchedEffect(showHistory) {
        if (showHistory) vm.loadHistory()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
    ) {
        Column(Modifier.fillMaxSize()) {
            // 标题行固定在顶部，只有下面的列表跟手滚动。
            // 搜索框点亮时，这一行的两个动作也先用来"退出搜索" —— 跟点列表里任何东西一样，
            // 第一下只取消输入态，不会顺手滚回顶部或弹出设置
            Header(
                onScrollTop = {
                    if (searchFocused) endSearch()
                    else uiScope.launch { listState.animateScrollToItem(0) }
                },
                onOpenSettings = {
                    if (searchFocused) endSearch() else showSettings = true
                },
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
            )

            // 搜索框固定在标题下面（原来这里是「搜索范围」提示条的位置）。
            // 不放进 LazyColumn：翻到列表深处还想改搜索词时，不用先滑回顶部。
            // 框下的 10dp 留白是这段"固定不滚动"区域的全部 —— 列表内容从它下面开始滚。
            SearchField(
                value = vm.query,
                onValueChange = { vm.onQueryChange(it) },
                onClear = { vm.clearQuery() },
                onFocusChange = { searchFocused = it },
                modifier = Modifier.padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = 4.dp,
                    bottom = HEADER_GAP,
                ),
            )

            /*
             * 列表区和「打开文件」按钮放进同一个 Box，上面再盖一层"搜索暗幕"。
             *
             * 暗幕必须盖住按钮 —— 搜索框点亮时，点任何地方（视频名、打开文件、空白处）
             * 都只应该取消搜索，不该顺手播一部片或弹一个文件选择器。
             * 层级靠绘制顺序实现：列表 → 按钮 → 暗幕。
             */
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                LazyColumn(
                    state = listState,
                    // 键盘弹起时只让**列表**避开键盘。
                    // 不能写在外层 Box 上：那样「打开文件」按钮会跟着一起被顶上去，
                    // 而它在键盘正上方并没有意义 —— 输入时根本不会去点它。
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                ) {
                    /*
                     * 骨架屏：只在"第一次扫库、列表还是空的"时候显示。
                     *
                     * 刷新时如果已经有列表了，就让旧列表留在屏幕上等新结果 ——
                     * 整屏换成骨架再换回来，反而比直接跳更晃。
                     */
                    if (vm.loading && vm.videos.isEmpty()) {
                        items(SKELETON_ROWS) { index ->
                            SkeletonRow(index)
                        }
                    }

                    // 搜索时藏起「继续观看」：它和搜索结果混在一起会让人分不清哪条是搜出来的
                    if (vm.recents.isNotEmpty() && vm.query.isBlank()) {
                        item(key = "recent-title") { SectionTitle(tr("继续观看")) }
                        items(vm.recents, key = { "recent-${it.uri}" }) { item ->
                            RecentRow(
                                item = item,
                                onClick = { onPlay(PlayTarget(Uri.parse(item.uri), item.title)) },
                                onDelete = {
                                    vm.deleteRecent(item.uri)
                                    Toast.makeText(
                                        context,
                                        I18n.t("已删除「%s」的观看记录").format(item.displayTitle),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                },
                                loadThumbnail = { uri -> vm.thumbnail(uri) },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }

                    item(key = "video-section-header") {
                        VideoSectionHeader(
                            count = vm.videos.size,
                            category = categoryMode,
                            searching = vm.query.isNotBlank(),
                            onToggle = { vm.setViewCategory(it) },
                        )
                    }

                    /*
                     * 两种显示方式之间**没有过渡动画**。
                     *
                     * 这里原本给每一行挂了 `Modifier.animateItem()`：模式一换，整屏的条目
                     * 同时淡入淡出 + 位移，几百条一起做就成了"残影"——旧布局还在半透明地
                     * 淡出，新布局已经压上来，看起来像卡住了一样慢。列表和分类的条目结构
                     * 完全不同（一行 vs 剧名 + 网格），本来也没有"同一条在移动"的语义，
                     * 直接换掉反而最干净。删除「继续观看」那条还留着动画（见上）。
                     */

                    if (vm.videos.isEmpty()) {
                        item(key = "empty-hint") {
                            EmptyHint(
                                hasPermission = hasPermission,
                                scoped = vm.scope != null,
                                query = vm.query,
                                onOpenFile = { openLauncher.launch(arrayOf("video/*")) },
                            )
                        }
                    } else if (!categoryMode) {
                        items(vm.videos, key = { it.uri.toString() }) { video ->
                            VideoRow(
                                video = video,
                                onClick = { onPlay(PlayTarget(video.uri, video.title)) },
                            )
                        }
                    } else {
                        // 分类：先是剧集（按季选集的网格），再是没有关联视频的单片
                        items(vm.groups.series, key = { "series-${it.episodes.first().item.uri}" }) { series ->
                            SeriesRow(
                                series = series,
                                // 默认季 = 上次看到的那一季（见 LibraryIndex.lastWatchedSeason）
                                playedAt = vm.playedAt,
                            ) { episode ->
                                onPlay(PlayTarget(episode.item.uri, episode.item.title))
                            }
                        }
                        items(vm.groups.singles, key = { "single-${it.item.uri}" }) { single ->
                            SingleVideoRow(single) {
                                onPlay(PlayTarget(single.item.uri, single.item.title))
                            }
                        }
                    }
                }

                // 打开文件：用主题红实心 —— 整个 App 只有一种红，跟播放进度条同一个色值
                Button(
                    onClick = { openLauncher.launch(arrayOf("video/*")) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(bottom = 20.dp)
                        .padding(horizontal = 16.dp),
                ) {
                    Icon(
                        Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(tr("打开"))
                }

                /*
                 * 搜索暗幕：只在搜索框点亮时出现，点一下只取消搜索。
                 *
                 * 用 alpha 动画而不是 AnimatedVisibility —— 这一层在 Column 里面，
                 * 那个作用域里的 AnimatedVisibility 是 ColumnScope 的扩展，套在 Box 里会选错重载。
                 * 不点亮时 alpha=0 且没有 clickable，事件直接穿过去。
                 */
                val scrim by animateFloatAsState(
                    targetValue = if (searchFocused) 0.26f else 0f,
                    animationSpec = Motion.Normal,
                    label = "searchScrim",
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = scrim))
                        .then(
                            if (searchFocused) {
                                Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { endSearch() },
                                )
                            } else {
                                Modifier
                            }
                        )
                )
            }
        }

        // ---------- 设置抽屉 ----------
        // 放在最后画：遮罩才能盖住上面的列表和「打开文件」按钮。
        // 外层 Box 已经做过 systemBarsPadding，抽屉落在状态栏之下、导航栏之上，
        // 所以这里不再自己补 statusTop，否则卡片顶部会多出一段空白
        SettingsDrawer(
            visible = showSettings,
            scopeLabel = vm.scope?.label,
            onDismiss = { showSettings = false },
            onPickFolder = {
                showSettings = false
                folderLauncher.launch(vm.scope?.uri)
            },
            onClearScope = {
                showSettings = false
                vm.clearScope()
            },
            onRefresh = {
                showSettings = false
                vm.refresh()
            },
            onClearRecords = {
                // 打开面板时才统计：遍历几个目录，没必要每次回主页都做
                vm.loadCleanupStats()
                showCleanup = true
            },
            onHistory = { showHistory = true },
            onLanguage = { showLanguage = true },
            onAbout = { showAbout = true },
        )

        HistoryDrawer(
            visible = showHistory,
            rows = vm.history,
            loading = vm.historyLoading,
            onDismiss = { showHistory = false },
        )

        CleanupDrawer(
            visible = showCleanup,
            stats = vm.cleanupStats,
            onDismiss = { showCleanup = false },
            onConfirm = {
                showCleanup = false
                vm.clearAllRecords {
                    Toast.makeText(context, I18n.t("已清除进度与缓存"), Toast.LENGTH_SHORT).show()
                }
            },
        )

        LanguageDrawer(
            visible = showLanguage,
            current = I18n.language,
            onDismiss = { showLanguage = false },
            onPick = { lang ->
                I18n.switchTo(context, lang)
                showLanguage = false
            },
        )

        AboutDrawer(
            visible = showAbout,
            onDismiss = { showAbout = false },
        )
    }
}

/** 设置抽屉：搜索范围 / 刷新 / 观看历史 / 内存清理 / 语言 / 关于。 */
@Composable
private fun SettingsDrawer(
    visible: Boolean,
    scopeLabel: String?,
    onDismiss: () -> Unit,
    onPickFolder: () -> Unit,
    onClearScope: () -> Unit,
    onRefresh: () -> Unit,
    onHistory: () -> Unit,
    onClearRecords: () -> Unit,
    onLanguage: () -> Unit,
    onAbout: () -> Unit,
) {
    PlayerPanel(
        visible = visible,
        placement = PanelPlacement.End,
        // 跟主页同色：卡片一整条贴在右边，颜色不一样会像另一个界面
        containerColor = MaterialTheme.colorScheme.background,
        onDismiss = onDismiss,
    ) {
        // 不写字：这一屏就四个动作，标题只是占地方。
        // 「×」靠 DrawerHeader 里的共同排版，和主页的「⋮」上下对齐
        DrawerHeader(title = null, onDismiss = onDismiss)
        Spacer(Modifier.height(6.dp))
        DrawerItem(
            icon = Icons.Rounded.FolderOpen,
            title = tr("搜索范围"),
            detail = scopeLabel ?: tr("全部文件夹"),
            onClick = onPickFolder,
        )
        // 主页上的「范围」提示条去掉之后，解除限定只能放这里，否则限定一次就再也回不到全库
        if (scopeLabel != null) {
            DrawerItem(
                icon = Icons.Rounded.Close,
                title = tr("恢复全部文件夹"),
                onClick = onClearScope,
            )
        }
        DrawerItem(
            icon = Icons.Rounded.Refresh,
            title = tr("刷新"),
            onClick = onRefresh,
        )
        DrawerItem(
            icon = Icons.Rounded.History,
            title = tr("观看历史"),
            onClick = onHistory,
        )
        DrawerItem(
            icon = Icons.Rounded.CleaningServices,
            title = tr("内存清理"),
            onClick = onClearRecords,
        )
        DrawerItem(
            icon = Icons.Rounded.Translate,
            title = tr("语言"),
            // 当前语言直接写在按钮上：不用点进去才知道现在用的是哪种
            detail = languageName(I18n.language),
            onClick = onLanguage,
        )
        DrawerItem(
            icon = Icons.Rounded.Info,
            title = tr("关于"),
            onClick = onAbout,
        )
        Spacer(Modifier.weight(1f))
    }
}

/**
 * 「语言」卡片：中文 / English 二选一。
 *
 * 选中的那一项**变红并打勾** —— 和主页「选中的季号变红」同一套语义。
 * 两种语言的名字都用它们自己的写法（`中文` / `English`），不跟着当前语言翻译 ——
 * 英文界面里写 "Chinese" 反而让只想切回中文的人要认一遍单词。
 *
 * 切换是**立即生效**的（[I18n] 的语言是 Compose 状态，不重启 Activity、不黑屏），
 * 所以点完直接把卡片收掉，用户马上能看到新界面。
 */
@Composable
private fun LanguageDrawer(
    visible: Boolean,
    current: AppLanguage,
    onDismiss: () -> Unit,
    onPick: (AppLanguage) -> Unit,
) {
    PlayerPanel(
        visible = visible,
        placement = PanelPlacement.End,
        containerColor = MaterialTheme.colorScheme.background,
        onDismiss = onDismiss,
    ) {
        DrawerHeader(title = tr("语言"), onDismiss = onDismiss)
        Spacer(Modifier.height(8.dp))
        AppLanguage.entries.forEach { lang ->
            LanguageOption(
                label = languageName(lang),
                selected = lang == current,
                onClick = { onPick(lang) },
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            tr("切换后界面立即生效"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        Spacer(Modifier.weight(1f))
    }
}

/** 语言列表的一行：左边名字，选中时变红并在右边打勾。 */
@Composable
private fun LanguageOption(label: String, selected: Boolean, onClick: () -> Unit) {
    val tint = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = tint,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                Icons.Rounded.Check,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** 语言的"自称"：界面语言无论切到哪种，这两个名字都保持原样。 */
private fun languageName(lang: AppLanguage): String = when (lang) {
    AppLanguage.ZH -> "中文"
    AppLanguage.EN -> "English"
}

/** 「内存清理」的二次确认：确认在上、取消在下。 */
@Composable
private fun CleanupDrawer(
    visible: Boolean,
    stats: CleanupStats?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    PlayerPanel(
        visible = visible,
        placement = PanelPlacement.End,
        containerColor = MaterialTheme.colorScheme.background,
        onDismiss = onDismiss,
    ) {
        DrawerHeader(title = tr("内存清理"), onDismiss = onDismiss)
        Spacer(Modifier.height(20.dp))
        Text(
            tr("将清除进度与缓存"),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            // stats 还没算完时显示「…」：先画 0 B 再跳成 12 MB 会像数字在乱跳
            stats?.let { tr("可释放 %s").format(formatBytes(it.totalBytes)) } ?: tr("正在统计…"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(18.dp))
        CleanupSizeRow(tr("进度与播放设置"), stats?.databaseBytes)
        CleanupSizeRow(tr("字幕副本"), stats?.subtitleBytes)
        // 两种缩略图分开算、合并显示：用户不关心是"退出截图"还是"进度条预取"，
        // 只知道这是缩略图占的地方
        CleanupSizeRow(
            tr("缩略图缓存"),
            stats?.let { it.thumbnailBytes + it.frameBytes },
        )

        Spacer(Modifier.height(16.dp))
        Text(
            // 「观看历史会保留」必须写出来：用户对"内存清理"最担心的就是
            // 把看过的记录一起清掉（以前确实会），先说清楚比事后解释省事
            tr("进度、字幕与播放设置会被删除\n观看历史会保留"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onConfirm,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(tr("确认"))
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onDismiss,
            // 取消用中性色：两个按钮都是红的会分不清哪个是"真的删"
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(tr("取消"))
        }
        Spacer(Modifier.weight(1f))
    }
}

/** 「内存清理」里的一行：左边是什么，右边多大；还没统计完显示「…」。 */
@Composable
private fun CleanupSizeRow(label: String, bytes: Long?) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            bytes?.let { formatBytes(it) } ?: "…",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * 「关于」：版本号一行，开发者一行。
 *
 * 两行摆成"标签列 + 数值列"：`v1.0.0` 与 `Jiakai Zhang` 的左边缘对齐在同一条竖线上，
 * 标签与数值之间留出 20dp。直接拼成一句 `版本号 v1.0.0` 时，
 * 名字和版本号各自从标签后面起，两行参差不齐。
 */
@Composable
private fun AboutDrawer(
    visible: Boolean,
    onDismiss: () -> Unit,
) {
    PlayerPanel(
        visible = visible,
        placement = PanelPlacement.End,
        containerColor = MaterialTheme.colorScheme.background,
        onDismiss = onDismiss,
    ) {
        DrawerHeader(title = tr("关于"), onDismiss = onDismiss)
        Spacer(Modifier.height(26.dp))
        AboutRow(tr("版本号"), "v${BuildConfig.VERSION_NAME}")
        Spacer(Modifier.height(14.dp))
        AboutRow(tr("开发者"), "Jiakai Zhang")
        Spacer(Modifier.weight(1f))
    }
}

/**
 * 「观看历史」：标题 + 搜索框固定在上，下面只有列表在滚。
 *
 * 数据是**按剧聚合**的（[HistoryRow]）：同一部剧不管看过几集、几季都只占一行，
 * 行尾只跟季号（`Mobland　S01 S02`）—— 一集一行会把这里变成进度表的翻版，
 * 而用户想看的是"我看过哪些剧"。
 *
 * 搜索框直接复用主页那个 [SearchField]（同样的缩放回弹、同样的配色），
 * 框下也只留 [HEADER_GAP] —— 两处"搜索框到内容"的距离要一样，切过来才不觉得跳。
 */
@Composable
private fun HistoryDrawer(
    visible: Boolean,
    rows: List<HistoryRow>,
    loading: Boolean,
    onDismiss: () -> Unit,
) {
    // 每次打开都从空搜索开始，不然上次的词会留在框里
    var query by remember(visible) { mutableStateOf("") }

    PlayerPanel(
        visible = visible,
        placement = PanelPlacement.End,
        containerColor = MaterialTheme.colorScheme.background,
        onDismiss = onDismiss,
    ) {
        DrawerHeader(title = tr("观看历史"), onDismiss = onDismiss)
        // 固定区：搜索框（不放进 LazyColumn，翻到历史深处还能改搜索词）
        SearchField(
            value = query,
            onValueChange = { query = it },
            onClear = { query = "" },
            // 面板里没有暗幕那一套，聚焦只影响框本身
            onFocusChange = {},
            modifier = Modifier.padding(top = 4.dp, bottom = HEADER_GAP),
        )

        // 剧名匹配走主页同一套规则（去掉标点、大小写、子序列），搜"mob"能中"MobLand"
        val shown = remember(rows, query) {
            if (query.isBlank()) rows else rows.filter { matches(it.title, query) }
        }
        if (shown.isEmpty()) {
            Spacer(Modifier.height(28.dp))
            Text(
                when {
                    loading -> tr("正在读取…")
                    query.isBlank() -> tr("还没有观看记录")
                    else -> tr("没有匹配的片子")
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.weight(1f))
            return@PlayerPanel
        }

        LazyColumn(
            Modifier
                .fillMaxSize()
                // 键盘弹起来时列表自己让开，标题和搜索框不动
                .imePadding(),
        ) {
            items(shown, key = { "${it.title}#${it.lastWatchedAt}" }) { row ->
                HistoryRowView(row)
            }
        }
    }
}

/** 观看历史的一行：左边剧名，右边季号（`S01 S02`）。 */
@Composable
private fun HistoryRowView(row: HistoryRow) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            row.title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (row.seasons.isNotEmpty()) {
            Spacer(Modifier.width(Dimens.SpaceSm))
            Text(
                // 只到季：看过 E01~E08 也只写 S01，一行一部剧才放得下
                row.seasons.joinToString(" ") { seasonLabel(it) },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

/** 「关于」里的一行：左标签定宽，右值从同一条竖线开始。 */
@Composable
private fun AboutRow(label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            // 定宽而不是用 weight：`版本号` / `开发者` 都是三个字，60dp 刚好不被压成省略号
            modifier = Modifier.width(60.dp),
        )
        Spacer(Modifier.width(20.dp))
        Text(
            value,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * 抽屉顶行：左边可选的标题，右边关闭键。
 *
 * **关闭键必须和主页标题栏的「⋮」落在同一条线上**，否则每次开卡片都觉得它在乱飘：
 * 主页的按钮是内容顶 20dp 处、48dp 见方（中心 44dp）；
 * 面板自己有 10dp 上内边距，所以这里先补 10dp，再摆一个同样的 48dp 按钮 —— 中心 44dp，
 * 横向也都用 24dp 的一半，两边只差面板那 2dp 的内边距。
 */
@Composable
private fun DrawerHeader(title: String?, onDismiss: () -> Unit) {
    Spacer(Modifier.height(10.dp))
    Row(
        Modifier
            .fillMaxWidth()
            .height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (title != null) {
            Text(
                title,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
            Icon(
                Icons.Rounded.Close,
                contentDescription = tr("关闭"),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun DrawerItem(
    icon: ImageVector,
    title: String,
    detail: String? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(
                shape = RoundedCornerShape(10.dp),
                pressedScale = 0.98f,
            ) { onClick() }
            .padding(horizontal = 6.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(Dimens.SpaceMd))
        Text(
            title,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        if (detail != null) {
            Text(
                detail,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.widthIn(max = 110.dp),
            )
        }
    }
}

/**
 * 标题栏：只有「Z Player」和右侧的「⋮」。
 *
 * 整行可点 —— 列表滑下去很远时，点一下标题就回到顶部（老手机的惯例）。
 * 右侧的「⋮」自己消费点击，不会顺带触发回顶。
 */
@Composable
private fun Header(
    onScrollTop: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onScrollTop,
            )
            .padding(top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val accent = MaterialTheme.colorScheme.primary
        Text(
            buildAnnotatedString {
                // 字母 Z 用主题红（与滑杆激活段同色），其余保持正文色
                withStyle(SpanStyle(color = accent)) { append("Z") }
                append(" Player")
            },
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
        )
        // 设置：横向三个点，点开从右侧滑出抽屉
        IconButton(onClick = onOpenSettings) {
            Icon(
                Icons.Rounded.MoreHoriz,
                contentDescription = tr("设置"),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/**
 * 「全部视频」标题栏 + 右侧的显示方式切换。
 *
 * 两个图标都摆着（列表 / 分类），当前那个用主题红 —— 只放一个图标的话，
 * 用户永远看不出现在是哪种模式、点一下会变成什么。
 */
@Composable
private fun VideoSectionHeader(
    count: Int,
    category: Boolean,
    searching: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 20.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            when {
                count == 0 -> if (searching) tr("搜索结果") else tr("视频")
                searching -> tr("搜索结果 · %d").format(count)
                else -> tr("全部视频 · %d").format(count)
            },
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        ViewModeIcon(
            // 列表图标有从左到右的语义，用 AutoMirrored 版（RTL 下会自己翻转）
            icon = Icons.AutoMirrored.Rounded.ViewList,
            description = tr("列表模式"),
            selected = !category,
        ) { onToggle(false) }
        ViewModeIcon(
            icon = Icons.Rounded.GridView,
            description = tr("分类模式"),
            selected = category,
        ) { onToggle(true) }
    }
}

@Composable
private fun ViewModeIcon(
    icon: ImageVector,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(32.dp)
            .pressable(
                shape = RoundedCornerShape(8.dp),
                pressedScale = 0.88f,
            ) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * 片名搜索框。
 *
 * 只用一个贴地的胶囊 + 一根裸输入框（不套 TextField 的描边 / 说明行）——
 * 它长在标题下面，看起来该是"列表的一部分"，而不是一个要填的表单。
 *
 * 被点选时：整体放大 3%（`graphicsLayer` 缩放，不占布局，周围不会跟着动）、
 * 底色变实一点、描一圈淡主题色边框 —— 三个小变化叠起来，"正在输入"这件事一眼就看得出来。
 */
@Composable
private fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    onClear: () -> Unit,
    onFocusChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    // 缩放走弹簧而不是 tween：tween 是匀速的，1.0 → 1.03 显得"平"；
    // 弹簧带一点回弹，点选搜索框时像"被吸进去"而不是"被拉过去"
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.03f else 1f,
        animationSpec = Motion.Spring,
        label = "searchFieldScale",
    )
    val shape = RoundedCornerShape(12.dp)

    Row(
        modifier
            .fillMaxWidth()
            // 先缩放再定尺寸：缩放只影响绘制，40dp 的高度和周围间距还是原样
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .height(40.dp)
            .clip(shape)
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(
                    alpha = if (focused) 0.85f else 0.6f
                )
            )
            .border(
                width = 1.dp,
                color = if (focused) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                else Color.Transparent,
                shape = shape,
            )
            // 点胶囊的空白处（图标 / 内边距）也能进入输入态，不用非得点中那根细输入框
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { focusRequester.requestFocus() }
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.Search,
            contentDescription = null,
            tint = if (focused) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        /*
         * 点中搜索框后、光标下方一闪一闪的那个红色"水滴"，是系统的**光标拖柄**
         * （text selection handle，Android 12+ 起是水滴形）：它出现在光标位置，
         * 按住可以左右拖动光标，几秒不动就自动消失。
         *
         * 搜索框只有一行短词，拖柄没什么用，而它是主题红，闪起来特别扎眼。
         * 把 handleColor 设成透明就等于关掉它 —— 光标本身（cursorBrush）不受影响，
         * 选中文字的淡红底色也保留，长按选词时依然有反馈。
         */
        CompositionLocalProvider(
            LocalTextSelectionColors provides TextSelectionColors(
                handleColor = Color.Transparent,
                backgroundColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
            )
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester)
                    .onFocusChanged { state ->
                        if (focused != state.isFocused) {
                            focused = state.isFocused
                            onFocusChange(state.isFocused)
                        }
                    },
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) {
                            Text(
                                tr("搜索片名"),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                            )
                        }
                        inner()
                    }
                },
            )
        }
        if (value.isNotEmpty()) {
            IconButton(onClick = onClear, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = tr("清空搜索"),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        } else {
            Spacer(Modifier.width(8.dp))
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 20.dp, bottom = 10.dp),
    )
}

/**
 * 「继续观看」的一行。
 *
 * 左侧是**退出播放那一刻的画面**（[RecentThumb]）：只看片名很多时候想不起来
 * "这一集看到哪儿了"，一张缩略图比进度百分比直观得多。
 *
 * 右侧是「删除」：看腻了 / 想把某一条记录单独清掉时，不用去设置里清空全部。
 * 删除不可撤销，所以点第一下只是把按钮换成「确认 / 取消」，第二次才真删。
 *
 * 删掉的是**进度记录**：这条片子从「继续观看」消失，也不会再自动续播
 * （进度没了，下次点进去就是从头开始）。
 */
@Composable
private fun RecentRow(
    item: RecentItem,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    loadThumbnail: suspend (String) -> Bitmap?,
    modifier: Modifier = Modifier,
) {
    var confirming by remember(item.uri) { mutableStateOf(false) }
    /*
     * 右侧文字块的实际高度（px）。
     *
     * 缩略图要"和右边一样高"，但不能写死一个 dp：系统字号调大后 titleMedium / bodySmall
     * 的行高跟着变大，写死 54dp 就会比文字矮一截、上下留空。
     * 这里量一次右侧 Column 的高度再喂给缩略图；Column 的高度只由它自己的文字决定，
     * 不会因为缩略图变高而变高，所以不会来回震荡。
     */
    var contentHeightPx by remember(item.uri) { mutableIntStateOf(0) }

    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Dimens.RowRadius))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RecentThumb(
            uri = item.uri,
            // 同一集重看一遍要换成新的那一帧：updatedAt 变了就重新读
            stamp = item.updatedAt,
            heightPx = contentHeightPx,
            loadThumbnail = loadThumbnail,
        )
        Spacer(Modifier.width(12.dp))

        Column(
            Modifier
                .weight(1f)
                .onGloballyPositioned { contentHeightPx = it.size.height }
        ) {
            Text(
                // 「剧名 + 季集 + 分集名」：`MobLand S01 E10 The Beast in Me`，
                // 发布信息（2160p / WEB-DL / H.265…）一律不显示。
                // 只占一行，放不下就省略号截断 —— 换行会把进度条顶得高低不齐。
                item.displayTitle,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(7.dp))
            ThinProgressBar(
                progress = item.fraction,
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                tr("已看 %s / %s").format(formatDuration(item.positionMs), formatDuration(item.durationMs)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.width(Dimens.SpaceSm))

        if (confirming) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SmallTextButton(
                    text = tr("取消"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                ) { confirming = false }
                SmallTextButton(
                    text = tr("删除"),
                    color = MaterialTheme.colorScheme.primary,
                ) {
                    confirming = false
                    onDelete()
                }
            }
        } else {
            SmallTextButton(
                text = tr("删除"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            ) { confirming = true }
        }
    }
}

/**
 * 行首的缩略图：退出播放时存下的那张（[com.allplayer.data.ThumbnailStore]）。
 *
 * 高度取右侧文字块量出来的 [heightPx]（首帧还没量到时退回 [RECENT_THUMB_HEIGHT]），
 * 这样无论系统字号多大，图和右边那块内容都上下对齐、一样高。
 * 宽度不动：96dp 配 16:9 的片子刚好，图高一点就多露一点画面。
 *
 * 没有图（还没退出过 / 刚清过记录）时画一个中性底 + 电影图标占位 ——
 * 直接留空的话这一行的文字会跟着缩进量左右跳。
 */
@Composable
private fun RecentThumb(
    uri: String,
    stamp: Long,
    heightPx: Int,
    loadThumbnail: suspend (String) -> Bitmap?,
) {
    // stamp 参与 key：同一集看了第二遍之后要换成新的那一帧
    val bitmap by produceState<Bitmap?>(null, uri, stamp) {
        /*
         * 缩略图是**退出播放时**在 IO 线程上截的，可能比主页晚几十到几百毫秒落盘。
         * 只读一次的话，刚退出回来那一下会一直显示占位图（produceState 不会自己重跑），
         * 所以这里短轮询几次；没有图的行代价只是几次"文件不存在"的判断。
         */
        repeat(6) { attempt ->
            val loaded = loadThumbnail(uri)
            if (loaded != null) {
                value = loaded
                return@produceState
            }
            if (attempt < 5) delay(150)
        }
    }
    /*
     * 高度跟右侧文字块走，但**不缩到比原来还小**：
     * 默认字号下算出来约 51dp（比 54dp 略矮），保留 54dp 的手感；
     * 系统字号调大后文字块变高（60dp+），缩略图跟着长，两边始终齐平。
     */
    val measured = if (heightPx > 0) with(LocalDensity.current) { heightPx.toDp() } else 0.dp
    val thumbHeight = maxOf(measured, RECENT_THUMB_HEIGHT)
    Box(
        Modifier
            .width(RECENT_THUMB_WIDTH)
            .height(thumbHeight)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
        contentAlignment = Alignment.Center,
    ) {
        val frame = bitmap
        if (frame != null) {
            Image(
                bitmap = frame.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                Icons.Rounded.Movie,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * 行尾的小文字按钮（「删除」/「取消」）。
 *
 * 不用 Material 的 TextButton：它有 40dp 的最小高度，会把「继续观看」的行撑高，
 * 而这里只是行尾一个辅助入口，低调一点更合适。
 */
@Composable
private fun SmallTextButton(
    text: String,
    color: Color,
    onClick: () -> Unit,
) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        maxLines = 1,
        modifier = Modifier
            .pressable(
                shape = RoundedCornerShape(8.dp),
                pressedScale = 0.9f,
            ) { onClick() }
            .padding(horizontal = 8.dp, vertical = 6.dp),
    )
}

/**
 * 列表模式的一行：左边片名，右边总时长。
 *
 * 片名只留「剧名 + 季集 + 分集名」（`MobLand S01 E10 The Beast in Me`），
 * 删除大小与其余发布信息 —— 一行里塞三样东西，片名就被挤成省略号了；
 * 体积对"挑片"也没什么帮助。
 *
 * 片名**只占一行**，放不下就省略号截断：换行的话右边那个时长会被顶得忽上忽下。
 */
@Composable
private fun VideoRow(
    video: VideoItem,
    onClick: () -> Unit,
) {
    val name = remember(video.title) { EpisodeIndex.displayName(video.title) }
    val meta = formatDuration(video.durationMs).takeIf { video.durationMs > 0 }.orEmpty()

    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Dimens.RowRadius))
            .clickable(onClick = onClick)
            // 上下 12dp：与分类视图里 [SeriesRow] 的顶端内边距同值，
            // 「全部视频」标题行到第一行剧名之间的距离在两种模式下才一样
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            name,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            // 按**基线**对齐而不是按外框居中：15sp 与 12sp 的文本框高度不同，
            // 居中会让小字整体偏下；压在一条基线上，两者视觉中线才是齐的
            modifier = Modifier
                .weight(1f)
                .alignByBaseline(),
        )
        if (meta.isNotEmpty()) {
            Spacer(Modifier.width(Dimens.SpaceMd))
            Text(
                meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.alignByBaseline(),
            )
        }
    }
}

/**
 * 分类视图里的一部剧：剧名 + 季切换，下面按排铺集号。
 *
 * 季切换**只有一季也画**（`S01` 红字）—— 用户要的是"这部剧现在是第几季"这个信息，
 * 而不是"能不能点"。只有文件名里完全没写季（`第03集` / `EP03`）时才没有可画的季号。
 *
 * **默认选中"上次看到的那一季"**（[playedAt] 来自进度表）：看到 `S02E05` 之后重新打开
 * App，或者从列表模式切回分集模式，`S02` 都是红的、下面直接列出第二季的集。
 * 用户点过季号之后以点的那一季为准 —— 也就是"默认值 + 可覆盖"：
 * 覆盖值只活在这一次组合里，这一行被销毁重建（换模式、滚出屏幕再回来）就又回到默认季。
 */
@Composable
private fun SeriesRow(
    series: SeriesEntry,
    playedAt: Map<String, Long>,
    onPlay: (Episode) -> Unit,
) {
    val seasons = series.seasons
    val firstSeason = seasons.firstOrNull() ?: series.episodes.firstOrNull()?.season ?: 1
    /*
     * picked = 用户在这一次组合里点过的季（null = 没点过）。
     *
     * 不能把默认季直接写进 `remember` 的初值：进度表是异步读完的，第一帧拿到的
     * 还是空 map，写死的初值就永远是第一季了。所以默认值每次组合都重新算，
     * 用户点过才留下覆盖值 —— 进度晚到一步也能自己纠正过来。
     */
    var picked by remember(series.title) { mutableStateOf<Int?>(null) }
    val lastSeason = remember(series.title, playedAt) {
        LibraryIndex.lastWatchedSeason(series.episodes, playedAt)
    }
    // 刷新后季数可能变了（补了新一季 / 删了旧一季），选中的季不存在时逐级回落
    val season = picked?.takeIf { it in seasons }
        ?: lastSeason?.takeIf { it in seasons }
        ?: firstSeason
    val shown = series.episodes.filter { it.season == season }

    Column(
        Modifier
            .fillMaxWidth()
            // 顶端 12dp 与列表模式的 [VideoRow] 一致：两种模式下「全部视频」标题行
            // 到第一行剧名之间的距离必须一样（下面 bottom 6dp 是剧与剧之间的呼吸）
            .padding(top = 12.dp, bottom = 6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                series.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                // weight(1f) 而不是 weight(1f, fill = false)：把剩余宽度全吃掉，
                // 季号才会被顶到屏幕最右侧（剧名太长时自己省略）
                modifier = Modifier.weight(1f),
            )
            if (seasons.isNotEmpty()) {
                Spacer(Modifier.width(12.dp))
                seasons.forEach { item ->
                    val active = item == season
                    Text(
                        seasonLabel(item),
                        color = if (active) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                        maxLines = 1,
                        modifier = Modifier
                            .pressable(
                                shape = RoundedCornerShape(6.dp),
                                pressedScale = 0.88f,
                            ) { picked = item }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))

        shown.chunked(CATEGORY_EPISODES_PER_ROW).forEach { row ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                row.forEach { episode ->
                    EpisodeBox(
                        episode = episode,
                        modifier = Modifier.weight(1f),
                        onClick = { onPlay(episode) },
                    )
                }
                // 补空位，否则最后一排不足 6 个时前面的方框会被拉宽
                repeat(CATEGORY_EPISODES_PER_ROW - row.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * 一个集号方框：`01`、`02`……
 *
 * 高度 44dp：既是**看得清**的字号容器，也刚好压到 48dp 的推荐触控下限附近
 * （方框本身有外边距，实际可点区域还要大一圈）。以前 34dp 配 13sp，
 * 一行 8 个时手指经常点到隔壁那一集。
 */
@Composable
private fun EpisodeBox(episode: Episode, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(Dimens.ChipRadius)
    Box(
        modifier
            .height(44.dp)
            .pressable(
                shape = shape,
                pressedScale = 0.9f,
            ) { onClick() }
            .border(1.dp, MaterialTheme.colorScheme.outline, shape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            episode.episodeCode ?: "··",
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/** 分类视图里的一部单片：名字一行，右侧只跟**总时长**（体积对"挑片"没帮助，还挤占片名）。 */
@Composable
private fun SingleVideoRow(single: SingleEntry, onClick: () -> Unit) {
    val video = single.item
    val meta = formatDuration(video.durationMs).takeIf { video.durationMs > 0 }.orEmpty()

    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            single.displayName,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            // 同 [VideoRow]：与右侧小字按基线对齐
            modifier = Modifier
                .weight(1f)
                .alignByBaseline(),
        )
        if (meta.isNotEmpty()) {
            Spacer(Modifier.width(Dimens.SpaceMd))
            Text(
                meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.alignByBaseline(),
            )
        }
    }
}

/** `1` → `S01`。跟发布命名一致，比「第一季」短，一排季号也不挤。 */
private fun seasonLabel(season: Int): String =
    String.format(java.util.Locale.US, "S%02d", season)

/**
 * 列表为空时的提示。
 *
 * 四种空态（搜索无结果 / 没权限 / 文件夹里没有 / 媒体库是空的）以前只有一行文字，
 * 长得几乎一样，用户分不清到底是"搜错了"还是"根本没权限"。
 * 现在每种配一个不同的图标，一眼就能区分。
 */
@Composable
private fun EmptyHint(
    hasPermission: Boolean,
    scoped: Boolean,
    query: String,
    onOpenFile: () -> Unit,
) {
    // 搜索没结果时说"没搜到"而不是"没视频"——后者会让人以为片库空了
    val searching = query.isNotBlank()
    val icon = when {
        searching -> Icons.Rounded.SearchOff
        !hasPermission -> Icons.Rounded.Lock
        scoped -> Icons.Rounded.FolderOff
        else -> Icons.Rounded.Movie
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 40.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(26.dp),
            )
        }
        Text(
            when {
                searching -> tr("没有找到「%s」").format(query.trim())
                !hasPermission -> tr("还没有读取视频的权限")
                scoped -> tr("所选文件夹里没有视频")
                else -> tr("媒体库里没找到视频")
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        Text(
            when {
                searching -> tr("换个关键词试试，或清空搜索框")
                scoped -> tr("可以在设置里换一个文件夹，或恢复搜索全部文件夹")
                else -> tr("也可以直接用「打开」选一个视频播放")
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        if (!searching) {
            TextButton(onClick = onOpenFile) { Text(tr("选择视频文件")) }
        }
    }
}

/** 骨架屏一行的条数。 */
private const val SKELETON_ROWS = 6

/**
 * 骨架屏的一行：两条灰条（片名 + 时长），亮度缓慢来回呼吸。
 *
 * 用无限循环的 alpha 动画模拟"正在加载"的呼吸感，比一个静止的灰块更像"在等"。
 * 呼吸的周期比界面其它动效长（900ms），免得和操作反馈抢注意力。
 */
@Composable
private fun SkeletonRow(index: Int) {
    val base = if (index % 2 == 0) 0.12f else 0.08f
    val alpha by animateFloatAsState(
        targetValue = base,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skeletonAlpha",
    )
    val shape = RoundedCornerShape(6.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth(0.55f)
                .height(15.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = alpha)),
        )
        Spacer(Modifier.height(9.dp))
        Box(
            Modifier
                .fillMaxWidth(0.28f)
                .height(11.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = alpha * 0.8f)),
        )
    }
}

// ---------- 权限小工具 ----------

private fun requiredVideoPermission(): String =
    if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_VIDEO
    else Manifest.permission.READ_EXTERNAL_STORAGE

private fun Context.hasVideoPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, requiredVideoPermission()) == PackageManager.PERMISSION_GRANTED
