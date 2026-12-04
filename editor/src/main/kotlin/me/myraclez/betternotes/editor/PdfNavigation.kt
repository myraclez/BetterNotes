package me.myraclez.betternotes.editor

import me.myraclez.betternotes.core.model.PageMeta
import me.myraclez.betternotes.pdf.PdfLink
import me.myraclez.betternotes.pdf.PdfOutlineEntry
import me.myraclez.betternotes.pdf.findNotebookPdfPage

/** Where PDF links and outline entries lead inside a notebook (M2-T8). Pages here are notebook page indexes. */
internal object PdfNavigation {
    /** One line of the outline list; `page` is null when the PDF page it points to was left out at import. */
    data class OutlineRow(val title: String, val depth: Int, val page: Int?)

    /** The outline of one PDF; `firstPage` is where that PDF starts, to tell PDFs apart when there are several. */
    data class OutlineSection(val firstPage: Int, val rows: List<OutlineRow>)

    /**
     * The address to open outside the app after asking, or null for anything that must never be opened from a
     * PDF (javascript:, file:, intent:, content: ...). "www.example.com" without a scheme is common in PDFs.
     */
    fun openableAddress(address: String): String? {
        val trimmed = address.trim()
        if (trimmed.startsWith("www.", ignoreCase = true)) return "https://$trimmed"
        val scheme = trimmed.substringBefore(':', missingDelimiterValue = "").lowercase()
        val rest = trimmed.substringAfter(':', missingDelimiterValue = "")
        return trimmed.takeIf { scheme in OPENABLE_SCHEMES && rest.isNotBlank() && trimmed.none(Char::isWhitespace) }
    }

    /** The link under a tap, with `slop` page units around each link for fingers; the topmost wins. */
    fun linkAt(links: List<PdfLink>, x: Float, y: Float, slop: Float): PdfLink? =
        links.lastOrNull { x in it.left - slop..it.right + slop && y in it.top - slop..it.bottom + slop }

    /** PDFs whose outline is shown, in the order they first appear; PDFs imported with links off are left out. */
    fun outlinedPdfs(pages: List<PageMeta>): List<String> =
        pages.mapNotNull { page -> page.pdf?.takeIf { !it.linksOff }?.asset }.distinct()

    /** Outline sections for the pages panel; PDFs without an outline get none. */
    fun outline(pages: List<PageMeta>, entries: (asset: String) -> List<PdfOutlineEntry>): List<OutlineSection> =
        outlinedPdfs(pages).mapNotNull { asset ->
            val firstPage = pages.indexOfFirst { it.pdf?.asset == asset }
            val rows = entries(asset).map { entry ->
                OutlineRow(
                    title = entry.title,
                    depth = entry.depth,
                    page = entry.pageIndex?.let { findNotebookPdfPage(pages, asset, it, from = firstPage) },
                )
            }
            rows.takeIf { it.isNotEmpty() }?.let { OutlineSection(firstPage, it) }
        }

    private val OPENABLE_SCHEMES = setOf("http", "https", "mailto")
}
