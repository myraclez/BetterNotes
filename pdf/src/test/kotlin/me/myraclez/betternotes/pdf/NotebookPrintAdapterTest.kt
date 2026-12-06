package me.myraclez.betternotes.pdf

import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.io.OutputStream

@OptIn(ExperimentalCoroutinesApi::class)
private typealias TestPdfWriter = suspend (PrintAttributes, List<IntRange>, OutputStream) -> Unit

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class NotebookPrintAdapterTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    private val portrait = PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build()
    private val landscape =
        PrintAttributes
            .Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4.asLandscape())
            .build()

    @Test
    fun layoutChangesOnlyAfterAcceptingNewPrintAttributes() =
        runTest {
            val adapter = adapter()
            assertEquals(true, adapter.updateLayout(portrait, CancellationSignal()))
            assertEquals(false, adapter.updateLayout(portrait, CancellationSignal()))
            assertNull(adapter.updateLayout(landscape, CancellationSignal().apply { cancel() }))
            assertEquals(false, adapter.updateLayout(portrait, CancellationSignal()))
            assertEquals(true, adapter.updateLayout(landscape, CancellationSignal()))
        }

    @Test
    fun writesOnlyRequestedPagesInOrderAndClosesDescriptorBeforeReportingSuccess() =
        runTest {
            val adapter =
                adapter { attributes, ranges, output ->
                    assertEquals(landscape, attributes)
                    assertEquals(listOf(0..0, 2..4), ranges)
                    output.write("export bytes".toByteArray())
                }
            adapter.updateLayout(landscape, CancellationSignal())
            val file = temporaryFolder.newFile()
            val destination = file.openDestination()
            val descriptor = destination.fileDescriptor
            val results = mutableListOf<Result<List<IntRange>>>()
            adapter.writePages(arrayOf(PageRange(0, 0), PageRange(2, 8)), destination, CancellationSignal()) {
                assertFalse(descriptor.valid())
                results.add(it)
            }

            assertTrue(results.isEmpty())
            testScheduler.runCurrent()
            assertEquals(listOf(0..0, 2..4), results.single().getOrThrow())
            assertEquals("export bytes", file.readText())
        }

    @Test
    fun resolvesAllPagesToTheExportSelection() =
        runTest {
            val adapter = adapter { _, ranges, _ -> assertEquals(listOf(0..4), ranges) }
            adapter.updateLayout(portrait, CancellationSignal())
            val results = mutableListOf<Result<List<IntRange>>>()
            adapter.writePages(
                arrayOf(PageRange.ALL_PAGES),
                temporaryFolder.newFile().openDestination(),
                CancellationSignal(),
            ) { results.add(it) }
            testScheduler.runCurrent()
            assertEquals(listOf(0..4), results.single().getOrThrow())
        }

    @Test
    fun cancellationBeforeTheWriteRunsSkipsExportAndClosesDescriptor() =
        runTest {
            val adapter = adapter { _, _, _ -> error("Cancelled write reached the exporter") }
            adapter.updateLayout(portrait, CancellationSignal())
            val destination = temporaryFolder.newFile().openDestination()
            val descriptor = destination.fileDescriptor
            val signal = CancellationSignal()
            val results = mutableListOf<Result<List<IntRange>>>()
            adapter.writePages(arrayOf(PageRange.ALL_PAGES), destination, signal) { results.add(it) }
            signal.cancel()
            testScheduler.runCurrent()
            assertTrue(results.single().exceptionOrNull() is CancellationException)
            assertFalse(descriptor.valid())
        }

    @Test
    fun cancellationReachesTheExporterAndAllowsAnotherWrite() =
        runTest {
            var starts = 0
            val adapter =
                adapter { _, _, _ ->
                    starts++
                    if (starts == 1) awaitCancellation()
                }
            adapter.updateLayout(portrait, CancellationSignal())
            val destination = temporaryFolder.newFile().openDestination()
            val descriptor = destination.fileDescriptor
            val signal = CancellationSignal()
            val results = mutableListOf<Result<List<IntRange>>>()
            adapter.writePages(arrayOf(PageRange.ALL_PAGES), destination, signal) { results.add(it) }
            testScheduler.runCurrent()
            assertEquals(1, starts)
            signal.cancel()
            testScheduler.runCurrent()
            assertTrue(results.single().exceptionOrNull() is CancellationException)
            assertFalse(descriptor.valid())

            adapter.writePages(
                arrayOf(PageRange(2, 2)),
                temporaryFolder.newFile().openDestination(),
                CancellationSignal(),
            ) { results.add(it) }
            testScheduler.runCurrent()
            assertEquals(2, starts)
            assertEquals(listOf(2..2), results.last().getOrThrow())
        }

    @Test
    fun finishClosesAQueuedWrite() =
        runTest {
            val adapter = adapter { _, _, _ -> error("Finished adapter reached the exporter") }
            adapter.updateLayout(portrait, CancellationSignal())
            val destination = temporaryFolder.newFile().openDestination()
            val descriptor = destination.fileDescriptor
            val results = mutableListOf<Result<List<IntRange>>>()
            adapter.writePages(arrayOf(PageRange.ALL_PAGES), destination, CancellationSignal()) { results.add(it) }
            adapter.onFinish()
            testScheduler.runCurrent()
            assertTrue(results.single().exceptionOrNull() is CancellationException)
            assertFalse(descriptor.valid())
        }

    @Test
    fun exportFailureClosesDescriptorBeforeReportingFailure() =
        runTest {
            val failure = IOException("write failed")
            val adapter = adapter { _, _, _ -> throw failure }
            adapter.updateLayout(portrait, CancellationSignal())
            val destination = temporaryFolder.newFile().openDestination()
            val descriptor = destination.fileDescriptor
            val results = mutableListOf<Result<List<IntRange>>>()
            adapter.writePages(arrayOf(PageRange.ALL_PAGES), destination, CancellationSignal()) {
                assertFalse(descriptor.valid())
                results.add(it)
            }
            testScheduler.runCurrent()
            assertSame(failure, results.single().exceptionOrNull())
        }

    @Test
    fun aRangeOutsideTheExportSelectionFailsWithoutWriting() =
        runTest {
            val adapter = adapter { _, _, _ -> error("Invalid page range reached the exporter") }
            adapter.updateLayout(portrait, CancellationSignal())
            val file = temporaryFolder.newFile()
            val results = mutableListOf<Result<List<IntRange>>>()
            adapter.writePages(arrayOf(PageRange(5, 6)), file.openDestination(), CancellationSignal()) {
                results.add(it)
            }
            testScheduler.runCurrent()
            assertTrue(results.single().isFailure)
            assertEquals(0L, file.length())
        }

    private fun TestScope.adapter(export: TestPdfWriter = { _, _, _ -> }) =
        NotebookPrintAdapter(
            RuntimeEnvironment.getApplication(),
            "Notebook.pdf",
            5,
            StandardTestDispatcher(testScheduler),
            export,
        )

    private fun File.openDestination() = ParcelFileDescriptor.open(this, ParcelFileDescriptor.MODE_WRITE_ONLY)
}
