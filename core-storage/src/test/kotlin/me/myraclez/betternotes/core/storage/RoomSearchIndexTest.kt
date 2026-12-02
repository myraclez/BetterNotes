package me.myraclez.betternotes.core.storage

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import me.myraclez.betternotes.core.model.CoverColors
import me.myraclez.betternotes.core.model.NotebookMeta
import me.myraclez.betternotes.core.model.PageMeta
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The search index on the real SQLite FTS4 (decision 0014). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RoomSearchIndexTest {
    private val index = RoomLibraryIndex.inMemory(ApplicationProvider.getApplicationContext())
    private val nothing = emptyList<Pair<String, String>>()

    @After
    fun close() = index.close()

    private fun notebook(id: String, title: String, modified: Long = 1, trashed: Long = 0) = NotebookMeta(
        id = id, title = title, createdAtMillis = 0, modifiedAtMillis = modified, coverColor = CoverColors.all[0],
        pages = listOf(PageMeta(id = "$id-p1"), PageMeta(id = "$id-p2")), trashedAtMillis = trashed,
    )

    private fun found(query: String) = index.search(query, 50).orEmpty().map { it.notebookId.value to it.pageId }

    @Test
    fun titlesAreFoundAndFollowRenamesAndDeletes() {
        index.put(notebook("n1", "Mathematik Übungen"), "s")
        index.put(notebook("n2", "Deutsch"), "s")

        assertEquals(listOf("n1" to ""), found("mathe"))
        index.put(notebook("n1", "Physik"), "s2")
        assertEquals(nothing, found("mathe"))
        assertEquals(listOf("n1" to ""), found("phys"))
        index.remove("n1")
        assertEquals(nothing, found("phys"))
    }

    @Test
    fun germanUmlautsCaseAndPrefixes() {
        index.put(notebook("n1", "Übungsblatt Größen"), "s")
        index.putPageTexts("n1", listOf(PageText("n1-p1", SearchText.prepare("Die Straße nach Österreich"), "1")))

        for (query in listOf("ubung", "ÜBUNG", "übungsbl", "grossen", "größen", "osterr", "Strasse", "straße")) {
            assertTrue("\"$query\" finds the notebook", found(query).isNotEmpty())
        }
        assertEquals("only word starts match", nothing, found("blatt"))
    }

    @Test
    fun pageTextIsInsertedUpdatedAndDeleted() {
        index.put(notebook("n1", "Heft"), "s")
        index.putPageTexts("n1", listOf(PageText("n1-p1", "Integral und Ableitung", "1"), PageText("n1-p2", "Vektoren", "1")))

        assertEquals(listOf("n1" to "n1-p1"), found("ableit"))
        index.putPageTexts("n1", listOf(PageText("n1-p1", "Grenzwert", "2")))
        assertEquals(nothing, found("ableit"))
        assertEquals(listOf("n1" to "n1-p1"), found("grenz"))
        index.putPageTexts("n1", listOf(PageText("n1-p1", "", "3")))
        assertEquals(nothing, found("grenz"))
        assertEquals(mapOf("n1-p1" to "3", "n1-p2" to "1"), index.pageStamps())
        index.removePages(listOf("n1-p2"))
        assertEquals(nothing, found("vektor"))
        assertEquals(mapOf("n1-p1" to "n1"), index.pageNotebooks())
    }

    @Test
    fun allWordsMustMatch() {
        index.put(notebook("n1", "Heft"), "s")
        index.putPageTexts("n1", listOf(PageText("n1-p1", "rote Äpfel", "1"), PageText("n1-p2", "grüne Äpfel", "1")))

        assertEquals(listOf("n1" to "n1-p2"), found("äpf grün"))
    }

    @Test
    fun trashedNotebooksAreLeftOut() {
        index.put(notebook("n1", "Chemie", trashed = 5), "s")
        index.put(notebook("n2", "Chemie 2"), "s")

        assertEquals(listOf("n2" to ""), found("chemie"))
    }

    @Test
    fun titlesComeFirstThenRecentlyChangedNotebooks() {
        index.put(notebook("old", "Biologie", modified = 1), "s")
        index.put(notebook("new", "Heft", modified = 9), "s")
        index.put(notebook("newer", "Heft 2", modified = 20), "s")
        index.putPageTexts("new", listOf(PageText("new-p1", "Biologie Zelle", "1")))
        index.putPageTexts("newer", listOf(PageText("newer-p1", "Biologie Genetik", "1")))

        assertEquals(listOf("old" to "", "newer" to "newer-p1", "new" to "new-p1"), found("bio"))
    }

    @Test
    fun snippetsMarkTheHits() {
        index.put(notebook("n1", "Heft"), "s")
        index.putPageTexts("n1", listOf(PageText("n1-p1", "Die Ableitung von x hoch zwei", "1")))

        val hit = index.search("ableit", 5).orEmpty().single()

        assertEquals(SearchSource.TEXT, hit.source)
        assertEquals("Die ${SearchHit.HIT_START}Ableitung${SearchHit.HIT_END} von x hoch zwei", hit.snippet)
    }

    @Test
    fun notebookSearchExcludesTitlesAndOtherNotebooksAndRefreshesForNewPdfText() = runBlocking {
        val wanted = notebook("n1", "Mathematik")
        index.put(wanted, "s")
        index.put(notebook("n2", "Other"), "s")
        index.putPageTexts("n2", listOf(PageText("n2-p1", "Mathematik", "1")))
        val updates = index.observeNotebookSearch(wanted.notebookId, "mathe").produceIn(this)
        try {
            withTimeout(5_000) {
                assertTrue(updates.receive().isEmpty())
                index.putPdfPageTexts("n1", listOf(PageText("n1-p2", "Mathematik", "2")))
                val hit = updates.receive().single()
                assertEquals("n1-p2", hit.pageId)
                assertEquals(SearchSource.PDF, hit.source)
            }
        } finally {
            updates.cancel()
        }
    }

    @Test
    fun oddQueriesNeitherThrowNorMatchEverything() {
        index.put(notebook("n1", "OR NOT AND"), "s")

        assertEquals(nothing, found("\"*()"))
        assertEquals(listOf("n1" to ""), found("OR"))
    }

    @Test
    fun rebuildingTheLibraryKeepsTitlesInStep() {
        index.put(notebook("n1", "Alt"), "s")
        index.putPageTexts("n1", listOf(PageText("n1-p1", "Seite", "1")))

        index.replaceAll(listOf(notebook("n1", "Neu") to "s2", notebook("n2", "Zweites") to "s"))

        assertEquals(nothing, found("alt"))
        assertEquals(listOf("n1" to ""), found("neu"))
        assertEquals(listOf("n2" to ""), found("zweit"))
        assertEquals("page text stays for the background check", listOf("n1" to "n1-p1"), found("seite"))
    }
}
