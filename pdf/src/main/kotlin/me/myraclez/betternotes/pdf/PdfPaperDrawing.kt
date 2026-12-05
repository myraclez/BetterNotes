package me.myraclez.betternotes.pdf

import me.myraclez.betternotes.core.model.PageMeta
import me.myraclez.betternotes.core.model.PaperColors
import me.myraclez.betternotes.core.model.PaperGeometry
import me.myraclez.betternotes.core.model.PaperTemplate
import kotlin.math.ceil

/**
 * Receives vector marks in notebook page points (top-left origin). The writer applies the same placement
 * as it does to the ink and clips all marks to the source page bounds.
 */
interface PdfPaperDrawing {
    fun fillPage(
        width: Float,
        height: Float,
        color: Int,
    )

    fun line(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        width: Float,
        color: Int,
    )

    fun dot(
        x: Float,
        y: Float,
        radius: Float,
        color: Int,
    )
}

/**
 * Emits the native paper color and pattern. With backgrounds off, emits only a white page.
 * When an imported PDF is kept as the background, the writer supplies that original page separately.
 */
fun drawPdfPaperBackground(
    page: PageMeta,
    includeBackground: Boolean,
    drawing: PdfPaperDrawing,
) {
    require(page.width.isFinite() && page.height.isFinite() && page.width > 0f && page.height > 0f)
    if (includeBackground && page.isPdfPage) return

    drawing.fillPage(page.width, page.height, if (includeBackground) page.paperColor else PaperColors.WHITE)
    if (!includeBackground) return

    val ruleColor = PaperColors.ruleColorFor(page.paperColor)
    val ruleWidth = PaperGeometry.RULE_WIDTH
    when (page.template) {
        PaperTemplate.BLANK -> {
            Unit
        }

        PaperTemplate.RULED -> {
            val ruledHeight = page.height.toDouble() - PaperGeometry.TOP_MARGIN
            val ruleCount = ceil(ruledHeight / PaperGeometry.LINE_SPACING).toInt()
            for (index in 0 until ruleCount) {
                val y = PaperGeometry.TOP_MARGIN + index * PaperGeometry.LINE_SPACING
                drawing.line(0f, y, page.width, y, ruleWidth, ruleColor)
            }
        }

        PaperTemplate.GRID -> {
            forEachPosition(page.height, PaperGeometry.GRID_SPACING) { y ->
                drawing.line(0f, y, page.width, y, ruleWidth, ruleColor)
            }
            forEachPosition(page.width, PaperGeometry.GRID_SPACING) { x ->
                drawing.line(x, 0f, x, page.height, ruleWidth, ruleColor)
            }
        }

        PaperTemplate.DOTTED -> {
            forEachPosition(page.height, PaperGeometry.DOT_SPACING) { y ->
                forEachPosition(page.width, PaperGeometry.DOT_SPACING) { x ->
                    drawing.dot(x, y, PaperGeometry.DOT_RADIUS, ruleColor)
                }
            }
        }
    }
}

private inline fun forEachPosition(
    limit: Float,
    spacing: Float,
    draw: (Float) -> Unit,
) {
    for (index in 1..(limit.toDouble() / spacing).toInt()) {
        draw(index * spacing)
    }
}
