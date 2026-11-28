package com.allplayer.ui.theme

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring as SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.ui.unit.IntSize

/**
 * 全 App 的动效参数。
 *
 * 以前每个文件自己写 `tween(180)` / `tween(220)`，同一个动作在不同页面时长还不一样，
 * 改一次手感要翻遍全项目。现在统一收在这里：
 *
 * - [FastMillis] 120ms —— **反馈类**（按下、淡出）：要快，慢了像卡
 * - [NormalMillis] 200ms —— **状态切换类**（展开、淡入）：Material 3 的默认节奏
 * - [SlowMillis] 320ms —— **大面积位移**（页面转场）：慢一点才看得出方向
 *
 * 弹性动效用 [Spring] 而不是 tween：tween 是匀速的，按下去和松手之间没有"力"的感觉；
 * spring 有阻尼，天然像物理，松手会回弹一下。
 */
object Motion {

    const val FastMillis = 120
    const val NormalMillis = 200
    const val SlowMillis = 320

    /** Material 3 的标准缓动曲线（快速起步、缓慢收尾）。 */
    val Ease: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    val Fast: FiniteAnimationSpec<Float> = tween(FastMillis, easing = Ease)
    val Normal: FiniteAnimationSpec<Float> = tween(NormalMillis, easing = Ease)
    val Slow: FiniteAnimationSpec<Float> = tween(SlowMillis, easing = Ease)

    /**
     * 尺寸类动画（`expandVertically` / `shrinkVertically`）的节奏。
     *
     * 这类动画的量纲是 [IntSize] 而不是 Float，所以要单独一份 —— 不能直接复用
     * [Normal]，泛型对不上。
     */
    val NormalSize: FiniteAnimationSpec<IntSize> = tween(NormalMillis, easing = Ease)

    /** 通用弹性：阻尼比 0.85 略有过冲，手感"软"。 */
    val Spring: FiniteAnimationSpec<Float> = spring(
        dampingRatio = 0.85f,
        stiffness = SpringSpec.StiffnessMedium,
    )

    /** 更"脆"的弹性：按下反馈用，几乎不过冲，视觉上不晃。 */
    val SpringSnappy: FiniteAnimationSpec<Float> = spring(
        dampingRatio = SpringSpec.DampingRatioNoBouncy,
        stiffness = SpringSpec.StiffnessMedium,
    )

    val FadeIn: EnterTransition = fadeIn(tween(NormalMillis, easing = Ease))
    val FadeOut: ExitTransition = fadeOut(tween(NormalMillis, easing = Ease))
    val ScaleIn: EnterTransition = scaleIn(tween(NormalMillis, easing = Ease), initialScale = 0.92f)
    val ScaleOut: ExitTransition = scaleOut(tween(NormalMillis, easing = Ease), targetScale = 0.92f)

    /** 元素出现：淡入 + 略微放大。 */
    val Enter: EnterTransition = FadeIn + ScaleIn

    /** 元素消失：淡出 + 略微缩小。 */
    val Exit: ExitTransition = FadeOut + ScaleOut
}
