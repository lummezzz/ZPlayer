package com.allplayer.ui.player

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

private enum class DragMode { None, Seek, Brightness, Volume }

/** 双击左侧/右侧边缘区域的宽度占比（各 1/5 屏宽）。 */
private const val DOUBLE_TAP_EDGE = 0.2f

/** 亮度/音量竖向手势只在屏幕上下各让出 1/8 后的中间 3/4 区域生效。 */
private const val VERTICAL_ZONE_START = 0.125f
private const val VERTICAL_ZONE_END = 0.875f

/**
 * 播放器手势层。刻意保持"零 UI"：只负责识别和回调，指示器由调用方画。
 *
 * 手势约定：
 * - 单击：显示/隐藏控制层
 * - 控制层**可见**时，单击正中央播放键的范围等同于点播放键（**立即响应，不等双击判定**）
 * - 控制层**收起**时，中央和别处一样只是普通区域：单击要等双击窗口过去才唤醒 UI，
 *   所以双击中央能正常播放/暂停，而不会被"第一下唤醒 + 第二下被吞"吃掉
 * - 双击左侧 1/5：后退 5 秒
 * - 双击中间 3/5：播放/暂停
 * - 双击右侧 1/5：前进 5 秒
 * - 单指按住不动（超过系统长按时长）：临时 3 倍速，抬手立刻恢复
 * - 横滑（整屏）：快进/快退（松手才真正 seek，拖动中只做预览）
 * - 左半屏竖滑：亮度；右半屏竖滑：音量（仅在中间 3/4 高度区域生效）
 *
 * 竖屏锁定 / 画中画时整层不接管事件。
 */
