package me.myraclez.betternotes.pdf

private val openableSchemes = setOf("http", "https", "mailto")

/** Address used by the editor and export writer. A bare www address is common in imported PDFs. */
fun openablePdfAddress(address: String): String? {
    val trimmed = address.trim()
    if (trimmed.any { it.isWhitespace() || it.isISOControl() }) return null
    if (trimmed.startsWith("www.", ignoreCase = true)) return "https://$trimmed"
    val scheme = trimmed.substringBefore(':', missingDelimiterValue = "").lowercase()
    val rest = trimmed.substringAfter(':', missingDelimiterValue = "")
    return trimmed.takeIf { scheme in openableSchemes && rest.isNotEmpty() }
}
