package me.myraclez.betternotes.pdf

/**
 * Filters a single source PDF's depth-first outline. [exportPageBySourcePage] maps its source page
 * indices to their final output positions. Ancestors of retained destinations remain as headings
 * when their own destinations are outside the export.
 */
internal fun remapPdfExportOutline(
    outline: List<PdfOutlineEntry>,
    exportPageBySourcePage: Map<Int, Int>,
): List<PdfOutlineEntry> {
    val parents = IntArray(outline.size)
    val ancestors = ArrayDeque<Int>()
    val remapped =
        outline.mapIndexed { index, entry ->
            while (ancestors.isNotEmpty() && outline[ancestors.last()].depth >= entry.depth) {
                ancestors.removeLast()
            }
            parents[index] = ancestors.lastOrNull() ?: -1
            ancestors.addLast(index)
            entry.copy(pageIndex = entry.pageIndex?.let(exportPageBySourcePage::get))
        }

    val retain = BooleanArray(outline.size)
    for (index in remapped.indices.reversed()) {
        retain[index] = retain[index] || remapped[index].pageIndex != null
        val parent = parents[index]
        if (retain[index] && parent >= 0) retain[parent] = true
    }
    return remapped.filterIndexed { index, _ -> retain[index] }
}
