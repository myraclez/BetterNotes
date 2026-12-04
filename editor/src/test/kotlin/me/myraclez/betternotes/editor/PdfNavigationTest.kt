package me.myraclez.betternotes.editor

import me.myraclez.betternotes.core.model.PageMeta
import me.myraclez.betternotes.editor.PdfNavigation.OutlineRow
import me.myraclez.betternotes.editor.PdfNavigation.OutlineSection
import me.myraclez.betternotes.pdf.PdfLink
import me.myraclez.betternotes.pdf.PdfOutlineEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PdfNavigationTest {
    private val analysis = "a".repeat(64) + ".pdf"
    private val other = "b".repeat(64) + ".pdf"

    private fun pdf(asset: String, page: Int, keepLinks: Boolean = true) = PageMeta.fromPdf(asset, page, 595f, 842f, keepLinks)

    private val paper = PageMeta(id = "paper")

    // Notebook: paper, Analysis pages 1–3 (page 2 left out: 0, 2), paper, Analysis page 2 again, the other PDF.
    private val pages = listOf(paper, pdf(analysis, 0), pdf(analysis, 2), paper.copy(id = "p2"), pdf(analysis, 2), pdf(other, 0, keepLinks = false))

    @Test
    fun onlyWebAndMailAddressesCanBeOpened() {
        assertEquals("https://example.com/a?b=1", PdfNavigation.openableAddress(" https://example.com/a?b=1 "))
        assertEquals("HTTP://EXAMPLE.COM", PdfNavigation.openableAddress("HTTP://EXAMPLE.COM"))
        assertEquals("mailto:someone@example.com", PdfNavigation.openableAddress("mailto:someone@example.com"))
        assertEquals("https://www.example.com", PdfNavigation.openableAddress("www.example.com"))
        for (refused in listOf("javascript:alert(1)", "file:///sdcard/x.pdf", "intent://x#Intent;end", "content://x/y", "https:", "example.com", "https://a b", "")) {
            assertNull(refused, PdfNavigation.openableAddress(refused))
        }
    }

    @Test
    fun aTapNearALinkCountsAndTheTopmostWins() {
        val lower = PdfLink(100f, 100f, 200f, 120f, PdfLink.Target.Page(1))
        val upper = PdfLink(150f, 100f, 250f, 120f, PdfLink.Target.Web("https://example.com"))
        val links = listOf(lower, upper)

        assertEquals(lower, PdfNavigation.linkAt(links, 110f, 110f, slop = 6f))
        assertEquals(upper, PdfNavigation.linkAt(links, 160f, 110f, slop = 6f))
        assertEquals("within the slop", lower, PdfNavigation.linkAt(links, 96f, 125f, slop = 6f))
        assertNull(PdfNavigation.linkAt(links, 90f, 110f, slop = 6f))
    }

    @Test
    fun theOutlineSkipsPdfsWithLinksOffAndDimsPagesLeftOut() {
        val entries = mapOf(
            analysis to listOf(PdfOutlineEntry("Limits", 0, 0), PdfOutlineEntry("Proofs", 1, 1), PdfOutlineEntry("Series", 0, 2), PdfOutlineEntry("Web", 0, null)),
            other to listOf(PdfOutlineEntry("Never shown", 0, 0)),
        )

        val outline = PdfNavigation.outline(pages) { entries[it].orEmpty() }

        assertEquals(
            listOf(
                OutlineSection(
                    firstPage = 1,
                    rows = listOf(OutlineRow("Limits", 0, 1), OutlineRow("Proofs", 1, null), OutlineRow("Series", 0, 2), OutlineRow("Web", 0, null)),
                ),
            ),
            outline,
        )
        assertEquals(listOf(analysis), PdfNavigation.outlinedPdfs(pages))
    }

    @Test
    fun pdfsWithoutAnOutlineGetNoSection() {
        assertEquals(emptyList<OutlineSection>(), PdfNavigation.outline(pages) { emptyList() })
        assertEquals(emptyList<OutlineSection>(), PdfNavigation.outline(listOf(paper)) { error("no PDF to ask about") })
    }
}
