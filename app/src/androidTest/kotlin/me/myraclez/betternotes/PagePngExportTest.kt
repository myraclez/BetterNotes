package me.myraclez.betternotes

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import me.myraclez.betternotes.core.model.CoverColors
import me.myraclez.betternotes.core.model.NotebookId
import me.myraclez.betternotes.core.model.PageMeta
import me.myraclez.betternotes.core.model.PaperColors
import me.myraclez.betternotes.core.model.PaperSize
import me.myraclez.betternotes.core.model.PaperTemplate
import me.myraclez.betternotes.core.storage.ImportedNotebook
import me.myraclez.betternotes.core.storage.NewNotebook
import me.myraclez.betternotes.core.storage.NotebookRepository
import me.myraclez.betternotes.core.storage.NotebookStore
import me.myraclez.betternotes.core.storage.SettingsRepository
import me.myraclez.betternotes.editor.EditorController
import me.myraclez.betternotes.pdf.PdfDocument
import me.myraclez.betternotes.pdf.PdfEngine
import me.myraclez.betternotes.pdf.PdfPageSize
import me.myraclez.betternotes.pdf.PdfPasswords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException

@RunWith(AndroidJUnit4::class)
class PagePngExportTest {
    @get:Rule val temp = TemporaryFolder(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir)

    @Test
    fun writesADecodablePngAtThePageAspectRatio() =
        withOpenPage { controller ->
            val destination = temp.newFile("notes.png")
            controller.exportCurrentPagePng(destination)

            val bitmap = checkNotNull(BitmapFactory.decodeFile(destination.path))
            try {
                assertEquals(1447, bitmap.width)
                assertEquals(2048, bitmap.height)
                assertEquals(PaperColors.CREAM, bitmap.getPixel(10, 10))
            } finally {
                bitmap.recycle()
            }
        }

    @Test
    fun rendersImportedPdfBackground() =
        withOpenPage(importPdf = true) { controller ->
            val destination = temp.newFile("import.png")
            controller.exportCurrentPagePng(destination)

            val bitmap = checkNotNull(BitmapFactory.decodeFile(destination.path))
            try {
                assertEquals(PDF_COLOR, bitmap.getPixel(300, 680))
            } finally {
                bitmap.recycle()
            }
        }

    @Test
    fun failedPublicationLeavesDestinationAndRemovesTemporaryFile() {
        val output = temp.newFolder()
        val destination = File(output, "notes.png").apply { mkdir() }
        File(destination, "keep.txt").writeText("keep")
        assertThrows(IOException::class.java) {
            withOpenPage { controller -> controller.exportCurrentPagePng(destination) }
        }
        assertEquals("keep", File(destination, "keep.txt").readText())
        assertEquals(listOf("notes.png"), output.list()?.toList())
    }

    private fun withOpenPage(
        importPdf: Boolean = false,
        test: suspend (EditorController) -> Unit,
    ) = runBlocking {
        val root = temp.newFolder()
        val repository = NotebookRepository(NotebookStore(root), Dispatchers.IO)
        val cover = CoverColors.all.first()
        val notebook =
            if (importPdf) {
                val id = NotebookId.random()
                val asset = repository.writeAsset(id, "pdf", byteArrayOf(1))
                val page = PageMeta.fromPdf(asset, 0, PaperSize.A4.width, PaperSize.A4.height)
                repository.createImported(ImportedNotebook(id, "Notes", cover, listOf(page)))
            } else {
                repository.create(NewNotebook("Notes", cover, PaperTemplate.BLANK, PaperSize.A4, PaperColors.CREAM))
            }
        withContext(Dispatchers.Main) {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
            val controller =
                EditorController(
                    notebook.notebookId,
                    repository,
                    SettingsRepository(root, Dispatchers.IO),
                    scope,
                    object : PdfEngine {
                        override suspend fun open(
                            file: File,
                            password: String?,
                        ): PdfDocument {
                            check(importPdf) { "Paper pages do not open PDFs" }
                            return SolidPdf()
                        }
                    },
                    PdfPasswords(),
                )
            try {
                controller.goToPage(0)
                test(controller)
            } finally {
                controller.close()
                scope.cancel()
            }
        }
    }

    private class SolidPdf : PdfDocument {
        override val pageCount = 1

        override fun pageSize(index: Int) = PdfPageSize(PaperSize.A4.width, PaperSize.A4.height)

        override suspend fun render(
            pageIndex: Int,
            bitmap: Bitmap,
            left: Float,
            top: Float,
            scale: Float,
        ) {
            bitmap.eraseColor(PDF_COLOR)
        }

        override fun close() = Unit
    }

    private companion object {
        const val PDF_COLOR = 0xFF3A3A3A.toInt()
    }
}
