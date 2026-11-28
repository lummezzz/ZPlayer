package com.allplayer.ui.player

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.widget.TextView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.allplayer.subtitle.SubtitleLine
import kotlin.math.roundToInt

/**
 * 字幕基础字号（占**基准短边**的比例），再乘用户倍率。
 *
 * 基准由调用方传入（屏幕真实短边，与方向无关），见 [SubtitleOverlay] 的 `baseSizePx`。
 */
internal const val SUBTITLE_BASE_SIZE = 0.05f

/**
 * 字号滑杆对外是百分比（10%–150%），内部仍是"倍率"。
 *
 * 两者**线性**映射到 0.4–1.6：150% 正好等于旧版的 1.6x，
 * 10% 比旧版下限 0.6x 更小，中间每 1% 的变化量完全一致（不会忽大忽小）。
 */
internal const val SUBTITLE_SCALE_PERCENT_MIN = 10f
internal const val SUBTITLE_SCALE_PERCENT_MAX = 150f
private const val SCALE_FACTOR_MIN = 0.4f
private const val SCALE_FACTOR_MAX = 1.6f

internal fun scalePercentToFactor(percent: Float): Float =
    SCALE_FACTOR_MIN + (percent.coerceIn(SUBTITLE_SCALE_PERCENT_MIN, SUBTITLE_SCALE_PERCENT_MAX) -
        SUBTITLE_SCALE_PERCENT_MIN) /
        (SUBTITLE_SCALE_PERCENT_MAX - SUBTITLE_SCALE_PERCENT_MIN) * (SCALE_FACTOR_MAX - SCALE_FACTOR_MIN)

internal fun scaleFactorToPercent(factor: Float): Float =
    SUBTITLE_SCALE_PERCENT_MIN + (factor.coerceIn(SCALE_FACTOR_MIN, SCALE_FACTOR_MAX) - SCALE_FACTOR_MIN) /
        (SCALE_FACTOR_MAX - SCALE_FACTOR_MIN) * (SUBTITLE_SCALE_PERCENT_MAX - SUBTITLE_SCALE_PERCENT_MIN)

/** 拖动滑块但当前没有字幕时的示例文本。 */
private const val PREVIEW_TEXT = "字幕预览效果 Subtitle Preview"

/** `\an8` 那类"在画面上方"的字幕离顶边的距离。 */
private val TOP_INSET = 28.dp

/**
 * 字幕外观。三项都能在字幕面板里调，且每部片子各记一份。
 *
 * 之所以强调"HDR 亮画面"：字幕是 SDR 纯白，播 HDR 时系统会压 SDR 白点，
 * 高光一处到上千尼特，白字就糊进背景了 —— 描边和底衬就是为这个准备的。
 */
internal data class SubtitleStyle(
    /** ARGB 文字颜色。 */
    val color: Int = 0xFFFFFFFF.toInt(),
    /** 描边强度，单位是"字号的比例"（0.11 ≈ 1/9 个字高）。0 = 无描边。 */
    val outline: Float = 0.11f,
    /** 底衬（半透明黑色圆角块）的不透明度，0 = 关闭。 */
    val background: Float = 0f,
) {
    fun shadowRadius(textSizePx: Float): Float =
        if (outline <= 0f) 0f else (textSizePx * outline).coerceIn(1.5f, 22f)
}

/** 面板里的预设项；存储只存“颜色值 / 比例”，不存下标，将来加档不破坏老数据。 */
internal val SUBTITLE_COLOR_PRESETS = listOf(
    "纯白" to 0xFFFFFFFF.toInt(),
    "暖白" to 0xFFFFF3E0.toInt(),
    "淡黄" to 0xFFFFE082.toInt(),
    "淡青" to 0xFFB2EBF2.toInt(),
)

/** 描边档位（字号比例）。默认 0.11 与旧版视觉最接近。 */
internal val SUBTITLE_OUTLINE_PRESETS = listOf(
    "无" to 0f,
    "细" to 0.055f,
    "标准" to 0.11f,
    "粗" to 0.17f,
)

/** 底衬档位（黑色不透明度）。 */
internal val SUBTITLE_BACKGROUND_PRESETS = listOf(
    "关" to 0f,
    "轻" to 0.25f,
    "中" to 0.4f,
    "重" to 0.55f,
)

