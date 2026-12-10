package me.myraclez.betternotes.core.storage

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.runTest
import me.myraclez.betternotes.core.model.AppSettings
import me.myraclez.betternotes.core.model.BrushKind
import me.myraclez.betternotes.core.model.CoverColors
import me.myraclez.betternotes.core.model.EraserMode
import me.myraclez.betternotes.core.model.NotebookId
import me.myraclez.betternotes.core.model.PageLogEntry
import me.myraclez.betternotes.core.model.PageMeta
import me.myraclez.betternotes.core.model.PaperColors
import me.myraclez.betternotes.core.model.PaperSize
import me.myraclez.betternotes.core.model.PaperTemplate
import me.myraclez.betternotes.core.model.StrokeRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class NotebookRepositoryTest {
    @get:Rule
    val temp = TemporaryFolder()

    private var now = 1_000L

    private fun repository(dispatcher: TestDispatcher) = NotebookRepository(NotebookStore(temp.root), dispatcher) { now }

    private val request = NewNotebook("Deutsch", CoverColors.all[0], PaperTemplate.RULED, PaperSize.A4, PaperColors.CREAM)

    private fun stroke(id: Long) = StrokeRecord(id, BrushKind.FOUNTAIN_PEN, 0, 2f, floatArrayOf(0f, 1f), floatArrayOf(0f, 1f), intArrayOf(0, 1))

    @Test
    fun createdNotebookSurvivesReload() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val created = repository(dispatcher).create(request)

        val reloaded = repository(dispatcher).apply { load() }

        assertEquals(listOf(created), reloaded.notebooks.value)
        assertEquals(1, created.pages.size)
        assertEquals("Deutsch", created.title)
    }

    @Test
    fun blankTitleBecomesUntitled() = runTest {
        val created = repository(StandardTestDispatcher(testScheduler)).create(request.copy(title = "   "))

        assertEquals(NotebookRepository.DEFAULT_TITLE, created.title)
    }

    @Test
    fun strokesAppendedToAPageReloadIntoContent() = runTest {
        val repository = repository(StandardTestDispatcher(testScheduler))
        val notebook = repository.create(request)
        val page = notebook.pages.single().pageId

        repository.appendToPage(notebook.notebookId, page, PageLogEntry(added = listOf(stroke(1), stroke(2))))
        repository.appendToPage(notebook.notebookId, page, PageLogEntry(removedIds = longArrayOf(1)))

        assertEquals(listOf(2L), repository.readPage(notebook.notebookId, page).strokes.map { it.id })
    }

    @Test
    fun trashAndRestoreKeepTheFiles() = runTest {
        val repository = repository(StandardTestDispatcher(testScheduler))
        val notebook = repository.create(request)

        now = 5_000
        assertTrue(requireNotNull(repository.moveToTrash(notebook.notebookId)).isTrashed)
        assertFalse(requireNotNull(repository.restore(notebook.notebookId)).isTrashed)
        assertTrue(File(temp.root, "notebooks/${notebook.id}/notebook.pb").exists())
    }

    @Test
    fun deletePermanentlyRemovesThePackage() = runTest {
        val repository = repository(StandardTestDispatcher(testScheduler))
        val notebook = repository.create(request)

        repository.deletePermanently(notebook.notebookId)

        assertTrue(repository.notebooks.value.isEmpty())
        assertFalse(File(temp.root, "notebooks/${notebook.id}").exists())
    }

    @Test
    fun pagesCanBeAddedMovedAndDeletedButNeverTheLastOne() = runTest {
        val repository = repository(StandardTestDispatcher(testScheduler))
        val notebook = repository.create(request)
        val first = notebook.pages.single()
        val second = PageMeta(id = "second")

        repository.addPage(notebook.notebookId, 1, second)
        repository.movePage(notebook.notebookId, 1, 0)
        assertEquals(listOf("second", first.id), repository.find(notebook.notebookId)?.pages?.map { it.id })

        repository.deletePage(notebook.notebookId, second.pageId)
        repository.deletePage(notebook.notebookId, first.pageId)
        assertEquals(listOf(first.id), repository.find(notebook.notebookId)?.pages?.map { it.id })
    }

    @Test
    fun editsUpdateModifiedTimeButFavoriteDoesNot() = runTest {
        val repository = repository(StandardTestDispatcher(testScheduler))
        val notebook = repository.create(request)

        now = 2_000
        val favorite = requireNotNull(repository.setFavorite(notebook.notebookId, true))
        assertEquals(1_000L, favorite.modifiedAtMillis)

        now = 3_000
        val renamed = requireNotNull(repository.rename(notebook.notebookId, "Latein"))
        assertEquals(3_000L, renamed.modifiedAtMillis)
        assertEquals("Latein", renamed.title)
    }

    @Test
    fun changingAnImportedCoverPersistsWithoutChangingItsPagesOrAssets() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val repository = repository(dispatcher)
            val id = NotebookId.random()
            val coverBytes = byteArrayOf(1, 2, 3)
            val cover = repository.writeAsset(id, "png", coverBytes)
            val pdf = repository.writeAsset(id, "pdf", byteArrayOf(4, 5, 6))
            val page = PageMeta.fromPdf(pdf, 0, 595f, 842f)
            val color = CoverColors.all[3]
            val request = ImportedNotebook(id, "Lecture", color, listOf(page), coverImage = cover)
            val notebook = repository.createImported(request)

            now = 2_000L
            assertTrue(repository.changeCover(id, color))

            val expected = notebook.copy(coverImage = "", modifiedAtMillis = now)
            assertEquals(expected, repository.find(id))
            assertEquals(expected, repository(dispatcher).apply { load() }.find(id))
            assertTrue(coverBytes.contentEquals(repository.assetFile(id, cover).readBytes()))
            assertTrue(repository.assetFile(id, pdf).isFile)
        }

    @Test
    fun changingTheCoverOfATrashedNotebookIsIgnored() =
        runTest {
            val repository = repository(StandardTestDispatcher(testScheduler))
            val notebook = repository.create(request)
            repository.moveToTrash(notebook.notebookId)

            assertFalse(repository.changeCover(notebook.notebookId, CoverColors.all[3]))

            assertEquals(notebook.coverColor, repository.find(notebook.notebookId)?.coverColor)
        }

    @Test
    fun duplicateCopiesPagesWithNewIds() = runTest {
        val repository = repository(StandardTestDispatcher(testScheduler))
        val notebook = repository.create(request)
        val page = notebook.pages.single().pageId
        repository.appendToPage(notebook.notebookId, page, PageLogEntry(added = listOf(stroke(7))))

        val copy = assertNotNullAndGet(repository.duplicate(notebook.notebookId))

        val copyPage = copy.pages.single().pageId
        assertTrue(copyPage != page)
        assertEquals(listOf(7L), repository.readPage(copy.notebookId, copyPage).strokes.map { it.id })
    }

    @Test
    fun damagedMetaIsSkippedNotDeleted() = runTest {
        val repository = repository(StandardTestDispatcher(testScheduler))
        repository.create(request)
        val broken = File(temp.root, "notebooks/broken").apply { mkdirs() }
        File(broken, "notebook.pb").writeBytes(byteArrayOf(0x7F, 0x7F, 0x7F))

        val reloaded = repository(StandardTestDispatcher(testScheduler)).apply { load() }

        assertEquals(1, reloaded.notebooks.value.size)
        assertTrue(broken.exists())
    }

    @Test
    fun settingsSaveAndReload() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        SettingsRepository(temp.root, dispatcher).apply {
            load()
            update { it.copy(eraserMode = EraserMode.PRECISE, startAnimation = false) }
        }

        val reloaded = SettingsRepository(temp.root, dispatcher).apply { load() }.settings.value

        assertEquals(EraserMode.PRECISE, reloaded.eraserMode)
        assertFalse(reloaded.startAnimation)
        assertEquals(AppSettings().primaryColor, reloaded.primaryColor)
    }

    private fun <T> assertNotNullAndGet(value: T?): T {
        assertNotNull(value)
        return requireNotNull(value)
    }

    @Test
    fun pageStampChangesWhenThePageChanges() = runTest {
        val repository = repository(StandardTestDispatcher(testScheduler))
        val notebook = repository.create(request)
        val page = notebook.pages.single().pageId

        val empty = repository.pageStamp(notebook.notebookId, page)
        repository.appendToPage(notebook.notebookId, page, PageLogEntry(added = listOf(stroke(1))))
        val written = repository.pageStamp(notebook.notebookId, page)

        assertFalse(empty == written)
        assertEquals(written, repository.pageStamp(notebook.notebookId, page))
    }

    @Test
    fun thumbnailIsFoundOnlyUnderItsKeyAndReplacesOlderOnes() = runTest {
        val repository = repository(StandardTestDispatcher(testScheduler))
        val notebook = repository.create(request)
        val id = notebook.notebookId
        val page = notebook.pages.single().pageId

        repository.writeThumbnail(id, page, "old-1", byteArrayOf(1))
        repository.writeThumbnail(id, page, "new-2", byteArrayOf(2))

        assertEquals(null, repository.readThumbnail(id, page, "old-1"))
        assertEquals(listOf<Byte>(2), repository.readThumbnail(id, page, "new-2")?.toList())
        assertEquals(1, File(temp.root, "notebooks/${notebook.id}/thumbs").listFiles()?.size)
    }

    @Test
    fun deletingAPageDeletesItsThumbnail() = runTest {
        val repository = repository(StandardTestDispatcher(testScheduler))
        val notebook = repository.create(request)
        val id = notebook.notebookId
        val first = notebook.pages.single()
        repository.addPage(id, 1, PageMeta.new(PaperTemplate.BLANK, PaperSize.A4, PaperColors.WHITE))
        repository.writeThumbnail(id, first.pageId, "k-1", byteArrayOf(1))

        repository.deletePage(id, first.pageId)

        assertEquals(null, repository.readThumbnail(id, first.pageId, "k-1"))
    }

    @Test
    fun importedAssetIsStoredUnchangedOnceByContent() = runTest {
        val repository = repository(StandardTestDispatcher(testScheduler))
        val id = repository.create(request).notebookId
        val bytes = ByteArray(200_000) { (it * 31).toByte() }

        val first = repository.importAsset(id, "jpg") { bytes.inputStream() }
        val second = repository.importAsset(id, "jpg") { bytes.inputStream() }

        assertEquals(first, second)
        assertTrue(first.matches(Regex("""[0-9a-f]{64}\.jpg""")))
        assertTrue(bytes.contentEquals(repository.assetFile(id, first).readBytes()))
        assertEquals(1, File(temp.root, "notebooks/${id.value}/assets").listFiles()?.size)
    }

    @Test
    fun duplicatedNotebookKeepsItsAssets() = runTest {
        val repository = repository(StandardTestDispatcher(testScheduler))
        val notebook = repository.create(request)
        val name = repository.importAsset(notebook.notebookId, "png") { byteArrayOf(1, 2, 3).inputStream() }

        val copy = requireNotNull(repository.duplicate(notebook.notebookId))

        assertTrue(byteArrayOf(1, 2, 3).contentEquals(repository.assetFile(copy.notebookId, name).readBytes()))
    }

    @Test(expected = IllegalArgumentException::class)
    fun assetNamesCannotLeaveTheFolder() {
        NotebookStore(temp.root).assetFile(me.myraclez.betternotes.core.model.NotebookId("x"), "../notebook.pb")
    }

    @Test
    fun foldersAndFilingSurviveReload() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repository = repository(dispatcher)
        val school = repository.createFolder(" School ", "")
        val maths = repository.createFolder("", school.id)
        val notebook = repository.create(request.copy(folderId = maths.id))
        val loose = repository.create(request)
        now = 9_000
        repository.moveToFolder(loose.notebookId, school.id)

        val reloaded = repository(dispatcher).apply { load() }

        assertEquals(listOf("School", NotebookRepository.DEFAULT_FOLDER_NAME), reloaded.folders.value.map { it.name })
        assertEquals(maths.id, reloaded.find(notebook.notebookId)?.folderId)
        assertEquals(school.id, reloaded.find(loose.notebookId)?.folderId)
        assertEquals("moving is not an edit", loose.modifiedAtMillis, reloaded.find(loose.notebookId)?.modifiedAtMillis)
    }

    @Test
    fun renamingAFolderKeepsBlankNamesOut() = runTest {
        val repository = repository(StandardTestDispatcher(testScheduler))
        val folder = repository.createFolder("Old", "")

        repository.renameFolder(folder.id, "  ")
        repository.renameFolder(folder.id, "New")

        assertEquals(listOf("New"), repository.folders.value.map { it.name })
    }

    @Test
    fun deletingAFolderTrashesEverythingInsideAndRestoreReturnsToTheTop() = runTest {
        val repository = repository(StandardTestDispatcher(testScheduler))
        val school = repository.createFolder("School", "")
        val maths = repository.createFolder("Maths", school.id)
        val other = repository.createFolder("Other", "")
        val deep = repository.create(request.copy(folderId = maths.id))
        val kept = repository.create(request.copy(folderId = other.id))

        repository.deleteFolder(school.id)

        assertEquals(listOf(other.id), repository.folders.value.map { it.id })
        assertTrue(repository.find(deep.notebookId)?.isTrashed == true)
        assertFalse(repository.find(kept.notebookId)?.isTrashed == true)
        assertEquals("", repository.restore(deep.notebookId)?.folderId)
        assertTrue(File(temp.root, "notebooks/${deep.id}/notebook.pb").exists())
    }

    @Test
    fun damagedFolderFileMeansNoFolders() = runTest {
        File(temp.root, NotebookStore.FOLDERS_FILE).writeBytes(byteArrayOf(0x7F, 0x7F))

        val repository = repository(StandardTestDispatcher(testScheduler)).apply { load() }

        assertTrue(repository.folders.value.isEmpty())
    }
}
