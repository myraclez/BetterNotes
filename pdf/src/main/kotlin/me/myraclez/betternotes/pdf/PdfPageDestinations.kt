package me.myraclez.betternotes.pdf

import me.myraclez.betternotes.core.model.PageMeta
import kotlin.math.abs

/** Finds the nearest notebook copy of a page from the given PDF. Ties favor the earlier copy. */
fun findNotebookPdfPage(
    pages: List<PageMeta>,
    asset: String,
    pdfPage: Int,
    from: Int,
): Int? =
    pages.indices
        .filter { index -> pages[index].pdf?.let { it.asset == asset && it.pageIndex == pdfPage } == true }
        // The first minimum wins, so ties go to the earlier copy.
        .minByOrNull { abs(it.toLong() - from) }

/**
 * Maps internal links from a notebook's imported PDFs to output page indexes. [notebookPageIndices] lists
 * the original notebook index of each exported page in output order.
 */
class PdfExportLinkTargets(
    pages: List<PageMeta>,
    notebookPageIndices: List<Int>,
) {
    private val notebookPages = pages.toList()
    private val sourceIndices = notebookPageIndices.toList()
    private val outputIndices = sourceIndices.withIndex().associate { it.value to it.index }

    init {
        require(sourceIndices.all { it in notebookPages.indices })
        require(outputIndices.size == sourceIndices.size)
    }

    /** Returns null when the editor's destination was omitted or links were disabled at import. */
    fun destination(
        sourceOutputIndex: Int,
        targetPdfPageIndex: Int,
    ): Int? {
        val source = sourceIndices.getOrNull(sourceOutputIndex) ?: return null
        val background = notebookPages[source].pdf?.takeUnless { it.linksOff }
        val target =
            background?.let { findNotebookPdfPage(notebookPages, it.asset, targetPdfPageIndex, from = source) }
        return target?.let(outputIndices::get)
    }

    /** Places the source PDF's links on its output sheet in their original stacking order. */
    fun linksOnSheet(
        sourceOutputIndex: Int,
        layout: PdfExportPageLayout,
        links: List<PdfLink>,
        includeLinks: Boolean = true,
    ): List<PdfExportLink> {
        require(layout.source == notebookPages[sourceIndices[sourceOutputIndex]]) {
            "Layout belongs to a different page"
        }
        if (!includeLinks || layout.source.pdf?.linksOff != false) return emptyList()
        return links.mapNotNull { link ->
            val target =
                when (val original = link.target) {
                    is PdfLink.Target.Page -> {
                        destination(sourceOutputIndex, original.index)?.let { PdfLink.Target.Page(it) }
                    }

                    is PdfLink.Target.Web -> {
                        openablePdfAddress(original.address)?.let { PdfLink.Target.Web(it) }
                    }
                }
            target?.let { layout.placeLink(link, it) }
        }
    }
}
