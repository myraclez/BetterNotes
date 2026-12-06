package me.myraclez.betternotes.pdf

/** Link annotation on an output sheet, in PDF points measured from the bottom left. Page targets are output indexes. */
data class PdfExportLink(
    val left: Double,
    val bottom: Double,
    val right: Double,
    val top: Double,
    val target: PdfLink.Target,
)

internal fun PdfExportPageLayout.placeLink(link: PdfLink, target: PdfLink.Target): PdfExportLink? {
    if (!link.left.isFinite() || !link.top.isFinite() || !link.right.isFinite() || !link.bottom.isFinite()) return null
    val leftEdge = maxOf(0f, link.left)
    val rightEdge = minOf(source.width, link.right)
    val topEdge = maxOf(0f, link.top)
    val bottomEdge = minOf(source.height, link.bottom)
    if (leftEdge >= rightEdge || topEdge >= bottomEdge) return null

    // PDFium supplies display coordinates (crop and rotation already applied), measured from the top left.
    return PdfExportLink(
        left = left + leftEdge * scale,
        bottom = sheet.height - (top + bottomEdge * scale),
        right = left + rightEdge * scale,
        top = sheet.height - (top + topEdge * scale),
        target = target,
    )
}
