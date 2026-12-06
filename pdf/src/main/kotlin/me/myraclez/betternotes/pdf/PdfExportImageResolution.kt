package me.myraclez.betternotes.pdf

import kotlin.math.floor

internal data class ImagePixelSize(
    val width: Int,
    val height: Int,
)

/** Sizes an embedded picture after the export layout has placed it on the PDF page. */
internal object PdfExportImageResolution {
    private const val POINTS_PER_INCH = 72.0
    private const val NORMAL_DPI = 150.0

    fun targetSize(
        source: ImagePixelSize,
        widthPoints: Double,
        heightPoints: Double,
        highQuality: Boolean,
    ): ImagePixelSize {
        require(source.width > 0 && source.height > 0)
        require(widthPoints.isFinite() && widthPoints > 0)
        require(heightPoints.isFinite() && heightPoints > 0)
        if (highQuality) return source

        val scale =
            minOf(
                1.0,
                widthPoints / POINTS_PER_INCH * NORMAL_DPI / source.width,
                heightPoints / POINTS_PER_INCH * NORMAL_DPI / source.height,
            )
        return ImagePixelSize(
            floor(source.width * scale).toInt().coerceAtLeast(1),
            floor(source.height * scale).toInt().coerceAtLeast(1),
        )
    }
}
