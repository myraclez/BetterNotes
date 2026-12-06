package me.myraclez.betternotes.editor

import android.graphics.Bitmap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import me.myraclez.betternotes.core.model.PageLogEntry
import me.myraclez.betternotes.core.model.PageMeta
import me.myraclez.betternotes.core.model.PdfBackground
import me.myraclez.betternotes.ink.ImageSource
import me.myraclez.betternotes.ink.PageThumbnailRenderer
import me.myraclez.betternotes.ink.PdfSource
import java.io.File
import java.io.IOException

private const val PNG_QUALITY = 100

internal class PagePngExporter(
    renderDispatcher: CoroutineDispatcher,
    private val images: ImageSource,
    private val pdfs: PdfSource,
) {
    private val lane = renderDispatcher.limitedParallelism(1)
    private val renderer by lazy { PageThumbnailRenderer() }

    suspend fun write(
        page: PageMeta,
        content: PageLogEntry,
        destination: File,
    ): Unit =
        withContext(lane) {
            val width = pagePngWidth(page.width, page.height)
            var pdfDrawn = page.pdf == null
            val pdfSource =
                object : PdfSource {
                    override fun render(
                        background: PdfBackground,
                        target: Bitmap,
                        left: Float,
                        top: Float,
                        scale: Float,
                    ): Boolean = pdfs.render(background, target, left, top, scale).also { pdfDrawn = it }
                }
            val bitmap =
                renderer.render(
                    page,
                    content.added,
                    content.addedTexts,
                    content.addedImages,
                    images,
                    width,
                    pdfSource,
                )
            try {
                if (!pdfDrawn) throw IOException("Could not render the PDF background")
                writePagePng(destination) { output ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, output)
                }
            } finally {
                bitmap.recycle()
            }
        }
}