/**
 * 自绘字幕层，不用 PlayerView 自带的 SubtitleView。
 *
 * 原因是 ASS/SSA 解析出的 Cue 自带 `textSize` 与 `line/position`，
 * SubtitleView 默认 `applyEmbeddedFontSizes = true`，会优先采用 cue 里的字号和定位，
 * 于是外部的 setFractionalTextSize / setBottomPaddingFraction 对 ASS 完全无效（对 SRT 有效）。
 * 这里直接把 cue 文本按我们自己的字号与位置绘制，两种格式表现一致。
 *
 * 字号按「基准短边」算，而不是按当前窗口的短边：横屏时窗口短边是**高度**、
 * 竖屏时是**宽度**，系统栏 / 刘海在两处吃掉的高度并不相同，同一倍率下
 * 竖屏算出来的字会比横屏大一圈。所以基准固定成**屏幕真实尺寸的短边**
 * （由调用方从 `DisplayMetrics` 取，与方向无关），横竖屏同倍率严格等大。
 *
 * 位置按屏幕高度的比例算，且完全独立于 PlayerView 的 FIT/ZOOM ——
 * 切换"画面大小"只影响视频，字幕纹丝不动。
 *
 * 排版分三种，正好对应 ASS 的三种写法：
 * - 没有 `\pos`：按「副字幕在上、主字幕在下」堆在底部（双语就是靠这个顺序）；
 * - `\an7/8/9`：堆在画面上方，给"屏幕上的字牌 / 注释"用；
 * - `\pos` / `\move`：按脚本坐标换算成比例后绝对定位，逐帧插值。
 *
 * 位置**不做任何下限钳制，也不额外留行距**：0% 就是屏幕底边。
 */
@Composable
internal fun SubtitleOverlay(
    primary: State<List<SubtitleLine>>,
    secondary: State<List<SubtitleLine>>,
    scale: State<Float>,
    /**
     * 字号基准（px）：**屏幕真实短边**，与当前方向无关。
     *
     * 传 0 表示"没算出来"，退回用当前窗口短边（只在极端场景下走到）。
     */
    baseSizePx: Float,
    bottomFraction: State<Float>,
    style: SubtitleStyle,
    previewEnabled: Boolean,
    /** 播放位置（毫秒，已含时差）。淡入淡出 / `\move` 按它逐帧算。 */
    nowMs: () -> Long,
    modifier: Modifier = Modifier,
) {
    val mainRaw = primary.value
    val secondRaw = secondary.value
    // 拖动样式滑杆时若当前没有字幕，补一行示例，保证能立刻看到效果
    val main = if (previewEnabled && mainRaw.isEmpty() && secondRaw.isEmpty()) {
        listOf(SubtitleLine(text = PREVIEW_TEXT))
    } else {
        mainRaw
    }
    if (main.isEmpty() && secondRaw.isEmpty()) return

    val latestNow = rememberUpdatedState(nowMs)
    // 有淡入淡出 / 移动时按帧刷新；没有就走 50ms 的字幕查表节奏，别白白唤醒 GPU
    val animated = remember(main, secondRaw) {
        main.any { it.isAnimated } || secondRaw.any { it.isAnimated }
    }
    var clock by remember { mutableLongStateOf(-1L) }
    LaunchedEffect(animated) {
        if (!animated) {
            clock = -1L
            return@LaunchedEffect
        }
        // 先同步一次：否则第一帧还拿着 -1（"静态 alpha"），会闪一下全白再淡入
        clock = latestNow.value()
        while (true) {
            withFrameNanos { }
            clock = latestNow.value()
        }
    }

    // 分类只做一次，别在绘制循环里反复 filter
    val mainFlow = main.filter { !it.isPositioned && !it.isTop }
    val secondFlow = secondRaw.filter { !it.isPositioned && !it.isTop }
    val mainTop = main.filter { it.isTop }
    val secondTop = secondRaw.filter { it.isTop }
    val positioned = main.filter { it.isPositioned } + secondRaw.filter { it.isPositioned }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val windowShortPx = minOf(constraints.maxWidth, constraints.maxHeight).toFloat()
        val heightPx = constraints.maxHeight.toFloat()
        val widthPx = constraints.maxWidth.toFloat()
        /*
         * 基准短边优先取调用方给的"屏幕真实短边"；只有窗口比它还小得多
         * （画中画、分屏、折叠屏半开）时才改用窗口短边 ——
         * 否则字会比窗口本身还大，一屏只放得下两三个字。
         */
        val basePx = if (baseSizePx > 0f && windowShortPx >= baseSizePx * 0.6f) {
            baseSizePx
        } else {
            windowShortPx
        }
        val textSizePx = basePx * SUBTITLE_BASE_SIZE * scale.value
        // 纯线性：0 → 底边贴屏幕；45% → 大致中线。调字号时刻意只改字号，
        // 底边位置只由这个比例决定，所以拖字号滑杆时底边不动。
        val bottomPadding = with(LocalDensity.current) {
            (heightPx * bottomFraction.value).toDp()
        }

        // ---------- 流式排版：底部 ----------
        if (mainFlow.isNotEmpty() || secondFlow.isNotEmpty()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(bottom = bottomPadding),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    // 副字幕在上、主字幕在下：这是"双语字幕"最常见的读法
                    secondFlow.forEach { SubtitleBlock(it, textSizePx, style, clock) }
                    mainFlow.forEach { SubtitleBlock(it, textSizePx, style, clock) }
                }
            }
        }

        // ---------- 流式排版：顶部（\an7/8/9） ----------
        if (mainTop.isNotEmpty() || secondTop.isNotEmpty()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(top = TOP_INSET),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    mainTop.forEach { SubtitleBlock(it, textSizePx, style, clock) }
                    secondTop.forEach { SubtitleBlock(it, textSizePx, style, clock) }
                }
            }
        }

        // ---------- 绝对定位（\pos / \move） ----------
        positioned.forEach { line ->
            PositionedBlock(
                line = line,
                textSizePx = textSizePx,
                style = style,
                clock = clock,
                widthPx = widthPx,
                heightPx = heightPx,
            )
        }
    }
}

