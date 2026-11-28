package com.allplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 片名解析的回归测试。
 *
 * 这里钉住的是主页上真正显示的那行字：**剧名 + 季数 + 集数 + 分集名**，
 * 以及分类视图靠它做的分组判断（剧名 key / 季号）。
 *
 * 这块逻辑全是正则 + 字符串切割，很容易被一次"顺手的小改"弄坏
 * （同一部剧被拆成好几组、集标题被当成剧名、弱数字被误认成集号……），
 * 所以每种命名写法都在这里留一条。
 */
class EpisodeIndexTest {

    // ------------------------------------------------------------------
    // 显示名
    // ------------------------------------------------------------------

    @Test
    fun `剧名加季集`() {
        assertEquals(
            "MobLand S01 E01",
            EpisodeIndex.displayName("MobLand.S01E01.2160p.AMZN.WEB-DL.DDP5.1.Atmos.H.265")
        )
        assertEquals(
            "MobLand S02 E03",
            EpisodeIndex.displayName("MobLand.S02E03.2160p.AMZN.WEB-DL")
        )
        assertEquals(
            "Stranger Things S01 E01",
            EpisodeIndex.displayName("Stranger.Things.S01E01")
        )
    }

    @Test
    fun `分集名跟在集号后面`() {
        assertEquals(
            "MobLand S01 E10 The Beast in Me",
            EpisodeIndex.displayName("MobLand.S01E10.The.Beast.in.Me.2160p.AMZN.WEB-DL")
        )
        assertEquals(
            "Show S01 E01 Episode Title",
            EpisodeIndex.displayName("Show.S01E01.Episode.Title.1080p.WEB-DL.x264-GROUP")
        )
        assertEquals(
            "Breaking Bad S01 E01 Pilot",
            EpisodeIndex.displayName("Breaking.Bad.S01E01.Pilot.2008.1080p.BluRay.x264-GROUP")
        )
        assertEquals(
            "三体 E01 毁灭的黑暗森林",
            EpisodeIndex.displayName("三体.第01集.毁灭的黑暗森林.2160p")
        )
        assertEquals(
            "Show E03 Title",
            EpisodeIndex.displayName("Show - 03 - Title")
        )
    }

    @Test
    fun `只有发布信息时没有分集名`() {
        assertEquals("Show S01 E01", EpisodeIndex.displayName("Show.S01E01.1080p.WEB-DL"))
        assertEquals("Show S01 E01", EpisodeIndex.displayName("Show.S01E01.1080p.WEB-DL.DDP5.1"))
        // WEB / DL 是软标记：集名到它们为止，后面的 DL 不能被当成集名
        assertEquals("Show S01 E01 Title", EpisodeIndex.displayName("Show.S01E01.Title.DL.1080p"))
    }

    @Test
    fun `中文集号`() {
        assertEquals("漫长的季节 E03", EpisodeIndex.displayName("漫长的季节.第03集.1080p"))
        assertEquals("漫长的季节 E12", EpisodeIndex.displayName("漫长的季节 第12集 1080P"))
        assertEquals("夜曲 E01 回忆的沙漏", EpisodeIndex.displayName("夜曲.第01集.回忆的沙漏.1080p"))
    }

    @Test
    fun `季号有三种写法`() {
        // 集号自带
        assertEquals("剧名 S01 E03", EpisodeIndex.displayName("剧名.S01.E03"))
        // 中文季
        assertEquals("剧名 S01 E03", EpisodeIndex.displayName("剧名.第一季.第03集"))
        assertEquals("剧名 S02 E03", EpisodeIndex.displayName("剧名.第二季.第03集"))
        assertEquals("剧名 S10 E01", EpisodeIndex.displayName("剧名.第十季.第01集"))
        // 英文季 / 单独的 S01
        assertEquals("Show S02 E03", EpisodeIndex.displayName("Show.Season.2.E03"))
        assertEquals("剧名 S01 E03", EpisodeIndex.displayName("剧名.S01.第03集"))
    }

