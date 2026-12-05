package me.myraclez.betternotes.pdf

import me.myraclez.betternotes.core.model.PageMeta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PdfExportLinkTest {
    private val source = PageMeta.fromPdf("source.pdf", 0, width = 200f, height = 100f)
    private val web = PdfLink.Target.Web("https://example.com")
    private val link = PdfLink(10f, 5f, 80f, 20f, web)

    @Test
    fun originalSizeFlipsTheVerticalAxisAndRemapsOnlySelectedDestinations() {
        val pages = listOf(source, PageMeta(id = "paper"), PageMeta.fromPdf("source.pdf", 3, 100f, 100f))
        val mapper = PdfExportLinkTargets(pages, listOf(0, 2))
        val layout = planPdfExportPages(pages, selectedIndices = setOf(0, 2)).first()
        val links =
            listOf(
                link.copy(target = PdfLink.Target.Page(3)),
                link.copy(target = PdfLink.Target.Page(1)),
                link.copy(target = PdfLink.Target.Web("file:///private.pdf")),
                link.copy(target = PdfLink.Target.Web("www.example.com")),
            )
        assertEquals(
            listOf(
                PdfExportLink(10.0, 80.0, 80.0, 95.0, PdfLink.Target.Page(1)),
                PdfExportLink(10.0, 80.0, 80.0, 95.0, PdfLink.Target.Web("https://www.example.com")),
            ),
            mapper.linksOnSheet(0, layout, links),
        )
    }

    @Test
    fun landscapeA4ScalesTheLinkAndAccountsForTheVerticalMargin() {
        val pages = listOf(source.copy(width = 421f, height = 210.5f))
        val layout = planPdfExportPages(pages, paperSize = PdfExportPaperSize.A4).single()
        assertEquals(
            listOf(PdfExportLink(20.0, 468.0, 160.0, 498.0, web)),
            PdfExportLinkTargets(pages, listOf(0)).linksOnSheet(0, layout, listOf(link)),
        )
    }

    @Test
    fun portraitLetterClipsOversizedLinksToTheContentInsideTheHorizontalMargins() {
        val pages = listOf(source.copy(height = 400f))
        val layout = planPdfExportPages(pages, paperSize = PdfExportPaperSize.LETTER).single()
        val oversized = PdfLink(-10f, -5f, 250f, 410f, web)
        assertEquals(
            listOf(PdfExportLink(108.0, 0.0, 504.0, 792.0, web)),
            PdfExportLinkTargets(pages, listOf(0)).linksOnSheet(0, layout, listOf(oversized)),
        )
    }

    @Test
    fun dropsEmptyOutsideReversedAndNonfiniteRectangles() {
        val pages = listOf(source)
        val links =
            listOf(
                link.copy(left = 80f),
                link.copy(top = 25f),
                link.copy(right = -1f),
                link.copy(top = 100f, bottom = 110f),
                link.copy(left = Float.NaN),
                link.copy(bottom = Float.POSITIVE_INFINITY),
            )
        val mapper = PdfExportLinkTargets(pages, listOf(0))
        assertEquals(emptyList<PdfExportLink>(), mapper.linksOnSheet(0, planPdfExportPages(pages).single(), links))
    }

    @Test
    fun skipsBothKindsOfLinkWhenDisabledAtImportOrExportAndOnPaper() {
        val linksOff = PageMeta.fromPdf("other.pdf", 0, 80f, 60f, keepLinks = false)
        val pages = listOf(source, linksOff, PageMeta(id = "paper"))
        val layouts = planPdfExportPages(pages)
        val mapper = PdfExportLinkTargets(pages, listOf(0, 1, 2))
        val links = listOf(link, link.copy(target = PdfLink.Target.Page(0)))
        assertEquals(emptyList<PdfExportLink>(), mapper.linksOnSheet(0, layouts[0], links, includeLinks = false))
        assertEquals(emptyList<PdfExportLink>(), mapper.linksOnSheet(1, layouts[1], links))
        assertEquals(emptyList<PdfExportLink>(), mapper.linksOnSheet(2, layouts[2], links))
        assertThrows(IllegalArgumentException::class.java) { mapper.linksOnSheet(0, layouts[1], links) }
    }
}
