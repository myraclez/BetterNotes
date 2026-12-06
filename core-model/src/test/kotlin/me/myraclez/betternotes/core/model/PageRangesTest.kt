package me.myraclez.betternotes.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageRangesTest {
    @Test
    fun neighbouringPagesJoinIntoRanges() {
        assertEquals("1–4, 6–11, 13–24", PageRanges.format((0 until 24).toSet() - 4 - 11))
        assertEquals("7", PageRanges.format(setOf(6)))
        assertEquals("1, 3", PageRanges.format(setOf(2, 0)))
        assertEquals("", PageRanges.format(emptySet()))
    }

    @Test
    fun typedRangesAreRead() {
        assertEquals(setOf(0, 1, 2, 6), PageRanges.parse("1-3, 7", 24))
        assertEquals(setOf(0, 1, 2, 6), PageRanges.parse("1–3,7", 24))
        assertEquals(setOf(0, 1, 2), PageRanges.parse("1 - 3", 24))
        assertEquals(setOf(9, 10), PageRanges.parse("11-10", 24))
        assertEquals(setOf(3, 4), PageRanges.parse("4 5", 24))
    }

    @Test
    fun pastedRangesCanUseTabsAndLineBreaks() {
        val windowsPaste = listOf("1–3", "7" + '\t' + "10–12").joinToString("\r\n")
        val multilinePaste = listOf(listOf("1", "—", "3;").joinToString("\t"), "7, 9").joinToString("\n")
        assertEquals(setOf(0, 1, 2, 6, 9, 10, 11), PageRanges.parse(windowsPaste, 24))
        assertEquals(setOf(0, 1, 2, 6, 8), PageRanges.parse(multilinePaste, 24))
    }

    @Test
    fun pagesPastTheEndAreLeftOut() {
        assertEquals(setOf(22, 23), PageRanges.parse("23-40", 24))
        assertNull(PageRanges.parse("30", 24))
    }

    @Test
    fun unreadableRangesAreNull() {
        assertNull(PageRanges.parse("", 24))
        assertNull(PageRanges.parse("a-b", 24))
        assertNull(PageRanges.parse("0", 24))
        assertNull(PageRanges.parse("1-2-3", 24))
    }

    @Test
    fun formattingAndReadingAgree() {
        val pages = setOf(0, 1, 2, 5, 9, 10)
        assertEquals(pages, PageRanges.parse(PageRanges.format(pages), 24))
    }
}
