package com.allplayer.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** 「内存清理」里的大小文字（[formatBytes]）。 */
class FormatBytesTest {

    @Test
    fun `零与负数显示 0 B`() {
        assertEquals("0 B", formatBytes(0L))
        assertEquals("0 B", formatBytes(-1L))
    }

    @Test
    fun `不足 1KB 用 B`() {
        assertEquals("1 B", formatBytes(1L))
        assertEquals("1023 B", formatBytes(1023L))
    }

    @Test
    fun `KB 与 MB 保留一位小数`() {
        assertEquals("1.0 KB", formatBytes(1024L))
        assertEquals("1.5 KB", formatBytes(1536L))
        assertEquals("12.4 MB", formatBytes((12.4 * 1024 * 1024).toLong()))
    }

    @Test
    fun `更大的按 GB`() {
        assertEquals("2.0 GB", formatBytes(2L * 1024 * 1024 * 1024))
    }
}