/** 流式排版的一块字幕（可能多行文本，内部自己换行）。 */
@Composable
private fun SubtitleBlock(
    line: SubtitleLine,
    textSizePx: Float,
    style: SubtitleStyle,
    clock: Long,
) {
    SubtitleText(
        text = line.text,
        textSizePx = textSizePx,
        style = style,
        alpha = line.opacityAt(clock),
    )
}

/**
 * `\pos` / `\move` 的行：把脚本坐标换算成比例，再按 `\an` 决定锚点。
 *
 * 锚点换算：`\an` 是键盘布局（1 左下 … 5 居中 … 9 右上），
 * 所以 `x` 要减去"块宽的 0 / 一半 / 全部"，`y` 同理。
 * 块尺寸靠 `onSizeChanged` 拿（多一帧对齐，肉眼无感）。
 */
@Composable
private fun PositionedBlock(
    line: SubtitleLine,
    textSizePx: Float,
    style: SubtitleStyle,
    clock: Long,
    widthPx: Float,
    heightPx: Float,
) {
    val position = line.positionAt(clock) ?: return
    var size by remember(line.text) { mutableStateOf(IntSize.Zero) }
    val col = (line.anchor - 1) % 3
    val row = (line.anchor - 1) / 3
    val dx = position.first.coerceIn(0f, 1f) * widthPx - size.width * (col / 2f)
    val dy = position.second.coerceIn(0f, 1f) * heightPx - size.height * (row / 2f)

    SubtitleText(
        text = line.text,
        textSizePx = textSizePx,
        style = style,
        alpha = line.opacityAt(clock),
        modifier = Modifier
            .offset { IntOffset(dx.roundToInt(), dy.roundToInt()) }
            .onSizeChanged { size = it },
    )
}

/**
 * 一块字幕的实际绘制。用 TextView 而不是 Compose Text：
 * ExoPlayer 推来的 cue 可能是带 span（斜体、颜色）的 Spannable，Compose Text 会丢掉这些样式。
 */
@Composable
private fun SubtitleText(
    text: CharSequence,
    textSizePx: Float,
    style: SubtitleStyle,
    alpha: Float,
    modifier: Modifier = Modifier,
) {
    val padH = with(LocalDensity.current) { 10.dp.roundToPx() }
    AndroidView(
        factory = { ctx ->
            TextView(ctx).apply {
                setTextColor(style.color)
                gravity = Gravity.CENTER
                includeFontPadding = false
                setLineSpacing(0f, 1.18f)
                setPadding(padH, 0, padH, 0)
                // 底衬：一直挂着一个圆角矩形，关闭时只是把颜色设成全透明，
                // 避免每帧 alpha 变化时反复 new Drawable
                background = GradientDrawable().apply {
                    setColor(Color.TRANSPARENT)
                    cornerRadius = padH.toFloat()
                }
            }
        },
        update = { view ->
            val radius = style.shadowRadius(textSizePx)
            view.setTextSize(TypedValue.COMPLEX_UNIT_PX, textSizePx)
            view.setTextColor(style.color)
            // 开底衬时给上下留一点内边距，否则圆角会贴住字形；
            // 关底衬时上下必须留 0 —— 用户要求 0% 位置的字幕紧贴屏幕底边
            val padV = if (style.background > 0f) (textSizePx * 0.10f).roundToInt() else 0
            if (view.paddingTop != padV) view.setPadding(padH, padV, padH, padV)
            if (radius > 0f) {
                view.setShadowLayer(radius, 0f, radius * 0.28f, 0xE6000000.toInt())
            } else {
                view.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
            }
            view.alpha = alpha
            (view.background as? GradientDrawable)?.apply {
                val alpha255 = (style.background * 255f).roundToInt().coerceIn(0, 255)
                setColor(Color.argb(alpha255, 0, 0, 0))
                cornerRadius = textSizePx * 0.22f
            }
            if (view.text?.toString() != text.toString()) view.text = text
        },
        modifier = modifier,
    )
}
