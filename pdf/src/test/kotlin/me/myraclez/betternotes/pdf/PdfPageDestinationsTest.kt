package me.myraclez.betternotes.pdf

import me.myraclez.betternotes.core.model.PageMeta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class PdfPageDestinationsTest {
    private val firstPdf = "a".repeat(64) + ".pdf"
    private val secondPdf = "b".repeat(64) + ".pdf"
    private val paper = PageMeta(id = "paper")

    @Test
    fun findsTheNearestCopyAndFavorsTheEarlierOneOnATie() {
        val pages = listOf(pdf(firstPdf, 4), paper, pdf(firstPdf, 4), pdf(secondPdf, 4))

        assertEquals(0, findNotebookPdfPage(pages, firstPdf, pdfPage = 4, from = 1))
        assertEquals(2, findNotebookPdfPage(pages, firstPdf, pdfPage = 4, from = 3))
        assertNull(findNotebookPdfPage(pages, firstPdf, pdfPage = 5, from = 0))
    }

    @Test
    fun mapsTheOriginalPdfPageToItsIndexInTheOutput() {
        val pages = listOf(paper, pdf(firstPdf, 0), pdf(secondPdf, 2), pdf(firstPdf, 2))
        val links = PdfExportLinkTargets(pages, notebookPageIndices = listOf(1, 2, 3))

        assertEquals(2, links.destination(sourceOutputIndex = 0, targetPdfPageIndex = 2))
        assertEquals(0, links.destination(sourceOutputIndex = 2, targetPdfPageIndex = 0))
        assertEquals(1, links.destination(sourceOutputIndex = 1, targetPdfPageIndex = 2))
    }

    @Test
    fun usesTheOutputIndexWhenPagesAreReordered() {
        val pages = listOf(pdf(firstPdf, 0), paper, pdf(firstPdf, 2))
        val links = PdfExportLinkTargets(pages, notebookPageIndices = listOf(2, 0))

        assertEquals(0, links.destination(sourceOutputIndex = 1, targetPdfPageIndex = 2))
    }

    @Test
    fun skipsDestinationsOmittedByTheExport() {
        val pages = listOf(pdf(firstPdf, 0), pdf(firstPdf, 3), pdf(secondPdf, 3))
        val links = PdfExportLinkTargets(pages, notebookPageIndices = listOf(0, 2))

        assertNull(links.destination(sourceOutputIndex = 0, targetPdfPageIndex = 3))
    }

    @Test
    fun doesNotRedirectAnOmittedDestinationToAnotherCopy() {
        val pages = listOf(pdf(firstPdf, 0), pdf(firstPdf, 1), paper, pdf(firstPdf, 1), pdf(firstPdf, 0))
        val links = PdfExportLinkTargets(pages, notebookPageIndices = listOf(0, 3, 4))

        assertNull(links.destination(sourceOutputIndex = 0, targetPdfPageIndex = 1))
        assertEquals(1, links.destination(sourceOutputIndex = 2, targetPdfPageIndex = 1))
    }

    @Test
    fun skipsPaperPagesAndPagesImportedWithLinksOff() {
        val pages = listOf(paper, pdf(firstPdf, 0, keepLinks = false), pdf(firstPdf, 1))
        val links = PdfExportLinkTargets(pages, notebookPageIndices = listOf(0, 1, 2))

        assertNull(links.destination(sourceOutputIndex = 0, targetPdfPageIndex = 1))
        assertNull(links.destination(sourceOutputIndex = 1, targetPdfPageIndex = 1))
        assertNull(links.destination(sourceOutputIndex = 3, targetPdfPageIndex = 1))
        assertEquals(1, links.destination(sourceOutputIndex = 2, targetPdfPageIndex = 0))
    }

    @Test
    fun rejectsAnAmbiguousOrInvalidOutputPageList() {
        val pages = listOf(pdf(firstPdf, 0))

        assertThrows(IllegalArgumentException::class.java) { PdfExportLinkTargets(pages, listOf(0, 0)) }
        assertThrows(IllegalArgumentException::class.java) { PdfExportLinkTargets(pages, listOf(1)) }
    }

    private fun pdf(
        asset: String,
        index: Int,
        keepLinks: Boolean = true,
    ): PageMeta = PageMeta.fromPdf(asset, index, 595f, 842f, keepLinks)
}
