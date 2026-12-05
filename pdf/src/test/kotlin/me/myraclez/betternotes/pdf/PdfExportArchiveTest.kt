package me.myraclez.betternotes.pdf

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileNotFoundException
import java.util.zip.ZipFile

class PdfExportArchiveTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun keepsSelectionOrderAndPreservesTheBytesOfEachPdf() =
        runTest {
            val first = folder.newFile("first.pdf").apply { writeBytes(ByteArray(20_000) { it.toByte() }) }
            val second = folder.newFile("second.pdf").apply { writeText("%PDF-1.7") }
            val target = File(folder.root, "export.zip")
            val writer = PdfExportArchive(StandardTestDispatcher(testScheduler))

            writer.write(listOf(PdfArchiveEntry(second, "Grüße.pdf"), PdfArchiveEntry(first, "First.pdf")), target)

            ZipFile(target).use { zip ->
                val entries = zip.entries().toList()
                assertEquals(listOf("Grüße.pdf", "First.pdf"), entries.map { it.name })
                assertArrayEquals(second.readBytes(), zip.getInputStream(entries[0]).use { it.readBytes() })
                assertArrayEquals(first.readBytes(), zip.getInputStream(entries[1]).use { it.readBytes() })
            }
        }

    @Test
    fun givesRepeatedNamesDistinctEntriesEvenWhenAnEmittedNameAlreadyExists() =
        runTest {
            val source = folder.newFile("source.pdf")
            val target = File(folder.root, "export.zip")
            val writer = PdfExportArchive(StandardTestDispatcher(testScheduler))
            val names = listOf("Notes (2).pdf", "Notes.pdf", "notes.PDF", "Notes.pdf")

            writer.write(names.map { PdfArchiveEntry(source, it) }, target)

            assertEquals(listOf("Notes (2).pdf", "Notes.pdf", "notes (3).pdf", "Notes (4).pdf"), entryNames(target))
        }

    @Test
    fun fitsACollisionSuffixWithoutSplittingUnicode() =
        runTest {
            val source = folder.newFile("source.pdf")
            val target = File(folder.root, "export.zip")
            val writer = PdfExportArchive(StandardTestDispatcher(testScheduler))
            val filename = "🙂".repeat(62) + ".pdf"
            val entry = PdfArchiveEntry(source, filename)

            writer.write(listOf(entry, entry), target)

            assertEquals(listOf(filename, "🙂".repeat(61) + " (2).pdf"), entryNames(target))
        }

    @Test
    fun rejectsNamesThatContainAPath() =
        runTest {
            val source = folder.newFile("source.pdf")
            val target = File(folder.root, "export.zip")
            val writer = PdfExportArchive(StandardTestDispatcher(testScheduler))

            for (name in listOf("../outside.pdf", "/outside.pdf", "..\\outside.pdf", "C:outside.pdf")) {
                val result = runCatching { writer.write(listOf(PdfArchiveEntry(source, name)), target) }
                assertTrue(result.exceptionOrNull() is IllegalArgumentException)
            }
            assertFalse(target.exists())
            assertEquals(listOf("source.pdf"), folder.root.list()?.toList())
        }

    @Test
    fun removesPartialZipAndKeepsExistingDestinationWhenASourceIsMissing() =
        runTest {
            val source = folder.newFile("source.pdf").apply { writeText("%PDF-1.7") }
            val missing = File(folder.root, "missing.pdf")
            val target = folder.newFile("export.zip").apply { writeText("existing archive") }
            val writer = PdfExportArchive(StandardTestDispatcher(testScheduler))

            val result =
                runCatching {
                    val entries = listOf(PdfArchiveEntry(source, "First.pdf"), PdfArchiveEntry(missing, "Second.pdf"))
                    writer.write(entries, target)
                }

            assertTrue(result.exceptionOrNull() is FileNotFoundException)
            assertEquals("existing archive", target.readText())
            assertEquals(setOf("source.pdf", "export.zip"), folder.root.list()?.toSet())
        }

    @Test
    fun replacesTheDestinationAfterACompleteWrite() =
        runTest {
            val source = folder.newFile("source.pdf").apply { writeText("%PDF-1.7") }
            val target = folder.newFile("export.zip").apply { writeText("existing archive") }
            val writer = PdfExportArchive(StandardTestDispatcher(testScheduler))

            writer.write(listOf(PdfArchiveEntry(source, "New.pdf")), target)

            assertEquals(listOf("New.pdf"), entryNames(target))
            assertEquals("%PDF-1.7", source.readText())
        }

    @Test
    fun rejectsADestinationThatIsAnInput() =
        runTest {
            val source = folder.newFile("source.pdf").apply { writeText("%PDF-1.7") }
            val writer = PdfExportArchive(StandardTestDispatcher(testScheduler))

            val result = runCatching { writer.write(listOf(PdfArchiveEntry(source, "Notes.pdf")), source) }

            assertTrue(result.exceptionOrNull() is IllegalArgumentException)
            assertEquals("%PDF-1.7", source.readText())
        }

    @Test
    fun cancelledWorkDoesNotPublishAnArchive() =
        runTest {
            val source = folder.newFile("source.pdf")
            val target = File(folder.root, "export.zip")
            val writer = PdfExportArchive(StandardTestDispatcher(testScheduler))

            val job =
                launch(start = CoroutineStart.UNDISPATCHED) {
                    writer.write(listOf(PdfArchiveEntry(source, "Notes.pdf")), target)
                }
            job.cancel()
            job.join()

            assertFalse(target.exists())
            assertEquals(listOf("source.pdf"), folder.root.list()?.toList())
        }

    private fun entryNames(file: File): List<String> =
        ZipFile(file).use { zip ->
            zip.entries().toList().map { it.name }
        }
}
