package me.myraclez.betternotes.pdf

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private const val PDF_EXTENSION_LENGTH = 4
private const val MAX_ENTRY_NAME_BYTES = 255
private val invalidEntryCharacters = Regex("""[<>:"/\\|?*\p{Cc}]""")

/** A completed PDF and the filename selected by the export flow. */
data class PdfArchiveEntry(
    val file: File,
    val filename: String,
)

class PdfExportArchive(
    private val dispatcher: CoroutineDispatcher,
) {
    /** Writes a ZIP of completed PDFs in the supplied order. The destination directory must exist. */
    suspend fun write(
        entries: List<PdfArchiveEntry>,
        destination: File,
    ) = withContext(dispatcher) {
        require(entries.isNotEmpty())
        val target = destination.absoluteFile.toPath()
        val canonicalDestination = destination.canonicalFile
        val existingNames = mutableMapOf<String, Int>()
        val zipEntries =
            entries.map { entry ->
                ensureActive()
                require(entry.file.canonicalFile != canonicalDestination)
                entry.file to uniqueName(entry.filename, existingNames)
            }

        val temporary = Files.createTempFile(target.parent, ".pdf-export-", ".tmp")
        try {
            FileOutputStream(temporary.toFile()).use { fileOutput ->
                ZipOutputStream(fileOutput.buffered()).use { zip ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    for ((source, name) in zipEntries) {
                        ensureActive()
                        zip.putNextEntry(ZipEntry(name))
                        source.inputStream().use { input ->
                            while (true) {
                                ensureActive()
                                val count = input.read(buffer)
                                if (count < 0) break
                                zip.write(buffer, 0, count)
                            }
                        }
                        zip.closeEntry()
                    }
                    zip.finish()
                    zip.flush()
                    fileOutput.fd.sync()
                }
            }
            ensureActive()
            Files.move(temporary, target, ATOMIC_MOVE, REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(temporary)
        }
        Unit
    }

    private fun uniqueName(
        filename: String,
        nextSuffixByName: MutableMap<String, Int>,
    ): String {
        require(filename.endsWith(".pdf", ignoreCase = true) && filename.length > PDF_EXTENSION_LENGTH)
        require(!invalidEntryCharacters.containsMatchIn(filename))
        require(filename.toByteArray(Charsets.UTF_8).size <= MAX_ENTRY_NAME_BYTES)

        val key = filename.lowercase()
        var index = nextSuffixByName.putIfAbsent(key, 2) ?: return filename
        val stem = filename.dropLast(PDF_EXTENSION_LENGTH)
        while (true) {
            val suffix = " ($index).pdf"
            val name = fitStem(stem, MAX_ENTRY_NAME_BYTES - suffix.length) + suffix
            if (nextSuffixByName.putIfAbsent(name.lowercase(), 2) == null) {
                nextSuffixByName[key] = index + 1
                return name
            }
            index++
        }
    }

    private fun fitStem(
        stem: String,
        maxBytes: Int,
    ): String {
        var end = stem.length
        while (stem.substring(0, end).toByteArray(Charsets.UTF_8).size > maxBytes) {
            end = stem.offsetByCodePoints(end, -1)
        }
        return stem.substring(0, end)
    }
}
