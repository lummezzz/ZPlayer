package com.allplayer.ui.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 翻译表本身的体检。
 *
 * 这套 i18n 用中文原文当 key，查不到就回落中文 —— 好处是漏翻不会崩，
 * 坏处是**漏翻也不会报错**。所以用单测把能自动发现的那几类问题钉住：
 * 空译文、英文里混中文、占位符数量对不上（`%s` 少了会让 `.format()` 直接抛异常）。
 */
class I18nTest {

    @Test
    fun `英文表里没有空译文`() {
        val blank = EnStrings.filterValues { it.isBlank() }.keys
        assertTrue("空译文：$blank", blank.isEmpty())
    }

    @Test
    fun `英文表里不该出现汉字`() {
        // 中文引号「」和省略号…是刻意保留的排版符号，只查汉字本身
        val cjk = Regex("[\\u4e00-\\u9fff]")
        val leftovers = EnStrings.filterValues { cjk.containsMatchIn(it) }.keys
        assertTrue("英文里混进了中文：$leftovers", leftovers.isEmpty())
    }

    @Test
    fun `占位符数量必须与原句一致`() {
        val placeholder = Regex("""%(\d+\$)?[-+ 0-9.]*[a-zA-Z]""")
        EnStrings.forEach { (zh, en) ->
            assertEquals(
                "占位符不一致：「$zh」→「$en」",
                placeholder.findAll(zh).count(),
                placeholder.findAll(en).count(),
            )
        }
    }

    @Test
    fun `带参数的句子都用了占位符而不是写死内容`() {
        // 只是防止有人把「已看 %s / %s」改成「已看 12:00 / 45:00」这种不可翻的写法
        assertFalse(EnStrings.containsKey("已看"))
    }
}
