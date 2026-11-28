package com.allplayer.subtitle

import androidx.media3.common.text.Cue

/**
 * 一行待绘制的字幕，比 [Cue] 多了"它自己长什么样"。
 *
 * 为什么要自己的模型：ExoPlayer 推过来的 [Cue] 只有文本，而 ASS 的
 * `\an` / `\pos` / `\move` / `\fad` 全是**逐条**的定位与透明度 ——
 * 不带着这些信息往下传，字幕层就只能把所有行堆在底部居中，
 * 特效字幕（片头标题、注释、屏幕上的字牌）会全部挤成一坨。
 *
 * 坐标统一换算成**屏幕比例**（0..1）：ASS 里的 PlayRes 是脚本坐标系，
 * 直接拿像素画到手机屏上会完全错位；换成比例后再乘实际画布尺寸，
 * 同一份字幕在横屏 / 竖屏 / 不同分辨率下位置关系保持一致。
 */
data class SubtitleLine(
    val text: CharSequence,
    /** cue 的起止时间：淡入淡出、`\move` 插值都要用。内嵌字幕拿不到，保持 0。 */
    val startMs: Long = 0L,
    val endMs: Long = 0L,
    /** `\fad` / `\fade` 的淡入、淡出时长（毫秒）。 */
    val fadeInMs: Int = 0,
    val fadeOutMs: Int = 0,
    /** `\alpha` / `\1a` 这类静态透明度，1 = 完全不透明。 */
    val alpha: Float = 1f,
    /** `\an` 键盘位置 1..9（7/8/9 在上方），默认 2 = 底部居中。 */
    val anchor: Int = 2,
    /** `\pos` / `\move` 的起点（屏幕比例）。null = 没有绝对定位，走流式排版。 */
    val x: Float? = null,
    val y: Float? = null,
    /** `\move` 的终点与时间窗（相对 cue 起点，毫秒）。 */
    val moveToX: Float? = null,
    val moveToY: Float? = null,
    val moveStartMs: Long = 0L,
    val moveEndMs: Long = 0L,
) {
    /** 需要在每一帧重算透明度或坐标（不能只按 50ms 的字幕查表节奏更新）。 */
    val isAnimated: Boolean
        get() = fadeInMs > 0 || fadeOutMs > 0 || alpha < 1f || moveToX != null

    /** 带 `\pos` 的行走绝对定位，不参与底部的堆叠排版。 */
    val isPositioned: Boolean
        get() = x != null && y != null

    /** 顶部对齐的注释类字幕（`\an7/8/9`），单独堆在画面上方。 */
    val isTop: Boolean
        get() = !isPositioned && anchor in 7..9

    /** 淡入淡出 + 静态 alpha 之后的实际不透明度；[nowMs] 传 -1 表示不做时间动画。 */
    fun opacityAt(nowMs: Long): Float {
        var a = alpha
        if (nowMs >= 0L && startMs < endMs) {
            if (fadeInMs > 0) {
                val elapsed = nowMs - startMs
                if (elapsed < fadeInMs) {
                    a *= (elapsed.toFloat() / fadeInMs).coerceIn(0f, 1f)
                }
            }
            if (fadeOutMs > 0) {
                val left = endMs - nowMs
                if (left < fadeOutMs) {
                    a *= (left.toFloat() / fadeOutMs).coerceIn(0f, 1f)
                }
            }
        }
        return a.coerceIn(0f, 1f)
    }

    /** `\move` 插值后的位置（屏幕比例）；没有绝对定位返回 null。 */
    fun positionAt(nowMs: Long): Pair<Float, Float>? {
        val x0 = x ?: return null
        val y0 = y ?: return null
        val x1 = moveToX ?: return x0 to y0
        val y1 = moveToY ?: return x0 to y0
        val span = (moveEndMs - moveStartMs).coerceAtLeast(1L)
        val elapsed = if (nowMs < 0L) 0L else nowMs - startMs - moveStartMs
        val t = (elapsed.toFloat() / span).coerceIn(0f, 1f)
        return (x0 + (x1 - x0) * t) to (y0 + (y1 - y0) * t)
    }
}

/** 内嵌轨道推过来的 cue：只有文本，没有定位/淡入淡出。 */
fun Cue.toSubtitleLine(): SubtitleLine? {
    val body = text?.takeIf { it.isNotEmpty() } ?: return null
    return SubtitleLine(text = body)
}

