package me.myraclez.betternotes.pdf

import kotlin.math.abs
import me.myraclez.betternotes.core.model.PageMeta

/** Finds the nearest notebook copy of a page from the given PDF. Ties favor the earlier copy. */
fun findNotebookPdfPage(pages: List<PageMeta>, asset: String, pdfPage: Int, from: Int): Int? {
    var closest: Int? = null
    var distance = Long.MAX_VALUE
    for (index in pages.indices) {
        val background = pages[index].pdf ?: continue
        if (background.asset != asset || background.pageIndex != pdfPage) continue
        val candidateDistance = abs(index.toLong() - from)
        if (candidateDistance < distance) {
            distance = candidateDistance
            closest = index
        }
    }
    return closest
}

/**
 * Maps internal links from a notebook's imported PDFs to output page indexes. [notebookPageIndices] lists
 * the original notebook index of each exported page in output order.
 */
class PdfExportLinkTargets(pages: List<PageMeta>, notebookPageIndices: List<Int>) {
    private val notebookPages = pages.toList()
    private val sourceIndices = notebookPageIndices.toList()
    private val outputIndices = sourceIndices.withIndex().associate { it.value to it.index }

    init {
        require(sourceIndices.all { it in notebookPages.indices })
        require(outputIndices.size == sourceIndices.size)
    }

    /** Returns null when the editor's destination was omitted or links were disabled at import. */
    fun destination(sourceOutputIndex: Int, targetPdfPageIndex: Int): Int? {
        val source = sourceIndices.getOrNull(sourceOutputIndex) ?: return null
        val background = notebookPages[source].pdf ?: return null
        if (background.linksOff) return null
        val target = findNotebookPdfPage(notebookPages, background.asset, targetPdfPageIndex, from = source)
        return target?.let(outputIndices::get)
    }
}
