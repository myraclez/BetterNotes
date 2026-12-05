package me.myraclez.betternotes.core.storage

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import me.myraclez.betternotes.core.model.CoverColors
import me.myraclez.betternotes.core.model.NotebookMeta
import me.myraclez.betternotes.core.model.PageMeta
import me.myraclez.betternotes.core.model.PdfBackground
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTimedValue

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LibrarySearchTimingTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val index = RoomLibraryIndex(ApplicationProvider.getApplicationContext())

    @After
    fun closeIndex() = index.close()

    @Test
    fun firstLibraryResultsFromAThousandNotebooks() =
        runBlocking {
            val notebooks = withContext(Dispatchers.IO) { seedIndex(index) }
            val repository = NotebookRepository(NotebookStore(temporaryFolder.root), Dispatchers.IO, search = index)

            val (hits, elapsed) = measureTimedValue { repository.search("ableit") }
            val pageCount = notebooks.sumOf { it.pages.size }
            println(
                "First library search of ${notebooks.size} notebooks and $pageCount pages took $elapsed on the host.",
            )

            assertEquals(NotebookRepository.SEARCH_LIMIT, hits.size)
            val newest = notebooks.last()
            val first = hits.first()
            assertEquals(newest.notebookId, first.notebookId)
            assertEquals(newest.pages.first().id, first.pageId)
            assertEquals(SearchSource.TEXT, first.source)
            assertTrue(first.snippet.contains("${SearchHit.HIT_START}Ableitung${SearchHit.HIT_END}"))

            val pdfHit = repository.search("prismenschnitt").single()
            assertEquals(newest.pages.last().id, pdfHit.pageId)
            assertEquals(SearchSource.PDF, pdfHit.source)

            // Catch host stalls with the previous test's loose bound. M2-T15 measures the tablet target.
            assertTrue("First host search took $elapsed", elapsed < 1.seconds)
            assertEquals(NOTEBOOK_COUNT, withContext(Dispatchers.IO) { index.stamps().size })
        }
}

private const val NOTEBOOK_COUNT = 1_000
private const val MIN_PAGES = 8
private const val PAGE_COUNT_VARIATIONS = 9
private const val NOTEBOOKS_PER_BATCH = 25
private const val PDF_NOTEBOOK_INTERVAL = 10
private const val PDF_PAGES_PER_IMPORT = 2
private const val FIXTURE_STAMP = "synthetic"

private fun seedIndex(index: RoomLibraryIndex): List<NotebookMeta> {
    val notebooks = (1..NOTEBOOK_COUNT).map(::syntheticNotebook)
    index.replaceAll(notebooks.map { it to FIXTURE_STAMP })

    // Fresh rows can be inserted in batches. The production update path first scans FTS for old page rows.
    val search = index.database().search()
    notebooks.withIndex().chunked(NOTEBOOKS_PER_BATCH).forEach { batch ->
        search.insert(batch.flatMap { (position, notebook) -> indexedPages(notebook, position + 1) })
    }
    return notebooks
}

private fun syntheticNotebook(number: Int): NotebookMeta {
    val topic = topicFor(number)
    val pageCount = MIN_PAGES + (number - 1) % PAGE_COUNT_VARIATIONS
    val importedPages = if (number % PDF_NOTEBOOK_INTERVAL == 0) PDF_PAGES_PER_IMPORT else 0
    val firstImportedPage = pageCount - importedPages
    return NotebookMeta(
        id = "notes-$number",
        title = "${topic.title} · Unit $number",
        createdAtMillis = number.toLong(),
        modifiedAtMillis = number.toLong(),
        coverColor = CoverColors.all.first(),
        pages =
            List(pageCount) { page ->
                val background =
                    if (page >= firstImportedPage) {
                        PdfBackground("course-handout.pdf", page - firstImportedPage)
                    } else {
                        null
                    }
                PageMeta(id = "notes-$number-page-${page + 1}", pdf = background)
            },
    )
}

