package me.myraclez.betternotes.ink

import android.graphics.Canvas
import android.graphics.Paint
import me.myraclez.betternotes.core.model.PageMeta
import me.myraclez.betternotes.core.model.PaperColors
import me.myraclez.betternotes.core.model.PaperGeometry
import me.myraclez.betternotes.core.model.PaperTemplate

/** Draws a page's paper and pattern in page units. The caller sets the page-to-view transform on the canvas. */
class PaperPainter {
    private val paperPaint = Paint().apply { style = Paint.Style.FILL }
    private val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = PaperGeometry.RULE_WIDTH
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    /** Rule width in page units. Thumbnails raise it so lines stay visible when the page is drawn small. */
    var lineWidth: Float
        get() = rulePaint.strokeWidth
        set(value) {
            rulePaint.strokeWidth = value
        }

    /** Draws only the part of the pattern inside the given page-unit clip, so partial redraws stay cheap. */
    fun draw(canvas: Canvas, page: PageMeta, clipLeft: Float, clipTop: Float, clipRight: Float, clipBottom: Float) {
        paperPaint.color = page.paperColor
        val left = maxOf(0f, clipLeft)
        val top = maxOf(0f, clipTop)
        val right = minOf(page.width, clipRight)
        val bottom = minOf(page.height, clipBottom)
        if (right <= left || bottom <= top) return
        canvas.drawRect(left, top, right, bottom, paperPaint)
        val ruleColor = PaperColors.ruleColorFor(page.paperColor)
        rulePaint.color = ruleColor
        dotPaint.color = ruleColor
        when (page.template) {
            PaperTemplate.BLANK -> Unit
            PaperTemplate.RULED -> {
                var y = PaperGeometry.TOP_MARGIN
                while (y < page.height) {
                    if (y in top..bottom) canvas.drawLine(left, y, right, y, rulePaint)
                    y += PaperGeometry.LINE_SPACING
                }
            }
            PaperTemplate.GRID -> {
                val step = PaperGeometry.GRID_SPACING
                var y = firstLine(top, step)
                while (y <= bottom) {
                    canvas.drawLine(left, y, right, y, rulePaint)
                    y += step
                }
                var x = firstLine(left, step)
                while (x <= right) {
                    canvas.drawLine(x, top, x, bottom, rulePaint)
                    x += step
                }
            }
            PaperTemplate.DOTTED -> {
                val step = PaperGeometry.DOT_SPACING
                var y = firstLine(top, step)
                while (y <= bottom) {
                    var x = firstLine(left, step)
                    while (x <= right) {
                        canvas.drawCircle(x, y, PaperGeometry.DOT_RADIUS, dotPaint)
                        x += step
                    }
                    y += step
                }
            }
        }
    }

    private fun firstLine(from: Float, step: Float): Float = (kotlin.math.ceil(from / step) * step).coerceAtLeast(step)
}
