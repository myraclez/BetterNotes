package me.myraclez.betternotes.pdf

import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction
import java.time.LocalDate

private const val PDF_EXTENSION = ".pdf"
private const val MAX_FILENAME_BYTES = 255
private val forbiddenFilenameCharacters = Regex("""[<>:"/\\|?*\p{Cc}]""")
private val pdfSuffix = Regex("""(?:\.pdf[.\s]*)+$""", RegexOption.IGNORE_CASE)
private val reservedDeviceName = Regex("""(?:CON|PRN|AUX|NUL|COM[1-9¹²³]|LPT[1-9¹²³])""", RegexOption.IGNORE_CASE)

/** Suggested and submitted filenames for sharing or saving an exported PDF. */
object PdfExportFilename {
    fun suggest(
        notebookTitle: String,
        exportDate: LocalDate,
    ): String {
        val suffix = "_$exportDate$PDF_EXTENSION"
        val title = safeStem(notebookTitle).ifEmpty { "Notebook" }
        val portableTitle = if ('.' in title) protectDeviceName(title) else title
        return fitStem(portableTitle, MAX_FILENAME_BYTES - suffix.length) + suffix
    }

    fun resolve(
        editedName: String,
        notebookTitle: String,
        exportDate: LocalDate,
    ): String {
        val stem = safeStem(editedName.trim().replace(pdfSuffix, ""))
        if (stem.isEmpty()) return suggest(notebookTitle, exportDate)
        return fitStem(protectDeviceName(stem), MAX_FILENAME_BYTES - PDF_EXTENSION.length) + PDF_EXTENSION
    }

    private fun safeStem(name: String): String =
        name.trim().replace(forbiddenFilenameCharacters, "_").trim { it == '.' || it.isWhitespace() }

    private fun protectDeviceName(stem: String): String =
        if (reservedDeviceName.matches(stem.substringBefore('.').trimEnd())) "_$stem" else stem

    private fun fitStem(
        stem: String,
        maxBytes: Int,
    ): String {
        if (stem.toByteArray(Charsets.UTF_8).size <= maxBytes) return stem

        // The encoder stops before a code point that would cross the byte limit.
        val input = CharBuffer.wrap(stem)
        val output = ByteBuffer.allocate(maxBytes)
        Charsets.UTF_8
            .newEncoder()
            .onMalformedInput(CodingErrorAction.REPLACE)
            .encode(input, output, true)
        return stem.substring(0, input.position()).trimEnd { it == '.' || it.isWhitespace() }
    }
}
