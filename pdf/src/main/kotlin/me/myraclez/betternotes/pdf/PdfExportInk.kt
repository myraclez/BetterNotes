package me.myraclez.betternotes.pdf

import me.myraclez.betternotes.core.model.BrushKind
import me.myraclez.betternotes.core.model.StrokeRecord

internal data class PdfInkPoint(
    val x: Double,
    val y: Double,
)

internal data class PdfInkColor(
    val red: Double,
    val green: Double,
    val blue: Double,
    val opacity: Double,
)

internal data class PdfExportInk(
    val points: List<PdfInkPoint>,
    val width: Double,
    val color: PdfInkColor,
)

private const val COLOR_CHANNEL_MASK = 0xff
private const val RED_SHIFT = 16
private const val GREEN_SHIFT = 8
private const val ALPHA_SHIFT = 24
private const val HIGHLIGHTER_OPACITY = 0.4

/** Maps the saved centerline to PDF points. A PDF Ink annotation uses a single width for the path. */
internal fun PdfExportPageLayout.placeInk(stroke: StrokeRecord): PdfExportInk? {
    val validWidth = stroke.size.isFinite() && stroke.size > 0f
    val finitePath = stroke.xs.all(Float::isFinite) && stroke.ys.all(Float::isFinite)
    if (stroke.pointCount == 0 || !validWidth || !finitePath) return null

    val points =
        stroke.xs.indices.map { index ->
            PdfInkPoint(
                x = left + stroke.xs[index] * scale,
                y = sheet.height - (top + stroke.ys[index] * scale),
            )
        }
    // A repeated endpoint keeps a single tap as a visible dot in PDF viewers.
    val inkPath = if (points.size == 1) points + points.first() else points
    val argb = stroke.color
    val color =
        PdfInkColor(
            red = argb.channel(RED_SHIFT),
            green = argb.channel(GREEN_SHIFT),
            blue = argb.channel(0),
            opacity = if (stroke.brush == BrushKind.HIGHLIGHTER) HIGHLIGHTER_OPACITY else argb.channel(ALPHA_SHIFT),
        )
    return PdfExportInk(inkPath, stroke.size * scale, color)
}

private fun Int.channel(shift: Int): Double = ((this ushr shift) and COLOR_CHANNEL_MASK) / COLOR_CHANNEL_MASK.toDouble()
