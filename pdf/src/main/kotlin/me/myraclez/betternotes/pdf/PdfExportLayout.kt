package me.myraclez.betternotes.pdf

import me.myraclez.betternotes.core.model.PageMeta
import me.myraclez.betternotes.core.model.PaperSize

enum class PdfExportPaperSize {
    AS_IN_NOTEBOOK,
    A4,
    LETTER,
}

/**
 * Placement of a notebook page on the output sheet. Apply the same uniform scale and offsets to the
 * background and all content. Offsets are in PDF points measured from the top left, like notebook coordinates.
 */
data class PdfExportPageLayout(
    val source: PageMeta,
    val sheet: PdfPageSize,
    val scale: Double,
    val left: Double,
    val top: Double,
)

/**
 * Plans pages in notebook order. A null selection exports every page. Selection indexes are zero-based.
 * A4 and Letter match the source orientation and center the largest fit without cropping or stretching.
 * @throws IllegalArgumentException if the selection is empty or out of bounds, or a selected page has invalid
 * dimensions.
 */
fun planPdfExportPages(
    pages: List<PageMeta>,
    selectedIndices: Set<Int>? = null,
    paperSize: PdfExportPaperSize = PdfExportPaperSize.AS_IN_NOTEBOOK,
): List<PdfExportPageLayout> {
    val indices: Iterable<Int> = selectedIndices?.sorted() ?: pages.indices
    require(pages.isNotEmpty() && selectedIndices?.isEmpty() != true) { "Select at least one page to export" }
    return indices.map { index ->
        val page = requireNotNull(pages.getOrNull(index)) { "Export page index out of bounds: $index" }
        layoutPage(page, paperSize)
    }
}

private fun layoutPage(
    page: PageMeta,
    paperSize: PdfExportPaperSize,
): PdfExportPageLayout {
    require(page.width.isFinite() && page.height.isFinite() && page.width > 0f && page.height > 0f) {
        "Invalid dimensions for export page ${page.id}: ${page.width} × ${page.height}"
    }
    val standardSize =
        when (paperSize) {
            PdfExportPaperSize.AS_IN_NOTEBOOK -> null
            PdfExportPaperSize.A4 -> PaperSize.A4
            PdfExportPaperSize.LETTER -> PaperSize.LETTER
        }
    val sheet =
        when {
            standardSize == null -> PdfPageSize(page.width, page.height)
            page.width > page.height -> PdfPageSize(standardSize.height, standardSize.width)
            else -> PdfPageSize(standardSize.width, standardSize.height)
        }

    val width = page.width.toDouble()
    val height = page.height.toDouble()
    val scale = minOf(sheet.width / width, sheet.height / height)
    val left = (sheet.width - width * scale).coerceAtLeast(0.0) / 2
    val top = (sheet.height - height * scale).coerceAtLeast(0.0) / 2
    return PdfExportPageLayout(page, sheet, scale, left, top)
}
