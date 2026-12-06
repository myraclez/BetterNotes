package me.myraclez.betternotes.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExportPageSelectionTest {
    @Test
    fun allUsesNotebookOrder() {
        assertEquals(listOf(0, 1, 2), ExportPageSelection.All.resolve(3))
        assertNull(ExportPageSelection.All.resolve(0))
    }

    @Test
    fun currentRequiresAnExistingPage() {
        assertEquals(listOf(2), ExportPageSelection.Current(2).resolve(3))
        assertNull(ExportPageSelection.Current(3).resolve(3))
        assertNull(ExportPageSelection.Current(-1).resolve(3))
    }

    @Test
    fun rangeUsesImportSyntaxAndNotebookOrder() {
        val range = ExportPageSelection.Range("7, 3 — 1; 2, 5–20")
        assertEquals(listOf(0, 1, 2, 4, 5, 6), range.resolve(7))
        assertNull(ExportPageSelection.Range(" ").resolve(7))
        assertNull(ExportPageSelection.Range("1, invalid").resolve(7))
        assertNull(ExportPageSelection.Range("9–12").resolve(7))
    }

    @Test
    fun selectedSkipsStaleIndexes() {
        assertEquals(listOf(0, 2), ExportPageSelection.Selected(setOf(5, 2, -1, 0)).resolve(3))
        assertNull(ExportPageSelection.Selected(setOf(3)).resolve(3))
        assertNull(ExportPageSelection.Selected(emptySet()).resolve(3))
    }
}
