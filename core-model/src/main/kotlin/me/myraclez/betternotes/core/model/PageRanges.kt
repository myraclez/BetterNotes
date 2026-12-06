package me.myraclez.betternotes.core.model

/**
 * Page ranges for the PDF import and export dialogs, such as "1–3, 7, 10-12". People count pages from 1.
 * The notebook model uses indexes from 0.
 */
object PageRanges {
    private const val EN_DASH = '–'
    private val SPACED_DASH = Regex("""\s*([-–—])\s*""")
    private val PAGE_SEPARATOR = Regex("""[,;\s]+""")

    /** "1–3, 7" for pages {0, 1, 2, 6}; "" for none. Neighbouring pages are joined with an en dash. */
    fun format(selected: Set<Int>): String {
        val sorted = selected.sorted()
        if (sorted.isEmpty()) return ""
        val parts = ArrayList<String>()
        var start = sorted.first()
        var end = start
        for (index in sorted.drop(1)) {
            if (index == end + 1) {
                end = index
            } else {
                parts += part(start, end)
                start = index
                end = index
            }
        }
        parts += part(start, end)
        return parts.joinToString(", ")
    }

    private fun part(
        start: Int,
        end: Int,
    ) = if (start == end) "${start + 1}" else "${start + 1}$EN_DASH${end + 1}"

    /**
     * The pages a typed range names, or null if it cannot be read. Commas, semicolons, spaces, tabs and line breaks
     * separate parts. Ranges accept "-", "–" or "—" and can be reversed ("5-3"). Pages past `pageCount` are
     * left out. A range naming no existing page is null.
     */
    fun parse(
        text: String,
        pageCount: Int,
    ): Set<Int>? {
        val parts =
            text
                .replace(SPACED_DASH, "$1")
                .split(PAGE_SEPARATOR)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        val pages = HashSet<Int>()
        for (part in parts) {
            val bounds = part.split('-', EN_DASH, '—')
            val numbers = bounds.map { it.trim().toIntOrNull() ?: return null }
            val (from, to) =
                when (numbers.size) {
                    1 -> numbers[0] to numbers[0]
                    2 -> minOf(numbers[0], numbers[1]) to maxOf(numbers[0], numbers[1])
                    else -> return null
                }
            if (from < 1) return null
            for (page in from..minOf(to, pageCount)) pages += page - 1
        }
        return pages.ifEmpty { null }
    }
}