    @Test
    fun `没有集号的普通影片`() {
        assertEquals("Dune Part 2", EpisodeIndex.displayName("Dune.Part.2.2024.2160p"))
        assertEquals("Interstellar", EpisodeIndex.displayName("Interstellar.2014.2160p"))
        assertEquals("流浪地球2", EpisodeIndex.displayName("流浪地球2.2023.1080p"))
        assertEquals("1917", EpisodeIndex.displayName("1917.2019.1080p.BluRay"))
        assertEquals("Movie", EpisodeIndex.displayName("Movie (2023)"))
        // 连字符是一个词的一部分，不能被拆开
        assertEquals("Spider-Man No Way Home", EpisodeIndex.displayName("Spider-Man.No.Way.Home.2021.2160p"))
    }

    @Test
    fun `发布组和尾部括号被剥掉`() {
        assertEquals("MobLand S01 E01", EpisodeIndex.displayName("[Group] MobLand S01E01 2160p"))
        assertEquals("Movie Title", EpisodeIndex.displayName("Movie.Title.2023.1080p"))
    }

    // ------------------------------------------------------------------
    // 分组用的解析结果
    // ------------------------------------------------------------------

    @Test
    fun `同一部剧归到同一个 key`() {
        val a = EpisodeIndex.analyze("MobLand.S01E01.2160p.AMZN.WEB-DL")
        val b = EpisodeIndex.analyze("MobLand.S01E10.The.Beast.in.Me.2160p")
        val c = EpisodeIndex.analyze("MobLand.S02E03.2160p")
        assertEquals(a.seriesKey, b.seriesKey)
        assertEquals(a.seriesKey, c.seriesKey)
    }

    @Test
    fun `剧名不含集标题`() {
        // 集标题不能混进剧名，否则同一部剧的每一集都会变成"不同的剧"
        val info = EpisodeIndex.analyze("MobLand.S01E10.The.Beast.in.Me.2160p")
        assertEquals("MobLand", info.displayTitle)
        assertEquals("The Beast in Me", info.episodeTitle)
    }

    @Test
    fun `季号落到 season 上`() {
        assertEquals(1, EpisodeIndex.analyze("MobLand.S01E03.2160p").season)
        assertEquals(2, EpisodeIndex.analyze("MobLand.S02E03.2160p").season)
        assertEquals(1, EpisodeIndex.analyze("剧名.第一季.第03集").season)
        assertEquals(2, EpisodeIndex.analyze("剧名.第二季.第03集").season)
        assertNull(EpisodeIndex.analyze("Dune.Part.2.2024.2160p").season)
    }

    @Test
    fun `弱数字不是集号`() {
        // `Dune.Part.2` 的 2 是片名的一部分，不能被认成集号
        val info = EpisodeIndex.analyze("Dune.Part.2.2024.2160p")
        assertEquals(false, info.strong)
        assertEquals("Dune Part 2", info.displayTitle)
    }

    @Test
    fun `集号是季内集号`() {
        assertEquals(3, EpisodeIndex.analyze("MobLand.S01E03.2160p").number)
        assertEquals(12, EpisodeIndex.analyze("漫长的季节 第12集 1080P").number)
        assertEquals(3, EpisodeIndex.analyze("Show - 03 - Title").number)
    }

    @Test
    fun `选集格子只写两位数字`() {
        // 选集格子排在「S01」季标题下面，集号不再带 E 前缀
        assertEquals("01", EpisodeIndex.episodeCodeOf(1))
        assertEquals("09", EpisodeIndex.episodeCodeOf(9))
        assertEquals("12", EpisodeIndex.episodeCodeOf(12))
        // 两位起步、不截断：长篇第 100 集照样显示 100
        assertEquals("100", EpisodeIndex.episodeCodeOf(100))
    }
}
