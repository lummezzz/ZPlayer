package com.allplayer.data

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 「观看历史」的聚合规则（[historyRowsOf]）。
 *
 * 要点：**同一部剧只出一行，只到季号**。看过 `Mobland S01E01~E08` 和 `S02E01~E08`，
 * 面板里就是一行「Mobland　S01 S02」，而不是十六行。
 */
class HistoryTest {

    private fun titles(vararg pairs: Pair<String, Long>): List<Pair<String, Long>> = pairs.toList()

    @Test
    fun `同一部剧的两季合成一行`() {
        val rows = titles(
            "MobLand.S02E08.2160p.WEB-DL.mkv" to 900L,
            "MobLand.S02E01.2160p.WEB-DL.mkv" to 800L,
            "MobLand.S01E08.2160p.WEB-DL.mkv" to 500L,
            "MobLand.S01E01.2160p.WEB-DL.mkv" to 400L,
        )
        val history = historyRowsOf(rows)
        assertEquals(1, history.size)
        assertEquals("MobLand", history[0].title)
        assertEquals(listOf(1, 2), history[0].seasons)
        assertEquals(900L, history[0].lastWatchedAt)
    }

    @Test
    fun `认不出季的片子只有名字`() {
        // `第03集` 这种没写季：照样算这部剧，但行尾没有 S01 可写
        val history = historyRowsOf(titles("漫长的季节.第03集.mkv" to 10L))
        assertEquals(1, history.size)
        assertEquals("漫长的季节", history[0].title)
        assertEquals(emptyList<Int>(), history[0].seasons)
    }

    @Test
    fun `电影各占一行`() {
        val history = historyRowsOf(
            titles(
                "Dune.Part.Two.2024.2160p.mkv" to 20L,
                "Oppenheimer.2023.1080p.mkv" to 10L,
            )
        )
        assertEquals(2, history.size)
        // 最近的在前
        assertEquals("Dune Part Two", history[0].title)
        assertEquals("Oppenheimer", history[1].title)
    }

    @Test
    fun `季号去重并按季升序`() {
        val history = historyRowsOf(
            titles(
                "Show.S03E01.mkv" to 30L,
                "Show.S01E05.mkv" to 20L,
                "Show.S03E02.mkv" to 10L,
            )
        )
        assertEquals(listOf(1, 3), history.single().seasons)
    }

    @Test
    fun `不同剧不合并`() {
        val history = historyRowsOf(
            titles(
                "MobLand.S01E01.mkv" to 20L,
                "MobLand.S01E02.mkv" to 10L,
                "Slow.Horses.S01E01.mkv" to 5L,
            )
        )
        assertEquals(2, history.size)
        assertEquals(listOf("MobLand", "Slow Horses"), history.map { it.title })
    }

    @Test
    fun `没有记录时为空`() {
        assertEquals(emptyList<HistoryRow>(), historyRowsOf(emptyList()))
    }
}
