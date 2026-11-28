package com.allplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 预取顺序（[frameOrder]）。
 *
 * 顺序错了不会崩，只是"后面的剧情还没备好"，真机上极难发现 —— 所以单独测。
 * 约定：从当前播放位置往后取，取到片尾再回头补前面的格子。
 */
class FrameOrderTest {

    @Test
    fun `从头播放就顺序全取`() {
        assertEquals(listOf(0, 1, 2, 3), frameOrder(0L, 4))
    }

    @Test
    fun `中途播放先取后面再补开头`() {
        // 从第 2 格（60 秒）开始：先 2、3，再回头 0、1
        assertEquals(listOf(2, 3, 0, 1), frameOrder(60_000L, 4))
    }

    @Test
    fun `格内偏移落在同一格`() {
        // 89 秒仍属于第 2 格（60~90）
        assertEquals(listOf(2, 0, 1), frameOrder(89_999L, 3))
    }

    @Test
    fun `超出片长夹到最后一格`() {
        assertEquals(listOf(2, 0, 1), frameOrder(999_999L, 3))
    }

    @Test
    fun `没有格子时返回空`() {
        assertTrue(frameOrder(0L, 0).isEmpty())
    }

    @Test
    fun `每格恰好出现一次`() {
        val order = frameOrder(150_000L, 12)
        assertEquals(12, order.size)
        assertEquals((0 until 12).toSet(), order.toSet())
    }

    @Test
    fun `清理统计的合计等于四项之和`() {
        val stats = CleanupStats(
            databaseBytes = 1_000L,
            subtitleBytes = 2_000L,
            thumbnailBytes = 30_000L,
            frameBytes = 700_000L,
        )
        assertEquals(733_000L, stats.totalBytes)
    }
}
