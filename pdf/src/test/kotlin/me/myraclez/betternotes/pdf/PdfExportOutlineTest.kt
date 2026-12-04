package me.myraclez.betternotes.pdf

import org.junit.Assert.assertEquals
import org.junit.Test

class PdfExportOutlineTest {
    @Test
    fun keepsOutlineOrderAndRemapsDestinationsToExportOrder() {
        val first = PdfOutlineEntry("First", 0, 2)
        val second = PdfOutlineEntry("Second", 0, 7)

        assertEquals(
            listOf(first.copy(pageIndex = 5), second.copy(pageIndex = 0)),
            remapPdfExportOutline(listOf(first, second), mapOf(2 to 5, 7 to 0)),
        )
    }

    @Test
    fun keepsAncestorsWithoutDestinationsWhenDeepDescendantSurvives() {
        val parent = PdfOutlineEntry("Part", 0, 0)
        val chapter = PdfOutlineEntry("Chapter", 1, null)
        val section = PdfOutlineEntry("Section", 2, 4)

        assertEquals(
            listOf(parent.copy(pageIndex = null), chapter, section.copy(pageIndex = 0)),
            remapPdfExportOutline(listOf(parent, chapter, section), mapOf(4 to 0)),
        )
    }

    @Test
    fun dropsDeadBranchesAndLeavesEvenBesideRetainedSiblings() {
        val first = PdfOutlineEntry("First part", 0, 1)
        val excluded = PdfOutlineEntry("Excluded chapter", 1, null)
        val excludedChild = PdfOutlineEntry("Excluded section", 2, 3)
        val second = PdfOutlineEntry("Second part", 0, null)
        val included = PdfOutlineEntry("Included chapter", 1, 5)
        val deadLeaf = PdfOutlineEntry("Excluded leaf", 1, 6)

        assertEquals(
            listOf(first.copy(pageIndex = 0), second, included.copy(pageIndex = 1)),
            remapPdfExportOutline(
                listOf(first, excluded, excludedChild, second, included, deadLeaf),
                mapOf(1 to 0, 5 to 1),
            ),
        )
    }

    @Test
    fun returnsEmptyWithoutMatchingDestinations() {
        val outline = listOf(PdfOutlineEntry("Part", 0, null), PdfOutlineEntry("Chapter", 1, 3))
        assertEquals(emptyList<PdfOutlineEntry>(), remapPdfExportOutline(outline, mapOf(2 to 0)))
        assertEquals(emptyList<PdfOutlineEntry>(), remapPdfExportOutline(emptyList(), mapOf(3 to 0)))
    }
}