private fun indexedPages(
    notebook: NotebookMeta,
    number: Int,
): List<SearchRow> {
    val topic = topicFor(number)
    return notebook.pages.mapIndexed { pageIndex, page ->
        val samplePdfPage = number == NOTEBOOK_COUNT && pageIndex == notebook.pages.lastIndex
        val text = studyNotes(topic, number, pageIndex, samplePdfPage)
        val source = if (page.isPdfPage) SearchSource.PDF else SearchSource.TEXT
        SearchRow(notebookId = notebook.id, pageId = page.id, source = source.code, text = SearchText.prepare(text))
    }
}

private fun studyNotes(
    topic: Topic,
    notebook: Int,
    page: Int,
    samplePdfPage: Boolean,
): String =
    buildString {
        appendLine("${topic.title} · Unit $notebook · Exercise ${page + 1}")
        if (topic == Topic.CALCULUS && page == 0) {
            appendLine("Die Ableitung gibt die Steigung des Graphen an der gewählten Stelle an.")
        }
        if (samplePdfPage) {
            appendLine("Ein waagerechter Prismenschnitt hat die gleiche Grundfläche wie das Prisma.")
        }
        appendLine(topic.notes.trimIndent())
        repeat(1 + page % reviewNotes.size) { offset ->
            appendLine(reviewNotes[(notebook + page + offset) % reviewNotes.size])
        }
    }

private fun topicFor(number: Int) = Topic.entries[(number - 1) % Topic.entries.size]

private enum class Topic(
    val title: String,
    val notes: String,
) {
    ECOLOGY(
        "Ecology",
        """
        Compare the groups growing near the stream with the groups further from the water. Start by counting the
        species in each square, then record how many individuals belong to each species. The same number of squares
        was sampled at both sites. Rain after the first visit may have changed the moisture readings. Use the field
        diagrams to check the plot boundaries before comparing the two site summaries.
        """,
    ),
    HISTORY(
        "Local history",
        """
        The earlier map shows a road across the river and a cluster of houses near the market. By the time the rail
        station opened, workshops and warehouses occupied the land beside the road. Compare the dates printed in the
        two map legends before drawing a conclusion about when the town expanded. The newspaper describes what was
        planned at the time, so use the later survey to establish what was actually built.
        """,
    ),
    PHYSICS(
        "Physik",
        """
        Bei der Versuchsauswertung wird zuerst geprüft, ob alle Werte in denselben Einheiten vorliegen. Trage die
        Zeit auf der waagerechten Achse und den zurückgelegten Weg auf der senkrechten Achse ein. Die Messpunkte
        liegen wegen der Reaktionszeit beim Starten der Uhr nicht genau auf einer Geraden. Vergleiche die ersten
        drei Messreihen und erkläre, warum mehrere Wiederholungen für einen verlässlichen Mittelwert nötig sind.
        """,
    ),
    CALCULUS(
        "Analysis",
        """
        Skizziere die Funktion zuerst anhand der Nullstellen und des Schnittpunkts mit der senkrechten Achse.
        Wähle dann Punkte links und rechts vom Hochpunkt und berechne jeweils die Steigung der Verbindungsgeraden.
        Überprüfe am gezeichneten Graphen, ob das Vorzeichen zum beobachteten Verlauf passt. Notiere auch das
        Intervall, in dem das Modell verwendet wird, und begründe, warum eine Fortsetzung außerhalb des Intervalls
        in der Anwendungsaufgabe keine sinnvolle Aussage liefert.
        """,
    ),
}

private val reviewNotes =
    listOf(
        "Before the next session, compare the diagram with the table and flag any units that changed between rows.",
        "Write down the assumption used in the example, then find a counterexample and explain which step it affects.",
        "Lies die Randbemerkungen zum Beispiel noch einmal und schreibe die wichtigsten Schritte " +
            "in eigenen Worten auf.",
        "Prüfe am Ende, welche Beobachtungen den Schluss stützen und welche Fragen bei der nächsten Stunde offen sind.",
    )