@Composable
fun PlaybackGestureLayer(
    locked: Boolean,
    enabled: Boolean,
    durationProvider: () -> Long,
    positionProvider: () -> Long,
    brightnessProvider: () -> Float,
    volumeProvider: () -> Float,
    /** 现在能不能"按住倍速"（只有正在播、且没播完时才允许）。 */
    canHoldBoostProvider: () -> Boolean,
    onHoldBoostStart: () -> Unit,
    onHoldBoostEnd: () -> Unit,
    onSingleTap: () -> Unit,
    onCenterButtonTap: () -> Unit,
    centerTapHalfSize: Dp,
    /**
     * 中央那 108dp 现在是不是"真的有一个播放键"。
     *
     * 控制层收起时它就是个普通区域：单击应该只唤醒 UI（要等双击窗口过去），
     * 而不是立刻 playback toggle —— 否则双击中央永远变成"第一下唤醒、第二下被吞"。
     */
    centerButtonActiveProvider: () -> Boolean,
    onDoubleTapLeft: () -> Unit,
    onDoubleTapCenter: () -> Unit,
    onDoubleTapRight: () -> Unit,
    onSeekPreview: (Long?) -> Unit,
    onSeekCommit: (Long) -> Unit,
    onBrightness: (Float) -> Unit,
    onVolume: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val active = !locked && enabled

    // 单击是延迟触发的，必须取最新回调，否则会调用到旧 lambda
    val currentSingleTap by rememberUpdatedState(onSingleTap)
    val currentCenterTap by rememberUpdatedState(onCenterButtonTap)
    val currentCenterActive by rememberUpdatedState(centerButtonActiveProvider)
    val currentDoubleTapLeft by rememberUpdatedState(onDoubleTapLeft)
    val currentDoubleTapCenter by rememberUpdatedState(onDoubleTapCenter)
    val currentDoubleTapRight by rememberUpdatedState(onDoubleTapRight)
    val currentCanBoost by rememberUpdatedState(canHoldBoostProvider)
    val currentBoostStart by rememberUpdatedState(onHoldBoostStart)
    val currentBoostEnd by rememberUpdatedState(onHoldBoostEnd)

    val tapScope = rememberCoroutineScope()
    val pendingTap = remember { JobSlot() }
    DisposableEffect(active) {
        onDispose {
            pendingTap.job?.cancel()
            pendingTap.job = null
        }
    }

    Box(
        modifier
            .pointerInput(active, centerTapHalfSize) {
                if (!active) return@pointerInput
                val halfPx = centerTapHalfSize.toPx()
                val slop = viewConfiguration.touchSlop
                val doubleTapTimeout = viewConfiguration.doubleTapTimeoutMillis
                val longPressTimeout = viewConfiguration.longPressTimeoutMillis
                var lastUpTime = 0L
                // 中央键已经即时响应过，双击窗口里的第二击直接吞掉，
                // 否则"点两下"会 toggle 两次回到原状态
                var suppressUntil = 0L

                // 不用 detectTapGestures：它一旦注册 onDoubleTap，
                // 每次 onTap 都要先等 doubleTapTimeout（约 300ms）确认没有第二击才回调，
                // 这就是"点播放键要等半秒"的根因。
                // 这里自己读事件：中央键抬手即响应，只有"非按钮区单击=显隐控制层"才做延迟判定。
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val width = size.width.toFloat()
                    val height = size.height.toFloat()
                    val hitCenter = width > 0f && height > 0f && halfPx > 0f &&
                        abs(down.position.x - width / 2f) <= halfPx &&
                        abs(down.position.y - height / 2f) <= halfPx
                    // 控制层收起时中央没有播放键可点，这一下就是普通单击
                    val centerActive = hitCenter && currentCenterActive()

                    // 长按倍速：手指按住不动时屏幕不会再产生任何事件，
                    // awaitPointerEvent 永远不会醒来 —— 所以计时必须交给一个并行协程。
                    // 任何位移 / 抬手 / 被拖动识别器接管都会在 finally 里取消它并恢复原速。
                    // 中央播放键的范围不参与：那里是"按一下暂停"，长按在那里倍速太反直觉
                    // （控制层收起时中央已不是按钮，就照常参与）
                    var holdJob: Job? = null
                    var boosting = false
                    if (!centerActive && currentCanBoost()) {
                        holdJob = tapScope.launch {
                            delay(longPressTimeout.toLong())
                            boosting = true
                            currentBoostStart()
                        }
                    }

                    // 只观察、不消费事件：一旦有位移或已被拖动识别器接管，就放弃这次点击
                    var upTime = 0L
                    var isTap = true
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            // 多指按下不触发"按住倍速"：那更像是缩放/误触
                            if (event.changes.size > 1) {
                                isTap = false
                                break
                            }
                            if (change == null) {
                                isTap = false
                                break
                            }
                            if (change.isConsumed) {
                                isTap = false
                                break
                            }
                            if ((change.position - down.position).getDistance() > slop) {
                                isTap = false
                                break
                            }
                            if (change.changedToUpIgnoreConsumed()) {
                                upTime = change.uptimeMillis
                                break
                            }
                        }
                    } finally {
                        holdJob?.cancel()
                        holdJob = null
                        if (boosting) {
                            boosting = false
                            currentBoostEnd()
                        }
                    }

                    if (!isTap || upTime == 0L) return@awaitEachGesture
                    // 长按（含没到 3 秒就松手的）不算点击：既不显隐控制层，也不进双击判定
                    if (upTime - down.uptimeMillis > longPressTimeout) return@awaitEachGesture
                    if (centerActive && upTime < suppressUntil) return@awaitEachGesture

                    val isDoubleTap = lastUpTime > 0L &&
                        down.uptimeMillis - lastUpTime <= doubleTapTimeout
                    if (isDoubleTap) {
                        pendingTap.job?.cancel()
                        pendingTap.job = null
                        lastUpTime = 0L
                        val xRatio = if (width > 0f) down.position.x / width else 0.5f
                        when {
                            xRatio < DOUBLE_TAP_EDGE -> currentDoubleTapLeft()
                            xRatio > 1f - DOUBLE_TAP_EDGE -> currentDoubleTapRight()
                            else -> currentDoubleTapCenter()
                        }
                        return@awaitEachGesture
                    }

                    if (centerActive) {
                        // 抬手立刻响应：图标和播放状态同一帧就变
                        lastUpTime = 0L
                        suppressUntil = upTime + doubleTapTimeout
                        currentCenterTap()
                    } else {
                        lastUpTime = upTime
                        pendingTap.job?.cancel()
                        pendingTap.job = tapScope.launch {
                            delay(doubleTapTimeout.toLong())
                            currentSingleTap()
                        }
                    }
                }
            }
            .pointerInput(active) {
                if (!active) return@pointerInput

                val slop = 10.dp.toPx()
                var mode = DragMode.None
                var startPos = 0L
                var startBrightness = 0f
                var startVolume = 0f
                var accX = 0f
                var accY = 0f
                var target = 0L
                var leftSide = true
                var verticalAllowed = true

                detectDragGestures(
                    onDragStart = { offset ->
                        startPos = positionProvider()
                        startBrightness = brightnessProvider()
                        startVolume = volumeProvider()
                        accX = 0f
                        accY = 0f
                        target = startPos
                        mode = DragMode.None
                        leftSide = offset.x < size.width / 2f
                        val ratio = if (size.height > 0) offset.y / size.height.toFloat() else 0.5f
                        verticalAllowed = ratio in VERTICAL_ZONE_START..VERTICAL_ZONE_END
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        accX += amount.x
                        accY += amount.y

                        if (mode == DragMode.None && (abs(accX) > slop || abs(accY) > slop)) {
                            mode = when {
                                // 横向滑动不受竖向区域限制
                                abs(accX) > abs(accY) -> DragMode.Seek
                                !verticalAllowed -> DragMode.None
                                leftSide -> DragMode.Brightness
                                else -> DragMode.Volume
                            }
                        }

                        when (mode) {
                            DragMode.Seek -> {
                                val dur = durationProvider()
                                if (dur > 0) {
                                    // 滑满全屏宽 = 全片 60%，比 VLC 的默认速度稍灵敏
                                    val delta = accX / size.width.toFloat() * dur * 0.6f
                                    target = (startPos + delta.toLong()).coerceIn(0L, dur)
                                    onSeekPreview(target)
                                }
                            }

                            DragMode.Brightness ->
                                onBrightness(
                                    (startBrightness - accY / size.height.toFloat() * 1.4f)
                                        .coerceIn(0.02f, 1f)
                                )

                            DragMode.Volume ->
                                onVolume(
                                    (startVolume - accY / size.height.toFloat() * 1.4f)
                                        .coerceIn(0f, 1f)
                                )

                            DragMode.None -> Unit
                        }
                    },
                    onDragEnd = {
                        if (mode == DragMode.Seek) {
                            onSeekPreview(null)
                            onSeekCommit(target)
                        }
                        mode = DragMode.None
                    },
                    onDragCancel = {
                        onSeekPreview(null)
                        mode = DragMode.None
                    },
                )
            }
    )
}

/** 存放"等待双击超时"的单击任务；用普通对象持引用，避免把 Job 塞进 Compose 状态引起重组。 */
private class JobSlot {
    var job: Job? = null
}
