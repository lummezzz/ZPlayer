package com.allplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 分类视图「默认选中哪一季」的回归测试。
 *
 * 规则一句话：**这部剧里 `updated` 最新的那一集属于哪一季，那一季就是默认季**
 * （看到 `S02E05` 之后重新打开 App / 切回分集模式，`S02` 要是红的）。
 * 边界集中在"没有记录""记录里的片已经不在列表里""同一秒看完两季"这几种。
 */
class LibraryIndexTest {

    /** 剧集条目：`uri` 只当 key，季号单独给。 */
    private fun entries(vararg season: Int): List<Pair<String, Int?>> =
        season.mapIndexed { index, s -> "content://video/${index + 1}" to s }

    private fun played(vararg pairs: Pair<Int, Long>): Map<String, Long> =
        pairs.associate { (index, at) -> "content://video/$index" to at }

    @Test
    fun `取最后观看的那一季`() {
        // 第 1 集（S01）、第 2 集（S01）、第 3 集（S02）：最后一次看的是第 3 集
        val episodes = entries(1, 1, 2)
        assertEquals(2, LibraryIndex.lastWatchedSeasonOf(episodes, played(3 to 900L, 1 to 100L)))
    }

    @Test
    fun `同季看过多集时仍取那一季`() {
        val episodes = entries(2, 2, 1)
        val at = played(2 to 300L, 1 to 500L, 3 to 100L)
        assertEquals(2, LibraryIndex.lastWatchedSeasonOf(episodes, at))
    }

    @Test
    fun `没有进度记录时交给调用方回落第一季`() {
        assertNull(LibraryIndex.lastWatchedSeasonOf(entries(1, 2), emptyMap()))
    }

    @Test
    fun `记录里的片都不在这一组时也返回 null`() {
        // 记录指向的是别部剧的 uri（片子被移走 / 记录被删之后常见）
        val episodes = entries(1, 2)
        val at = mapOf("content://video/999" to 500L)
        assertNull(LibraryIndex.lastWatchedSeasonOf(episodes, at))
    }

    @Test
    fun `认不出季号的集跳过，去找更早能确定的季`() {
        // 最后一次看的那集没有季号（`第05集`）—— 它给不出"第几季"，
        // 于是退回最近一次能确定的观看（第 1 集，S01）
        val episodes = listOf("content://video/1" to 1, "content://video/2" to null)
        assertEquals(1, LibraryIndex.lastWatchedSeasonOf(episodes, played(2 to 900L, 1 to 100L)))
    }
}
