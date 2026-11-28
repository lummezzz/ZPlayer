package com.allplayer.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.allplayer.data.Episode
import com.allplayer.data.ExtraSubtitle
import com.allplayer.player.DiagSection
import com.allplayer.subtitle.SubtitleCandidate
import com.allplayer.ui.i18n.I18n
import com.allplayer.ui.i18n.tr
import com.allplayer.ui.theme.Motion
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** 侧边面板宽度。竖屏最窄也有 360dp，留一点余量让遮罩可点。 */
private val PANEL_WIDTH = 316.dp

/** 选集里电影名的字号。 */
private val FILENAME_SIZE = 14.sp

/** 字幕面板里正在被拖动的滑块。 */
internal enum class SubtitleField { SIZE, POSITION }

/** 卡片弹出方向。横屏统一从右侧；竖屏倍速/字幕/音轨从底部、诊断从左侧。 */
internal enum class PanelPlacement { Start, End, Bottom }

/**
 * 面板外壳：遮罩 + 滑入动画。
 * 面板常驻组合树，靠 visible 驱动进出场，所以关闭时也能看到滑出过程。
 */
@Composable
internal fun PlayerPanel(
    visible: Boolean,
    placement: PanelPlacement,
    containerColor: Color,
    onDismiss: () -> Unit,
    scrimAlpha: Float = 1f,
    heightFraction: Float = 1f,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = Motion.FadeIn,
            exit = Motion.FadeOut,
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.42f * scrimAlpha))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    )
            )
        }

        // 滑出的位移用默认的弹簧（位移本身就该有"被推出去"的物理感），
        // 淡入淡出走全局动效 Token，和主页保持同一套节奏
        val enter = when (placement) {
            PanelPlacement.End -> slideInHorizontally { it } + fadeIn(Motion.Normal)
            PanelPlacement.Start -> slideInHorizontally { -it } + fadeIn(Motion.Normal)
            PanelPlacement.Bottom -> slideInVertically { it } + fadeIn(Motion.Normal)
        }
        val exit = when (placement) {
            PanelPlacement.End -> slideOutHorizontally { it } + fadeOut(Motion.Normal)
            PanelPlacement.Start -> slideOutHorizontally { -it } + fadeOut(Motion.Normal)
            PanelPlacement.Bottom -> slideOutVertically { it } + fadeOut(Motion.Normal)
        }
        val align = when (placement) {
            PanelPlacement.End -> Alignment.CenterEnd
            PanelPlacement.Start -> Alignment.CenterStart
            PanelPlacement.Bottom -> Alignment.BottomCenter
        }

        AnimatedVisibility(
            visible = visible,
            enter = enter,
            exit = exit,
            modifier = Modifier.align(align),
        ) {
            val shape = if (placement == PanelPlacement.Bottom) {
                RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
            } else {
                RoundedCornerShape(0.dp)
            }
            Column(
                Modifier
                    .then(
                        if (placement == PanelPlacement.Bottom) {
                            Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(heightFraction)
                        } else {
                            Modifier
                                .fillMaxHeight()
                                .width(PANEL_WIDTH)
                        }
                    )
                    .background(containerColor, shape)
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                content = content,
            )
        }
    }
}

// ------------------------------------------------------------------
// 字幕面板
// ------------------------------------------------------------------

/**
 * 字幕卡片。
 *
 * 主 / 副两条字幕各有一个「关闭 / 打开」开关：关掉时下面的列表**向上折叠**收起来
 * （`shrinkVertically(shrinkTowards = Top)`），再点「打开」从上面展开 ——
 * 列表常驻会占掉半张卡片，而绝大多数时候用户只想调样式。
 *
 * 列表里不再有「文件自带字幕」「同目录字幕」这种分组标题：这两类条目本身长得就不一样
 * （内嵌的带对勾、自己加载的带删除），多两行小字只会把卡片撑长。
 * 顺序固定：内嵌轨道 → 同目录字幕 → 自行加载的字幕 → 从文件加载字幕…。
 *
 * **只有自行加载的那几条带删除**（删记录 + 删 filesDir 里的副本）。
 * 同目录字幕是每次进片现扫的磁盘文件，播放器替用户删是不可逆的；
 * 真想让它消失，在它旁边再放一条自己选的字幕就是（列表里自己选的排在同目录之后）。
 */
