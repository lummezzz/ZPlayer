package com.allplayer.data

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 「继续观看」取舍规则的回归测试（[continueRows]）。
 *
 * 规则：看完（≥97% 或越过片尾）的条目，只有**后面还有一集**、且列表里**没有同名的剧**时
 * 才留着；否则不显示。目的是"看完 E05 退出后还能从列表点进 E06"，
 * 同时不让同一部剧在列表里占好几条。
 */
class ContinueWatchingTest {

    /** 半集：没看完。 */
    private fun half(uri: String, seriesKey: String, order: Long, max: Long) =
        RecentItem(uri, "$seriesKey.mkv", positionMs = 100, durationMs = 1_000, updatedAt = 0) to
            SeriesSlot(seriesKey, order, max)

    /** 看完（98%）。 */
    private fun done(uri: String, seriesKey: String, order: Long, max: Long) =
        RecentItem(uri, "$seriesKey.mkv", positionMs = 980, durationMs = 1_000, updatedAt = 0) to
            SeriesSlot(seriesKey, order, max)

    private fun run(vararg rows: Pair<RecentItem, SeriesSlot>): List<String> =
        continueRows(
            rows = rows.map { it.first },
            slots = rows.associate { it.first.uri to it.second },
            outros = emptyMap(),
        ).map { it.uri }

    @Test
    fun `看完但还有下一集时保留`() {
        // S01E05 看完，同剧还有 E06 → 留在列表里，当"往下看"的入口
        assertEquals(listOf("e05"), run(done("e05", "show", 5, 10)))
    }

    @Test
    fun `看完且是最后一集时不显示`() {
        assertEquals(emptyList<String>(), run(done("e10", "show", 10, 10)))
    }

    @Test
    fun `认不出集号的电影看完就不显示`() {
        // order = null：没有"下一集"这回事
        val row = RecentItem("movie", "Dune.mkv", 980, 1_000, 0) to SeriesSlot("dune", null, 0)
        assertEquals(emptyList<String>(), run(row))
    }

    @Test
    fun `同名的剧还有没看完的集时，看完的那条让位`() {
        // E06 看了一半（更近，排在前面），E05 已看完 → 只留 E06
        assertEquals(
            listOf("e06"),
            run(half("e06", "show", 6, 10), done("e05", "show", 5, 10)),
        )
    }

    @Test
    fun `同剧全看完时只留最近的一条`() {
        assertEquals(
            listOf("e07"),
            run(done("e07", "show", 7, 10), done("e06", "show", 6, 10)),
        )
    }

    @Test
    fun `没看完的照旧显示，互不同名时各占一行`() {
        assertEquals(
            listOf("a", "b"),
            run(half("a", "show-a", 3, 10), half("b", "show-b", 1, 2)),
        )
    }

    @Test
    fun `剧名认不出来的各算一组`() {
        // seriesKey 为空（`1.mkv` 这种）：不能因为都"没有剧名"就并成同一部剧
        val first = RecentItem("x", "1.mkv", 980, 1_000, 0) to SeriesSlot("", 1, 1)
        val second = RecentItem("y", "2.mkv", 500, 1_000, 0) to SeriesSlot("", 2, 2)
        assertEquals(listOf("y"), run(first, second))
    }

    @Test
    fun `越过片尾点也算看完`() {
        val row = RecentItem("e05", "show.mkv", 600, 1_000, 0) to SeriesSlot("show", 5, 6)
        // 片尾从 55% 开始，600ms 已经过了 → 按"看完 + 还有下一集"保留
        assertEquals(
            listOf("e05"),
            continueRows(listOf(row.first), mapOf("e05" to row.second), mapOf("e05" to 550L))
                .map { it.uri },
        )
    }
}
