package com.allplayer.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 拖动进度条时小窗的摆位规则（[scrubPreviewRect]）。
 *
 * 两条硬要求：
 * - **横屏**：悬浮在进度条上方，水平跟着拖动点走，拖到两端也不能跑出屏幕；
 * - **竖屏**：只许待在画面下方那块黑区里 —— 上不压画面、下不压按钮和进度条。
 *
 * 这里的数都是 px（下面的用例按 1 倍屏写的：小窗 168×94、边距 24）。
 */
class ScrubPreviewTest {

    private val margin = 24f
    private val clearance = 168f
    private val minBand = 40f

    private fun landscape(fraction: Float) = scrubPreviewRect(
        portrait = false,
        containerWidth = 1920,
        containerHeight = 1080,
        // 进度条横跨整屏：这样两端才会真的顶到边距
        sliderLeft = 0f,
        sliderWidth = 1920f,
        sliderTop = 1000f,
        fraction = fraction,
        videoAspect = 16f / 9f,
        fillScreen = true,
        bottomReserved = 1080f,
        widthPx = 168,
        heightPx = 94,
        marginPx = margin,
        clearancePx = clearance,
        minBandPx = minBand,
    )

    @Test
    fun `横屏居中跟随拖动点`() {
        val mid = landscape(0.5f)!!
        // 拖动点 = 960；小窗以它为中心
        assertEquals(960 - 84, mid.left)
        // 底边在进度条顶端上方 168px（正好让开按钮行）
        assertEquals(1000 - 94 - 168, mid.top)
    }

    @Test
    fun `横屏拖到两端不出屏`() {
        assertEquals(24, landscape(0f)!!.left)
        assertEquals(1920 - 168 - 24, landscape(1f)!!.left)
    }

    /** 竖屏 1080×2400，16:9 画面高 607.5、居中 → 下边缘 1503.75。 */
    private val videoBottom = (2400 + 1080f / (16f / 9f)) / 2

    private fun portrait(
        videoAspect: Float = 16f / 9f,
        fillScreen: Boolean = false,
        bottomReserved: Float = 2400f,
    ) = scrubPreviewRect(
        portrait = true,
        containerWidth = 1080,
        containerHeight = 2400,
        sliderLeft = 300f,
        sliderWidth = 500f,
        sliderTop = 2300f,
        fraction = 0.5f,
        videoAspect = videoAspect,
        fillScreen = fillScreen,
        bottomReserved = bottomReserved,
        widthPx = 168,
        heightPx = 94,
        marginPx = margin,
        clearancePx = clearance,
        minBandPx = minBand,
    )

    @Test
    fun `竖屏落在画面下方的黑区里`() {
        val box = portrait()!!
        assertTrue("不能压住画面", box.top >= videoBottom)
        assertTrue("不能压住进度条", box.top + box.height <= 2300)
        // 水平居中（四舍五入差 1px 无所谓）
        assertTrue(abs(box.left - (1080 - box.width) / 2) <= 1)
        assertEquals(94, box.height)
    }

    @Test
    fun `竖屏黑区不够就不显示`() {
        // 底部只留到 1500：画面下边缘已经 1503.75，退无可退
        assertNull(portrait(bottomReserved = 1500f))
    }

    @Test
    fun `竖屏铺满画面时无处可放`() {
        assertNull(portrait(fillScreen = true))
    }

    @Test
    fun `竖屏黑区窄时小窗等比缩小`() {
        // 黑区只有 80px 高（≥ minBand 40）：小窗压到 80，宽度按 16:9 跟着缩
        val box = portrait(bottomReserved = videoBottom + 80f + margin * 2)
        assertNotNull(box)
        assertEquals(80, box!!.height)
        assertEquals((80 * 16f / 9f).toInt(), box.width)
    }

    @Test
    fun `尺寸未知时不画`() {
        assertNull(
            scrubPreviewRect(
                portrait = false, containerWidth = 0, containerHeight = 0,
                sliderLeft = 0f, sliderWidth = 0f, sliderTop = 0f, fraction = 0f,
                videoAspect = 0f, fillScreen = false, bottomReserved = 0f,
                widthPx = 0, heightPx = 0, marginPx = 0f, clearancePx = 0f,
                minBandPx = 0f,
            )
        )
    }
}