@Composable
internal fun SubtitlePanel(
    visible: Boolean,
    placement: PanelPlacement,
    heightFraction: Float,
    /** 文件自带（内嵌）字幕轨。 */
    embeddedTracks: List<TrackOption>,
    /** 当前选中的内嵌轨道 label；null = 现在挂的不是内嵌轨道。 */
    embeddedLabel: String?,
    /** 主字幕是否开启（false = 列表折叠，按钮显示「打开字幕」）。 */
    subtitleOpen: Boolean,
    /** 当前挂的是内嵌轨道（用于字幕时间提示的文案）。 */
    subtitleEmbedded: Boolean,
    candidates: List<SubtitleCandidate>,
    /** 当前挂着的同目录字幕文件名。 */
    activeSubtitle: String?,
    /** 用户自己加载过的主字幕。 */
    customSubtitles: List<ExtraSubtitle>,
    /** 正在播的那条自行加载字幕的路径。 */
    activeCustomPath: String?,
    /** 副字幕是否开启。 */
    secondaryOpen: Boolean,
    secondaryLabel: String?,
    /** 正在播的副字幕路径（自行加载的那几条靠它高亮）。 */
    secondaryPath: String?,
    secondaryCustom: List<ExtraSubtitle>,
    hasFileAccess: Boolean,
    scale: State<Float>,
    bottom: State<Float>,
    offset: Float,
    /** 字幕外观（颜色 / 描边 / 底衬），三项都即时生效。 */
    color: Int,
    outline: Float,
    background: Float,
    /** 自解析时间轴的条数；0 表示当前字幕不支持时差（内嵌轨道 / 解析失败） */
    timelineEntries: Int,
    dragging: SubtitleField?,
    onDragChange: (SubtitleField?) -> Unit,
    onScaleChange: (Float) -> Unit,
    onBottomChange: (Float) -> Unit,
    onOffsetChange: (Float) -> Unit,
    onOffsetReset: () -> Unit,
    onColorChange: (Int) -> Unit,
    onOutlineChange: (Float) -> Unit,
    onBackgroundChange: (Float) -> Unit,
    onToggleSubtitle: (Boolean) -> Unit,
    onSelectEmbedded: (TrackOption) -> Unit,
    onPickCandidate: (SubtitleCandidate) -> Unit,
    onPickCustom: (ExtraSubtitle) -> Unit,
    onDeleteCustom: (ExtraSubtitle) -> Unit,
    onPickFile: () -> Unit,
    onToggleSecondary: (Boolean) -> Unit,
    onPickSecondary: (SubtitleCandidate) -> Unit,
    onPickSecondaryCustom: (ExtraSubtitle) -> Unit,
    onDeleteSecondaryCustom: (ExtraSubtitle) -> Unit,
    onPickSecondaryFile: () -> Unit,
    onRequestFileAccess: () -> Unit,
    onDismiss: () -> Unit,
) {
    // 拖动字号/位置滑杆时，面板背景与其它内容一起淡出，只留正在拖的那根滑杆 ——
    // 否则卡片会挡住字幕，看不到实时效果
    val dimmed = dragging != null
    val fadeSpec = Motion.Fast
    val bgAlpha by animateFloatAsState(if (dimmed) 0f else 1f, fadeSpec, label = "subBg")
    val otherAlpha by animateFloatAsState(if (dimmed) 0f else 1f, fadeSpec, label = "subOther")
    /*
     * 列表展开状态放在面板自己手里，而不是直接由"有没有字幕"推导出来。
     *
     * 两个原因：① 这部片根本没有可挂的字幕时，用户仍需展开列表去选目录里的文件；
     * ② 点「打开字幕」时如果一条都还原不了，按钮不该弹回去显示"打开字幕"。
     * 每次卡片重新打开时同步成真实状态（上次存的是关闭就保持折叠）。
     */
    var primaryExpanded by remember { mutableStateOf(subtitleOpen) }
    var secondaryExpanded by remember { mutableStateOf(secondaryOpen) }
    LaunchedEffect(visible) {
        if (visible) {
            primaryExpanded = subtitleOpen
            secondaryExpanded = secondaryOpen
        }
    }

    val sizeAlpha by animateFloatAsState(
        if (dragging == null || dragging == SubtitleField.SIZE) 1f else 0f,
        fadeSpec,
        label = "subSize",
    )
    val posAlpha by animateFloatAsState(
        if (dragging == null || dragging == SubtitleField.POSITION) 1f else 0f,
        fadeSpec,
        label = "subPos",
    )

    PlayerPanel(
        visible = visible,
        placement = placement,
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f * bgAlpha),
        onDismiss = onDismiss,
        scrimAlpha = bgAlpha,
        heightFraction = heightFraction,
    ) {
        Column(Modifier.alpha(otherAlpha)) {
            PanelHeader(title = tr("字幕"), onDismiss = onDismiss)
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            // ---------- 主字幕 ----------
            Column(Modifier.alpha(otherAlpha)) {
                PanelRow(
                    title = if (primaryExpanded) tr("关闭字幕") else tr("打开字幕"),
                    // 这是动作行，不是选项：挂个对勾反而像"当前就是关闭状态"
                    selected = false,
                    onClick = {
                        val next = !primaryExpanded
                        primaryExpanded = next
                        onToggleSubtitle(next)
                    },
                )

                CollapsibleList(expanded = primaryExpanded) {
                    // 内嵌轨道：只能选一条，且没有"删除"（删不掉文件里的东西）
                    if (embeddedTracks.isEmpty()) {
                        PanelHint(tr("这个文件没有自带字幕"))
                    } else {
                        embeddedTracks.forEach { option ->
                            PanelRow(
                                title = option.label,
                                selected = embeddedLabel != null && option.label == embeddedLabel,
                                onClick = { onSelectEmbedded(option) },
                            )
                        }
                    }

                    // 内嵌与外挂两类条目之间加一道细线，替代原来的分组标题
                    if (embeddedTracks.isNotEmpty() &&
                        (customSubtitles.isNotEmpty() || candidates.isNotEmpty())
                    ) {
                        PanelDivider()
                    }

                    // 外挂板块：同目录现扫的在上（没有删除），自己加载的在下（可删）。
                    // 刚选进来的那一条就出现在这里，紧挨着同目录那几条
                    candidates.forEach { candidate ->
                        PanelRow(
                            title = candidate.label,
                            selected = candidate.label == activeSubtitle,
                            onClick = { onPickCandidate(candidate) },
                        )
                    }
                    customSubtitles.forEach { entry ->
                        DeletableRow(
                            title = entry.label,
                            selected = entry.path == activeCustomPath,
                            deleteDescription = tr("删除字幕 %s").format(entry.label),
                            onClick = { onPickCustom(entry) },
                            onDelete = { onDeleteCustom(entry) },
                        )
                    }

                    if (candidates.isEmpty()) {
                        PanelHint(
                            if (hasFileAccess) tr("同目录没有与视频同名的字幕")
                            else tr("需要「所有文件访问」权限才能读取同目录字幕")
                        )
                        if (!hasFileAccess) {
                            TextButton(onClick = onRequestFileAccess) { Text(tr("去授权")) }
                        }
                    }

                    TextButton(
                        onClick = onPickFile,
                        modifier = Modifier.padding(vertical = 2.dp),
                    ) {
                        Text(tr("从文件加载字幕…"))
                    }
                }
            }

            // 这两条线不在上面的 alpha 容器里，得自己跟着淡出，
            // 否则拖滑杆时卡片没了、线还在
            PanelDivider(Modifier.alpha(otherAlpha))

            // ---------- 副字幕（双语） ----------
            Column(Modifier.alpha(otherAlpha)) {
                PanelRow(
                    title = if (secondaryExpanded) tr("关闭副字幕") else tr("打开副字幕"),
                    selected = false,
                    onClick = {
                        val next = !secondaryExpanded
                        secondaryExpanded = next
                        onToggleSecondary(next)
                    },
                )

                // 内嵌轨道同一时刻只能挂一条，副字幕本来就没有"自带字幕"可选 ——
                // 所以这一栏直接列外挂文件，不再摆一个只有提示的空版块
                CollapsibleList(expanded = secondaryExpanded) {
                    candidates.forEach { candidate ->
                        PanelRow(
                            title = candidate.label,
                            selected = candidate.label == secondaryLabel,
                            onClick = { onPickSecondary(candidate) },
                        )
                    }

                    secondaryCustom.forEach { entry ->
                        DeletableRow(
                            title = entry.label,
                            selected = entry.path == secondaryPath,
                            deleteDescription = tr("删除副字幕 %s").format(entry.label),
                            onClick = { onPickSecondaryCustom(entry) },
                            onDelete = { onDeleteSecondaryCustom(entry) },
                        )
                    }

                    if (candidates.isEmpty()) {
                        PanelHint(
                            if (hasFileAccess) tr("同目录没有与视频同名的字幕")
                            else tr("需要「所有文件访问」权限才能读取同目录字幕")
                        )
                        if (!hasFileAccess) {
                            TextButton(onClick = onRequestFileAccess) { Text(tr("去授权")) }
                        }
                    }

                    TextButton(
                        onClick = onPickSecondaryFile,
                        modifier = Modifier.padding(vertical = 2.dp),
                    ) {
                        Text(tr("从文件加载字幕…"))
                    }
                }
            }

            PanelDivider(Modifier.alpha(otherAlpha))

            // ---------- 字幕样式（放在面板最底部） ----------
            PanelSectionTitle(tr("字幕样式"), Modifier.alpha(otherAlpha))
            // 标题行和下面的「字号」行之间留出呼吸感，否则两行小字挤在一起像同一段
            Spacer(Modifier.height(10.dp))

            BoxWithConstraints(Modifier.fillMaxWidth()) {
                // 滑杆长度 = 面板内容区宽度的 3/4（横屏、竖屏都按各自卡片的实际宽度算）
                val trackWidth = maxWidth * 0.75f
                val scaleValue = scale.value
                val bottomValue = bottom.value
                // 滑杆上是百分比，内部存的是倍率；两者线性对应，滑动时字号等比变化
                val scalePercent = scaleFactorToPercent(scaleValue)

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    HorizontalSliderGroup(
                        label = tr("字号"),
                        valueText = "${scalePercent.roundToInt()}%",
                        value = scalePercent,
                        range = SUBTITLE_SCALE_PERCENT_MIN..SUBTITLE_SCALE_PERCENT_MAX,
                        trackWidth = trackWidth,
                        onValueChange = {
                            onDragChange(SubtitleField.SIZE)
                            onScaleChange(scalePercentToFactor(it))
                        },
                        onValueChangeFinished = { onDragChange(null) },
                        modifier = Modifier.alpha(sizeAlpha),
                    )
                    HorizontalSliderGroup(
                        label = tr("位置"),
                        valueText = if (bottomValue <= 0.005f) tr("最低")
                        else "${(bottomValue * 100).roundToInt()}%",
                        value = bottomValue,
                        range = 0f..0.45f,
                        trackWidth = trackWidth,
                        onValueChange = {
                            onDragChange(SubtitleField.POSITION)
                            onBottomChange(it)
                        },
                        onValueChangeFinished = { onDragChange(null) },
                        modifier = Modifier.alpha(posAlpha),
                    )
                }
            }

            // 位置滑杆和下面三排颜色/描边/底衬之间留空，否则点选项时手指容易擦到滑杆
            Spacer(Modifier.height(22.dp))

            // ---------- 颜色 / 描边 / 底衬 ----------
            // 三项都写在面板最底部、紧跟字号位置：HDR 亮画面看不清字幕时，
            // 最有效的手段就在这里（加描边、开底衬、把纯白换成暖白）。
            Column(Modifier.alpha(otherAlpha)) {
                ChoiceRow(
                    title = tr("颜色"),
                    labels = SUBTITLE_COLOR_PRESETS.map { tr(it.first) },
                    selectedIndex = nearestColorIndex(color),
                    onSelect = { onColorChange(SUBTITLE_COLOR_PRESETS[it].second) },
                    swatches = SUBTITLE_COLOR_PRESETS.map { Color(it.second) },
                )
                ChoiceRow(
                    title = tr("描边"),
                    labels = SUBTITLE_OUTLINE_PRESETS.map { tr(it.first) },
                    selectedIndex = nearestIndex(SUBTITLE_OUTLINE_PRESETS.map { it.second }, outline),
                    onSelect = { onOutlineChange(SUBTITLE_OUTLINE_PRESETS[it].second) },
                )
                ChoiceRow(
                    title = tr("底衬"),
                    labels = SUBTITLE_BACKGROUND_PRESETS.map { tr(it.first) },
                    selectedIndex = nearestIndex(SUBTITLE_BACKGROUND_PRESETS.map { it.second }, background),
                    onSelect = { onBackgroundChange(SUBTITLE_BACKGROUND_PRESETS[it].second) },
                )
                // 底衬那一排和下面的「字幕时间」之间留出明显空隙：
                // 这两块一个是"调外观"、一个是"调时间"，挤在一起会连成一整团
                Spacer(Modifier.height(16.dp))
            }

            // ---------- 字幕时间调整（正 = 提前，负 = 延后） ----------
            Column(Modifier.alpha(otherAlpha)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PanelSectionTitle(tr("字幕时间"), Modifier.weight(1f))
                    // 归零：偏移是"累计值"，调多了不用一步步退回去
                    TextButton(
                        onClick = onOffsetReset,
                        enabled = offset != 0f,
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.height(30.dp),
                    ) {
                        Text(tr("重置"), fontSize = 12.sp)
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StepButton(
                        icon = Icons.Rounded.Remove,
                        description = tr("字幕延后 0.1 秒"),
                        onClick = { onOffsetChange(snapOffset(offset - 0.1f)) },
                    )
                    Text(
                        formatOffset(offset),
                        color = if (offset == 0f) Color.White.copy(alpha = 0.72f)
                        else MaterialTheme.colorScheme.primary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(88.dp),
                    )
                    StepButton(
                        icon = Icons.Rounded.Add,
                        description = tr("字幕提前 0.1 秒"),
                        onClick = { onOffsetChange(snapOffset(offset + 0.1f)) },
                    )
                }
                /*
                 * 时间调整只对外挂字幕生效，所以这里的文案要分清四种情况 ——
                 * 早先只有"已识别 N 条"和"未加载时间轴"两种，于是"没挂字幕"也被说成
                 * "未加载时间轴"，用户看不出是自己没选字幕还是字幕格式不支持。
                 */
                Text(
                    when {
                        !subtitleOpen -> tr("＋ 提前 / － 延后 · 当前未加载字幕")
                        subtitleEmbedded -> tr("＋ 提前 / － 延后 · 内嵌字幕不支持时间调整")
                        timelineEntries > 0 -> tr("＋ 提前 / － 延后 · 已识别 %d 条字幕").format(timelineEntries)
                        else -> tr("＋ 提前 / － 延后 · 这条字幕未能识别时间轴")
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 10.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                )
                Spacer(Modifier.height(4.dp))
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

/**
 * 可折叠块：展开时从**上边**往下长，收起时往上收（`shrinkTowards = Top`）。
 *
 * 用 `expandVertically` 而不是 `AnimatedVisibility + if`：后者是"啪"地出现，
 * 而这个列表动辄十几行，直接跳会让人找不到刚才那一行。
 */
@Composable
private fun CollapsibleList(expanded: Boolean, content: @Composable ColumnScope.() -> Unit) {
    AnimatedVisibility(
        visible = expanded,
        enter = expandVertically(Motion.NormalSize, expandFrom = Alignment.Top) + fadeIn(Motion.Normal),
        exit = shrinkVertically(Motion.NormalSize, shrinkTowards = Alignment.Top) + fadeOut(Motion.Fast),
    ) {
        Column(content = content)
    }
}

/** 一条可删除的字幕：左边点选，右边一个删除图标。 */
@Composable
private fun DeletableRow(
    title: String,
    selected: Boolean,
    deleteDescription: String,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(start = 4.dp, end = 0.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface,
            fontSize = 14.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 9.dp),
        )
        // 图标而不是"删除"两个字：一格固定 30dp 的点击区，长文件名不会被挤成两行。
        // 用主题红（跟播放进度条同一个色），不用 error —— 后者是 Material 的浅粉红，
        // 整屏就它一个颜色不一样会显得很脏
        IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
            Icon(
                Icons.Rounded.DeleteOutline,
                contentDescription = deleteDescription,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

/** 0.1 秒一步，顺手把浮点误差抹平（别让界面出现 +0.30000004）。 */
private fun snapOffset(value: Float): Float =
    ((value * 10).roundToInt() / 10f).coerceIn(-30f, 30f)

/** 老数据里的颜色可能不在预设里（将来改预设时），退到第一项而不是空高亮。 */
private fun nearestColorIndex(color: Int): Int =
    SUBTITLE_COLOR_PRESETS.indexOfFirst { it.second == color }.coerceAtLeast(0)

/** 浮点档位按"最接近的预设"高亮。 */
private fun nearestIndex(values: List<Float>, value: Float): Int {
    var best = 0
    var bestDiff = Float.MAX_VALUE
    values.forEachIndexed { index, candidate ->
        val diff = abs(candidate - value)
        if (diff < bestDiff) {
            bestDiff = diff
            best = index
        }
    }
    return best
}

/**
 * 一行「档位选择」：左边标签，右边四个等宽胶囊，**横向铺满整排**。
 *
 * 三行（颜色 / 描边 / 底衬）必须长得一模一样 —— 早先颜色那行带色点所以宽一点，
 * 另外两行是"内容多宽就多宽"，视觉上像两套控件。现在统一 `weight(1f)`，
 * 无论里面有没有色点，四个框的尺寸与间距都完全一致。
 */
@Composable
private fun ChoiceRow(
    title: String,
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    swatches: List<Color>? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            color = Color.White.copy(alpha = 0.72f),
            fontSize = 11.sp,
            modifier = Modifier.width(30.dp),
        )
        Row(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            labels.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                Row(
                    Modifier
                        .weight(1f)
                        .height(30.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
                            else Color.White.copy(alpha = 0.06f)
                        )
                        .border(
                            width = 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else Color.White.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(50),
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onSelect(index) },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    swatches?.getOrNull(index)?.let {
                        Box(
                            Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(it)
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        label,
                        color = if (selected) MaterialTheme.colorScheme.primary
                        else Color.White.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** +0.1 → "+0.1 秒"；0 不带正号，避免误以为存在偏移。 */
private fun formatOffset(offset: Float): String =
    if (offset == 0f) I18n.t("0.0 秒") else String.format(Locale.US, I18n.t("%+.1f 秒"), offset)

@Composable
private fun StepButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(38.dp)
            .clip(CircleShape)
            .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = Color.White,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * 横排滑杆：标签 + 当前值在上，滑动条在下，整体宽度锁定为 trackWidth。
 */
@Composable
private fun HorizontalSliderGroup(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    trackWidth: Dp,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.width(trackWidth),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, color = Color.White.copy(alpha = 0.72f), fontSize = 11.sp)
            Spacer(Modifier.weight(1f))
            Text(
                valueText,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            onValueChangeFinished = onValueChangeFinished,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = Color.White.copy(alpha = 0.24f),
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// ------------------------------------------------------------------
// 选集
// ------------------------------------------------------------------

/** 选集网格每排几集：**固定 6 个**，与主页分类视图保持一致。 */
private const val EPISODES_PER_ROW = 6

/**
 * 选集卡片。
 *
 * 剧集按季分组，集号用 `01 / 02 / 03` 的定长格式排成每排 6 个的网格 ——
 * 文件名太长，一行一条既占地方又难扫。文件名里没有季信息的（`第3集`、`EP03`）
 * 归到不显示季标题的那一组。
 *
 * 只有一个文件时按电影处理：只显示片名，不摆一个孤零零的「01」。
 */
@Composable
internal fun EpisodePanel(
    visible: Boolean,
    placement: PanelPlacement,
    heightFraction: Float,
    episodes: List<Episode>,
    currentUri: String,
    loading: Boolean,
    onSelect: (Episode) -> Unit,
    onDismiss: () -> Unit,
) {
    PlayerPanel(
        visible = visible,
        placement = placement,
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        onDismiss = onDismiss,
        heightFraction = heightFraction,
    ) {
        PanelHeader(title = tr("选集"), onDismiss = onDismiss)

        BoxWithConstraints(Modifier.weight(1f)) {
            // 内容比卡片矮时上下居中、比卡片高时从顶部开始滚动 ——
            // heightIn(min = 视口高度) 就是干这个的（纯 Arrangement.Center 在 scroll 里无效）
            val viewport = maxHeight
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = viewport),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.Start,
            ) {
                when {
                    loading -> PanelHint(tr("正在扫描同目录…"))
                    episodes.isEmpty() -> PanelHint(
                        tr("没能从媒体库找到所在目录（从「打开文件」进入的视频不支持选集）")
                    )
                    // 单个文件 = 电影；一个集号都认不出来（同目录堆了一堆电影）也按电影处理 ——
                    // 那种情况摆一排「··」的空格子毫无意义
                    episodes.size == 1 || episodes.none { it.number != null } -> {
                        episodes.forEach { item ->
                            TitleRow(
                                title = item.item.title,
                                playing = item.item.uri.toString() == currentUri,
                                onClick = { onSelect(item) },
                            )
                        }
                    }
                    else -> {
                        val groups = episodes
                            .groupBy { it.season }
                            .toList()
                            .sortedBy { it.first ?: Int.MAX_VALUE }
                        // 只有一季且没有季号时不显示季标题，纯剧集列表。
                        // 季号写成 `S01`（跟主页分类视图、发布命名一致），不是「第 01 季」
                        val showSeasonTitle = groups.size > 1 || groups.first().first != null
                        groups.forEach { (season, list) ->
                            if (showSeasonTitle) {
                                Text(
                                    if (season == null) tr("其他")
                                    else String.format(Locale.US, "S%02d", season),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(start = 2.dp, top = 8.dp, bottom = 4.dp),
                                )
                            }
                            list.chunked(EPISODES_PER_ROW).forEach { row ->
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 3.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    row.forEach { episode ->
                                        EpisodeChip(
                                            episode = episode,
                                            playing = episode.item.uri.toString() == currentUri,
                                            modifier = Modifier.weight(1f),
                                            onClick = { onSelect(episode) },
                                        )
                                    }
                                    // 补空位：最后一排不足 6 个时，前面的框不会被拉宽
                                    repeat(EPISODES_PER_ROW - row.size) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

/** 只有片名的一行（电影 / 认不出集号的目录）。 */
@Composable
private fun TitleRow(title: String, playing: Boolean, onClick: () -> Unit) {
    Text(
        title,
        color = if (playing) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurface,
        fontSize = FILENAME_SIZE,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
    )
}

/** 一个集号按钮：`01`、`02`…… 正在播的那一集用主题色描边 + 着色。 */
@Composable
private fun EpisodeChip(
    episode: Episode,
    playing: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            // 一排 6 个时单格变窄，高度略增才不至于点成一条细缝
            .height(42.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(
                if (playing) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                else Color.White.copy(alpha = 0.06f)
            )
            .border(
                width = 1.dp,
                color = if (playing) MaterialTheme.colorScheme.primary
                else Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(9.dp),
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            episode.episodeCode ?: "··",
            color = if (playing) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface,
            fontSize = 14.sp,
            fontWeight = if (playing) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

// ------------------------------------------------------------------
// 倍速 / 音轨
// ------------------------------------------------------------------

/**
 * 单列选项卡片（倍速 / 音轨）。
 *
 * 选项**靠左**、整体在卡片里**上下居中**；[dense] 时压缩行距（倍速 8 个选项，
 * 用正常行距会一路排到屏幕外，还得滑一下才看得全）。
 */
@Composable
internal fun OptionPanel(
    visible: Boolean,
    placement: PanelPlacement,
    heightFraction: Float,
    title: String,
    options: List<String>,
    selectedIndex: Int,
    dense: Boolean = false,
    /** 一条都没有时显示的说明文字（不渲染成可点的选项行）。 */
    emptyHint: String? = null,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    PlayerPanel(
        visible = visible,
        placement = placement,
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        onDismiss = onDismiss,
        heightFraction = heightFraction,
    ) {
        PanelHeader(title, onDismiss)
        BoxWithConstraints(Modifier.weight(1f)) {
            val viewport = maxHeight
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = viewport),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.Start,
            ) {
                if (options.isEmpty()) {
                    // 空列表不该画成一行"看起来能点"的占位 —— 点了没反应却把面板关了
                    if (emptyHint != null) PanelHint(emptyHint)
                } else {
                    options.forEachIndexed { index, label ->
                        PanelRow(label, index == selectedIndex, dense = dense) { onSelect(index) }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

// ------------------------------------------------------------------
// 媒体诊断
// ------------------------------------------------------------------

@Composable
internal fun DiagnosticsPanel(
    visible: Boolean,
    placement: PanelPlacement,
    sections: List<DiagSection>,
    onDismiss: () -> Unit,
) {
    PlayerPanel(
        visible = visible,
        placement = placement,
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        onDismiss = onDismiss,
    ) {
        PanelHeader(tr("媒体诊断"), onDismiss)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            sections.forEach { section ->
                Text(
                    section.title,
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 4.dp),
                )
                section.rows.forEach { row ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            row.label,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            modifier = Modifier.width(92.dp),
                        )
                        Text(
                            row.value,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 11.sp,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

// ------------------------------------------------------------------
// 面板内复用小组件
// ------------------------------------------------------------------

@Composable
private fun PanelHeader(
    title: String,
    onDismiss: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
        IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
            Icon(
                Icons.Rounded.Close,
                contentDescription = tr("关闭"),
                tint = Color.White.copy(alpha = 0.75f),
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

@Composable
private fun PanelSectionTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        title,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 11.sp,
        modifier = modifier.padding(start = 4.dp, top = 10.dp, bottom = 4.dp),
    )
}

@Composable
private fun PanelHint(text: String) {
    Text(
        text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 12.sp,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
    )
}

/**
 * 面板里的一条细分隔线。
 *
 * 必须能被调用方接管 [modifier]：拖动字幕字号 / 位置时，卡片背景和文字都会淡出，
 * 但这条线如果直接挂在滚动列下（不在淡出容器里），它会孤零零地留在屏幕上压在字幕上 ——
 * 用户看到的就是"卡片消失了，可还有一条横线飘在那儿"。
 */
@Composable
private fun PanelDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
        modifier = modifier.padding(vertical = 8.dp),
    )
}

@Composable
private fun PanelRow(
    title: String,
    selected: Boolean,
    dense: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = if (dense) 6.dp else 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface,
            fontSize = 14.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                Icons.Rounded.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
