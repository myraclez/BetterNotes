package me.myraclez.betternotes.pdf

import org.junit.Assert.assertEquals
import org.junit.Test

class PdfExportImageResolutionTest {
    @Test
    fun normalQualityUses150PixelsPerInchAtFinalSize() {
        val size = PdfExportImageResolution.targetSize(ImagePixelSize(2400, 1200), 288.0, 144.0, false)
        assertEquals(ImagePixelSize(600, 300), size)
    }

    @Test
    fun normalQualityUsesTheTighterAxisWithOneScale() {
        val size = PdfExportImageResolution.targetSize(ImagePixelSize(900, 600), 288.0, 72.0, false)
        assertEquals(ImagePixelSize(225, 150), size)
    }

    @Test
    fun normalQualityNeverUpscales() {
        val source = ImagePixelSize(90, 60)
        assertEquals(source, PdfExportImageResolution.targetSize(source, 144.0, 96.0, false))
    }

    @Test
    fun highQualityKeepsSourcePixels() {
        val source = ImagePixelSize(2400, 1200)
        assertEquals(source, PdfExportImageResolution.targetSize(source, 72.0, 36.0, true))
    }

    @Test
    fun normalQualityRoundsDownAndKeepsAtLeastOnePixelPerAxis() {
        val source = ImagePixelSize(900, 1)
        assertEquals(ImagePixelSize(10, 1), PdfExportImageResolution.targetSize(source, 5.1, 1.0, false))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonFinitePlacement() {
        PdfExportImageResolution.targetSize(ImagePixelSize(900, 600), Double.POSITIVE_INFINITY, 72.0, false)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsEmptySource() {
        PdfExportImageResolution.targetSize(ImagePixelSize(0, 600), 144.0, 72.0, true)
    }
}
