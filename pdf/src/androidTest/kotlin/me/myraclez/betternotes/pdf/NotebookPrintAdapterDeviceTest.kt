package me.myraclez.betternotes.pdf

import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class NotebookPrintAdapterDeviceTest {
    @Test
    fun writesOnlyRequestedPagesToTheAndroidSpoolFile() =
        runBlocking {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val spool = File.createTempFile("notebook-print-", ".pdf", context.cacheDir)
            val attributes = PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.NA_LETTER).build()
            val adapter =
                NotebookPrintAdapter(context, "Notebook", 3, Dispatchers.IO) { received, ranges, output ->
                    assertEquals(attributes, received)
                    val document = PdfDocument()
                    try {
                        for (index in ranges.flatten()) {
                            val info = PdfDocument.PageInfo.Builder(100 * (index + 1), 200, index).create()
                            val page = document.startPage(info)
                            document.finishPage(page)
                        }
                        document.writeTo(output)
                    } finally {
                        document.close()
                    }
                }
            try {
                adapter.updateLayout(attributes, CancellationSignal())
                val completed = CompletableDeferred<Result<List<IntRange>>>()
                val destination = ParcelFileDescriptor.open(spool, ParcelFileDescriptor.MODE_WRITE_ONLY)
                adapter.writePages(arrayOf(PageRange(1, 2)), destination, CancellationSignal()) {
                    completed.complete(it)
                }
                assertEquals(listOf(1..2), withTimeout(10_000) { completed.await().getOrThrow() })

                val source = ParcelFileDescriptor.open(spool, ParcelFileDescriptor.MODE_READ_ONLY)
                PdfRenderer(source).use { renderer ->
                    assertEquals(2, renderer.pageCount)
                    renderer.openPage(0).use { assertEquals(200, it.width) }
                    renderer.openPage(1).use { assertEquals(300, it.width) }
                }
            } finally {
                adapter.onFinish()
                spool.delete()
            }
            Unit
        }
}
