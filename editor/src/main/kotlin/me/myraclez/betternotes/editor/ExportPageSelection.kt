package me.myraclez.betternotes.editor

import me.myraclez.betternotes.core.model.PageRanges

internal sealed interface ExportPageSelection {
    data object All : ExportPageSelection

    data class Current(
        val pageIndex: Int,
    ) : ExportPageSelection

    data class Range(
        val text: String,
    ) : ExportPageSelection

    data class Selected(
        val pageIndexes: Set<Int>,
    ) : ExportPageSelection
}

/** Zero-based indexes in notebook order, or null when the choice has no exportable pages. */
internal fun ExportPageSelection.resolve(pageCount: Int): List<Int>? {
    val notebookIndexes = 0 until pageCount
    val resolved =
        when (this) {
            ExportPageSelection.All -> notebookIndexes.toList()
            is ExportPageSelection.Current -> if (pageIndex in notebookIndexes) listOf(pageIndex) else emptyList()
            is ExportPageSelection.Range -> PageRanges.parse(text, pageCount)?.sorted() ?: return null
            is ExportPageSelection.Selected -> pageIndexes.filter { it in notebookIndexes }.sorted()
        }
    return resolved.ifEmpty { null }
}
