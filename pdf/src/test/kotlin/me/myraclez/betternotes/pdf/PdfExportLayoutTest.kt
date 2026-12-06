package me.myraclez.betternotes.pdf

import me.myraclez.betternotes.core.model.PageMeta
import me.myraclez.betternotes.core.model.PdfBackground
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PdfExportLayoutTest {
    @Test
    fun originalSizeKeepsMixedPaperAndPdfPagesAtTheirOwnSize() {
        val paper = PageMeta(id = "paper", width = 420f, height = 595f)
        val pdf = PageMeta(id = "pdf", width = 801.25f, height = 601.5f, pdf = PdfBackground("source.pdf", 2))

        assertEquals(
            listOf(
                PdfExportPageLayout(paper, PdfPageSize(420f, 595f), scale = 1.0, left = 0.0, top = 0.0),
                PdfExportPageLayout(pdf, PdfPageSize(801.25f, 601.5f), scale = 1.0, left = 0.0, top = 0.0),
            ),
            planPdfExportPages(listOf(paper, pdf)),
        )
    }

    @Test
    fun selectedPagesAreExportedInNotebookOrder() {
        val pages = List(4) { PageMeta(id = "page-$it") }

        val layout = planPdfExportPages(pages, selectedIndices = setOf(3, 0, 2))

        assertEquals(listOf(pages[0], pages[2], pages[3]), layout.map { it.source })
    }

    @Test
    fun fitsMixedOrientationsToA4AndCentersOnTheSpareAxis() {
        val portrait = PageMeta(id = "portrait", width = 400f, height = 1000f)
        val landscape = PageMeta(id = "landscape", width = 1000f, height = 600f)
        val (first, second) = planPdfExportPages(listOf(portrait, landscape), paperSize = PdfExportPaperSize.A4)

        assertEquals(PdfPageSize(595f, 842f), first.sheet)
        assertEquals(0.842, first.scale, 0.000001)
        assertEquals(129.1, first.left, 0.000001)
        assertEquals(0.0, first.top, 0.000001)

        assertEquals(PdfPageSize(842f, 595f), second.sheet)
        assertEquals(0.842, second.scale, 0.000001)
        assertEquals(0.0, second.left, 0.000001)
        assertEquals(44.9, second.top, 0.000001)
    }

    @Test
    fun enlargesAndCentersASquarePageOnPortraitLetter() {
        val square = PageMeta(id = "square", width = 300f, height = 300f)

        val layout = planPdfExportPages(listOf(square), paperSize = PdfExportPaperSize.LETTER).single()

        assertEquals(PdfPageSize(612f, 792f), layout.sheet)
        assertEquals(2.04, layout.scale, 0.000001)
        assertEquals(0.0, layout.left, 0.000001)
        assertEquals(90.0, layout.top, 0.000001)
    }

    @Test
    fun rejectsEmptyAndOutOfBoundsSelections() {
        val pages = listOf(PageMeta(id = "page"))

        assertThrows(IllegalArgumentException::class.java) { planPdfExportPages(emptyList()) }
        assertThrows(IllegalArgumentException::class.java) { planPdfExportPages(pages, emptySet()) }
        assertThrows(IllegalArgumentException::class.java) { planPdfExportPages(pages, setOf(-1)) }
        assertThrows(IllegalArgumentException::class.java) { planPdfExportPages(pages, setOf(0, 1)) }
    }

    @Test
    fun rejectsInvalidDimensionsOnSelectedPages() {
        for (invalid in listOf(0f, -1f, Float.NaN, Float.POSITIVE_INFINITY)) {
            val pages = listOf(PageMeta(id = "bad", width = invalid), PageMeta(id = "good"))
            assertThrows(IllegalArgumentException::class.java) { planPdfExportPages(pages) }
            assertThrows(IllegalArgumentException::class.java) {
                planPdfExportPages(listOf(PageMeta(id = "bad", height = invalid)))
            }
            assertEquals(pages[1], planPdfExportPages(pages, selectedIndices = setOf(1)).single().source)
        }
    }
}