/**
 * ASS / SSA 的 override 标签解析。
 *
 * 只认跟"位置 / 透明度"有关的几类 —— 字体名、粗斜体、颜色这些交给我们自己的
 * 样式设置（用户要的是全局可调，而不是每条字幕各管各的）。标签一律从正文里剥掉，
 * 否则画面上会直接出现 `{n8}` 这种字符。
 */
internal object SubtitleTags {

    private val BLOCK = Regex("""\{[^{}]*}""")
    private val AN = Regex("""\\an(\d)""")
    private val POS = Regex(
        """\\pos\(\s*(-?[\d.]+)\s*,\s*(-?[\d.]+)\s*\)"""
    )
    private val MOVE = Regex(
        """\\move\(\s*(-?[\d.]+)\s*,\s*(-?[\d.]+)\s*,\s*(-?[\d.]+)\s*,\s*(-?[\d.]+)""" +
            """(?:\s*,\s*(-?[\d.]+)\s*,\s*(-?[\d.]+))?\s*\)"""
    )
    private val FAD = Regex("""\\fad\(\s*(\d+)\s*,\s*(\d+)\s*\)""")
    private val FADE = Regex(
        """\\fade\(\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)\s*\)"""
    )
    private val ALPHA = Regex("""\\(?:1a|alpha)&H([0-9A-Fa-f]{1,2})&""")

    /**
     * 解析一条字幕的正文与样式。
     *
     * @param playResX/playResY 脚本坐标系（`[Script Info]` 里的 PlayResX/Y），
     *   默认 384×288 —— ASS 的历史默认值。
     */
    fun parse(
        raw: String,
        playResX: Int,
        playResY: Int,
        startMs: Long,
        endMs: Long,
    ): SubtitleLine? {
        var anchor = 2
        var x: Float? = null
        var y: Float? = null
        var moveToX: Float? = null
        var moveToY: Float? = null
        var moveStart = 0L
        var moveEnd = (endMs - startMs).coerceAtLeast(0L)
        var fadeIn = 0
        var fadeOut = 0
        var alpha = 1f

        BLOCK.findAll(raw).forEach { block ->
            val body = block.value
            AN.find(body)?.let { anchor = it.groupValues[1].toInt() }
            POS.find(body)?.let {
                x = it.groupValues[1].toFloat() / playResX
                y = it.groupValues[2].toFloat() / playResY
            }
            MOVE.find(body)?.let {
                val g = it.groupValues
                x = g[1].toFloat() / playResX
                y = g[2].toFloat() / playResY
                moveToX = g[3].toFloat() / playResX
                moveToY = g[4].toFloat() / playResY
                if (g[5].isNotEmpty() && g[6].isNotEmpty()) {
                    moveStart = g[5].toLong()
                    moveEnd = g[6].toLong()
                }
            }
            FAD.find(body)?.let {
                fadeIn = it.groupValues[1].toInt()
                fadeOut = it.groupValues[2].toInt()
            }
            if (fadeIn == 0 && fadeOut == 0) {
                FADE.find(body)?.let {
                    val g = it.groupValues
                    // \fade(a1,a2,a3,t1,t2,t3,t4)：中间那段是不透明度 a2，
                    // 淡入到 t2、从 t3 开始淡出。这里换算成"淡入 fadeIn、淡出 fadeOut"。
                    alpha = 1f - g[2].toInt().coerceIn(0, 255) / 255f
                    fadeIn = g[5].toInt()
                    fadeOut = (g[7].toInt() - g[6].toInt()).coerceAtLeast(0)
                }
            }
            ALPHA.find(body)?.let {
                val v = it.groupValues[1].toIntOrNull(16) ?: 0
                alpha = 1f - v.coerceIn(0, 255) / 255f
            }
        }

        val text = BLOCK.replace(raw, "")
            .replace("\\N", "\n")
            .replace("\\n", "\n")
            .replace("\\h", " ")
            .trim()
        if (text.isEmpty()) return null

        return SubtitleLine(
            text = text,
            startMs = startMs,
            endMs = endMs,
            fadeInMs = fadeIn,
            fadeOutMs = fadeOut,
            alpha = alpha,
            anchor = anchor.coerceIn(1, 9),
            x = x,
            y = y,
            moveToX = moveToX,
            moveToY = moveToY,
            moveStartMs = moveStart,
            moveEndMs = moveEnd,
        )
    }

    /** 一行里全是标签、没有正文（`{\an8}`）时，它就是纯样式行，丢弃。 */
    fun hasText(raw: String): Boolean = BLOCK.replace(raw, "").isNotBlank()
}
