package me.myraclez.betternotes.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PagePngSizingTest {
    @Test
    fun portraitAndLandscapeFitTheLongestEdge() {
        assertEquals(1447, pagePngWidth(595f, 842f))
        assertEquals(2048, pagePngWidth(842f, 595f))
        assertEquals(2048, pagePngWidth(595f, 595f))
    }

    @Test
    fun tinyOrInvalidPagesAreRejectedBeforeAllocating() {
        assertThrows(IllegalArgumentException::class.java) { pagePngWidth(0f, 595f) }
        assertThrows(IllegalArgumentException::class.java) { pagePngWidth(595f, Float.NaN) }
        assertThrows(IllegalArgumentException::class.java) { pagePngWidth(595f, Float.POSITIVE_INFINITY) }
        assertThrows(IllegalArgumentException::class.java) { pagePngWidth(595f, Float.MAX_VALUE) }
        assertThrows(IllegalArgumentException::class.java) { pagePngWidth(1f, 8192f) }
        assertThrows(IllegalArgumentException::class.java) { pagePngWidth(8192f, 1f) }
    }
}
