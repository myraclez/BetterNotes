package me.myraclez.betternotes.core.storage

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import me.myraclez.betternotes.core.model.Folder
import me.myraclez.betternotes.core.model.FolderList
import me.myraclez.betternotes.core.model.FolderTree
import me.myraclez.betternotes.core.model.NotebookId
import me.myraclez.betternotes.core.model.NotebookMeta
import me.myraclez.betternotes.core.model.PageContent
import me.myraclez.betternotes.core.model.PageId
import me.myraclez.betternotes.core.model.PageLogEntry
import me.myraclez.betternotes.core.model.PageMeta
import me.myraclez.betternotes.core.model.PaperSize
import me.myraclez.betternotes.core.model.PaperTemplate
import java.io.IOException

/** What the New notebook dialog asks for. */
data class NewNotebook(
    val title: String,
    val coverColor: Int,
    val template: PaperTemplate,
    val paperSize: PaperSize,
    val paperColor: Int,
    /** The library folder that was open; "" for the top level. */
    val folderId: String = Folder.TOP_LEVEL,
)

/**
 * A notebook made from imported pages (a PDF, M2-T5). Its assets are already in the package under [id], so the
 * id is chosen by the importer before the copy.
 */
data class ImportedNotebook(
    val id: NotebookId,
    val title: String,
    val coverColor: Int,
    val pages: List<PageMeta>,
    val coverImage: String = "",
    val folderId: String = Folder.TOP_LEVEL,
)

/**
 * The single owner of notebook files. Keeps the library list in memory as a [StateFlow] and does every
 * file operation on the injected IO dispatcher. Writes go through one serial lane, so records reach a
 * page log in the order they were made.
 *
 * The library list comes from the [LibraryIndex] when it has one (decision 0011). Every change to the list and to
 * the index happens inside the serial lane, right after the file write, so the start-up stamp check never races it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NotebookRepository(
    private val store: NotebookStore,
    io: CoroutineDispatcher,
    private val index: LibraryIndex = LibraryIndex.None,
    private val search: SearchIndex = SearchIndex.None,
    /** Runs the debounced text indexing (decision 0014); without one, page text is indexed right after the write. */
    private val background: CoroutineScope? = null,
    private val onPdfPagesAdded: (() -> Unit)? = null,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val reads = io
    private val writes = io.limitedParallelism(1)

    // Pages whose typed text changed and waits for the debounce. Touched only inside the write lane.
    private val textJobs = HashMap<String, Job>()

    private val _notebooks = MutableStateFlow<List<NotebookMeta>>(emptyList())

    /** All notebooks, trashed ones included. Screens filter what they show. */
    val notebooks: StateFlow<List<NotebookMeta>> = _notebooks.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val _folders = MutableStateFlow<List<Folder>>(emptyList())

    /** Library folders (decision 0010). Use [FolderTree] to see them as a tree. */
    val folders: StateFlow<List<Folder>> = _folders.asStateFlow()

    /**
     * Shows the library from the index, then checks it against the files (decision 0011). Returns once the check
     * is done; [loaded] turns true as soon as there is something to show.
     */
    suspend fun load() {
        val (indexed, folders) = withContext(reads) { index.readAll() to store.readFolders().folders }
        _folders.value = folders
        if (indexed.isNullOrEmpty()) {
            withContext(writes) { rebuildIndex() }
            _loaded.value = true
        } else {
            _notebooks.value = indexed
            _loaded.value = true
            withContext(writes) { checkIndex() }
        }
    }

    /** Reads every package and replaces the index. Runs in the write lane. */
    private fun rebuildIndex() {
        val entries = store.metaStamps().mapNotNull { (id, stamp) -> store.readMeta(NotebookId(id))?.let { it to stamp } }
        index.replaceAll(entries)
        _notebooks.value = entries.map { it.first }
    }

    /**
     * Re-reads packages whose meta file changed since it was indexed, adds new ones and drops missing ones.
     * Opens only the files that changed. Runs in the write lane.
     */
    private fun checkIndex() {
        val onDisk = store.metaStamps()
        val indexed = index.stamps()
        val listed = _notebooks.value
        val listedIds = listed.mapTo(HashSet()) { it.id }
        val checked = HashSet<String>()
        val reread = ArrayList<NotebookMeta>()
        for ((id, stamp) in onDisk) {
            // A row that did not decode at load time is not listed: read its file again too.
            if (indexed[id] == stamp && id in listedIds) continue
            checked.add(id)
            val meta = store.readMeta(NotebookId(id))
            if (meta != null) index.put(meta, stamp) else index.remove(id)
            meta?.let(reread::add)
        }
        indexed.keys.filterNot { it in onDisk }.forEach(index::remove)
        if (checked.isEmpty() && listedIds.all { it in onDisk }) return
        // A file that no longer reads is left out, as a full read of the files would do.
        _notebooks.value = listed.filter { it.id in onDisk && it.id !in checked } + reread
    }

    /** Saves the meta file, then its index row. Runs in the write lane. */
    private fun saveMeta(meta: NotebookMeta) {
        store.writeMeta(meta)
        store.metaStamp(meta.notebookId)?.let { index.put(meta, it) }
    }

    fun find(id: NotebookId): NotebookMeta? = _notebooks.value.firstOrNull { it.id == id.value }

    suspend fun create(request: NewNotebook): NotebookMeta {
        val now = clock()
        val meta = NotebookMeta(
            id = NotebookId.random().value,
            title = request.title.trim().ifEmpty { DEFAULT_TITLE },
            createdAtMillis = now,
            modifiedAtMillis = now,
            coverColor = request.coverColor,
            pages = listOf(PageMeta.new(request.template, request.paperSize, request.paperColor)),
            lastOpenedAtMillis = now,
            folderId = request.folderId,
        )
        withContext(writes) {
            saveMeta(meta)
            _notebooks.update { it + meta }
        }
        return meta
    }

    /** Lists a notebook whose package already holds its assets. Pages must not be empty. */
    suspend fun createImported(request: ImportedNotebook): NotebookMeta {
        require(request.pages.isNotEmpty()) { "A notebook needs at least one page" }
        val now = clock()
        val meta = NotebookMeta(
            id = request.id.value,
            title = request.title.trim().ifEmpty { DEFAULT_TITLE },
            createdAtMillis = now,
            modifiedAtMillis = now,
            coverColor = request.coverColor,
            pages = request.pages,
            lastOpenedAtMillis = now,
            folderId = request.folderId,
            coverImage = request.coverImage,
        )
        withContext(writes) {
            saveMeta(meta)
            _notebooks.update { it + meta }
            if (meta.pages.any { it.pdf != null }) onPdfPagesAdded?.invoke()
        }
        return meta
    }

    /**
     * Removes the package of an import that never became a notebook (damaged PDF, cancelled password prompt).
     * Refuses a listed notebook: those go through the trash.
     */
    suspend fun discardImport(id: NotebookId) {
        withContext(writes) {
            check(find(id) == null) { "${id.value} is a listed notebook" }
            try {
                store.deletePackage(id)
            } catch (_: IOException) {
                // A leftover folder without notebook.pb is never listed; it only takes space until deleted.
            }
        }
    }

    /** Saves changed metadata (title, favorite, pages, last opened page...). */
    suspend fun update(id: NotebookId, touch: Boolean = true, change: (NotebookMeta) -> NotebookMeta): NotebookMeta? =
        // Read, change and write inside the serial lane, so two updates never overwrite each other.
        withContext(writes) {
            val current = find(id) ?: return@withContext null
            val changed = change(current)
            if (changed == current) return@withContext current
            val saved = if (touch) changed.copy(modifiedAtMillis = clock()) else changed
            saveMeta(saved)
            _notebooks.update { list -> list.map { if (it.id == saved.id) saved else it } }
            if (current.pages !== saved.pages) updatePdfSearch(current.pages, saved.pages)
            saved
        }

    /** In the write lane, discard old PDF rows and schedule work only for new source references. */
    private fun updatePdfSearch(before: List<PageMeta>, after: List<PageMeta>) {
        val oldKeys = before.mapNotNull { page -> PdfTextKey.of(page.pdf)?.let { page.id to it } }.toMap()
        val newKeys = after.mapNotNull { page -> PdfTextKey.of(page.pdf)?.let { page.id to it } }.toMap()
        val obsolete = oldKeys.keys.filter { oldKeys[it] != newKeys[it] }
        if (obsolete.isNotEmpty()) search.removePdfPages(obsolete)
        if (newKeys.any { (id, key) -> key != oldKeys[id] }) onPdfPagesAdded?.invoke()
    }

    suspend fun rename(id: NotebookId, title: String) = update(id) { it.copy(title = title.trim().ifEmpty { it.title }) }

    /** Replaces any picture cover with a solid color. */
    suspend fun changeCover(
        id: NotebookId,
        color: Int,
    ): Boolean =
        update(id) { meta ->
            if (meta.isTrashed) meta else meta.copy(coverColor = color, coverImage = "")
        }?.isTrashed == false

    suspend fun setFavorite(id: NotebookId, favorite: Boolean) = update(id, touch = false) { it.copy(favorite = favorite) }

    suspend fun moveToTrash(id: NotebookId) = update(id, touch = false) { it.copy(trashedAtMillis = clock()) }

    /** Back from the trash. If its folder was deleted meanwhile, it returns to the top level. */
    suspend fun restore(id: NotebookId) = update(id, touch = false) { meta ->
        val folderId = if (_folders.value.any { it.id == meta.folderId }) meta.folderId else Folder.TOP_LEVEL
        meta.copy(trashedAtMillis = 0, folderId = folderId)
    }

    /** Files a notebook in a folder ("" for the top level). Not an edit, so the modified time stays. */
    suspend fun moveToFolder(id: NotebookId, folderId: String) = update(id, touch = false) { it.copy(folderId = folderId) }

    // --- Folders (decision 0010) ---------------------------------------------------------------------------

    suspend fun createFolder(name: String, parentId: String): Folder {
        val folder = Folder.new(name.trim().ifEmpty { DEFAULT_FOLDER_NAME }, parentId, clock())
        changeFolders { it + folder }
        return folder
    }

    suspend fun renameFolder(id: String, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        changeFolders { list -> list.map { if (it.id == id) it.copy(name = trimmed) else it } }
    }

    /**
     * Removes a folder and its subfolders. Every notebook inside them goes to the trash first, so nothing is
     * deleted for good here.
     */
    suspend fun deleteFolder(id: String) {
        val removed = FolderTree(_folders.value).withDescendants(id)
        _notebooks.value.filter { it.folderId in removed && !it.isTrashed }.forEach { moveToTrash(it.notebookId) }
        changeFolders { list -> list.filterNot { it.id in removed } }
    }

    private suspend fun changeFolders(change: (List<Folder>) -> List<Folder>) {
        withContext(writes) {
            val next = change(_folders.value)
            if (next == _folders.value) return@withContext
            store.writeFolders(FolderList(next))
            _folders.value = next
        }
    }

    suspend fun markOpened(id: NotebookId, pageIndex: Int) =
        update(id, touch = false) { it.copy(lastOpenedPageIndex = pageIndex, lastOpenedAtMillis = clock()) }

    suspend fun duplicate(id: NotebookId): NotebookMeta? {
        val source = find(id) ?: return null
        val now = clock()
        val copy = source.copy(
            id = NotebookId.random().value,
            title = source.title + " copy",
            createdAtMillis = now,
            modifiedAtMillis = now,
            favorite = false,
            pages = source.pages.map { it.copy(id = PageId.random().value) },
        )
        withContext(writes) {
            source.pages.zip(copy.pages).forEach { (from, to) ->
                val content = store.readPage(id, from.pageId)
                store.pageLog(copy.notebookId, to.pageId).compact(content.snapshot(now))
            }
            store.copyAssets(id, copy.notebookId)
            store.copyPdfText(id, copy.notebookId)
            saveMeta(copy)
            _notebooks.update { it + copy }
            // The copy's pages are searchable at once; their text is the same as the original's.
            val texts = copy.pages.map { page -> readPageText(copy.notebookId, page.pageId, store.pageStamp(copy.notebookId, page.pageId)) }
            search.putPageTexts(copy.id, texts)
            if (copy.pages.any { it.pdf != null }) onPdfPagesAdded?.invoke()
        }
        return copy
    }

    /** Permanent. Only the trash screen calls this, after the user confirms. */
    suspend fun deletePermanently(id: NotebookId) {
        withContext(writes) {
            store.deletePackage(id)
            index.remove(id.value)
            _notebooks.update { list -> list.filterNot { it.id == id.value } }
        }
    }

    suspend fun readPage(id: NotebookId, pageId: PageId): PageContent = withContext(reads) { store.readPage(id, pageId) }

    suspend fun appendToPage(id: NotebookId, pageId: PageId, entry: PageLogEntry) {
        withContext(writes) {
            store.pageLog(id, pageId).append(entry)
            if (entry.addedTexts.isNotEmpty() || entry.removedTextIds.isNotEmpty()) textChanged(id, pageId)
        }
    }

    // Search (decision 0014). Titles are indexed with the notebook rows by [LibraryIndex]; page text is here.

    /** Hits for `query` in notebooks outside the trash, best first. Empty if nothing matches or search is off. */
    suspend fun search(query: String, limit: Int = SEARCH_LIMIT): List<SearchHit> =
        withContext(reads) { search.search(query, limit).orEmpty() }

    /** Finds page hits in one open notebook without applying the library search limit. */
    fun observeNotebookSearch(id: NotebookId, query: String) =
        flow { emitAll(search.observeNotebookSearch(id, query)) }.flowOn(reads)

    /**
     * Brings page text in the search index up to date with the page logs: re-reads the pages whose log changed since
     * it was indexed (sizes and times only for the others) and drops pages and notebooks that are gone. Repairs a crash
     * before the debounce ran, a restored backup or a dropped index. Call after [load], off the main path.
     */
    suspend fun checkSearch() {
        if (search === SearchIndex.None) return
        val (stamps, owners, pdfStamps) = withContext(reads) {
            Triple(search.pageStamps(), search.pageNotebooks(), search.pdfPageStamps())
        }
        val pagesNow = HashSet<String>()
        val pdfPagesNow = HashSet<String>()
        for (meta in _notebooks.value) {
            val id = meta.notebookId
            val changed = withContext(reads) {
                meta.pages.mapNotNull { page ->
                    pagesNow.add(page.id)
                    if (page.pdf != null) pdfPagesNow.add(page.id)
                    val stamp = store.pageStamp(id, page.pageId)
                    if (stamps[page.id] == stamp) null else readPageText(id, page.pageId, stamp)
                }
            }
            if (changed.isNotEmpty()) withContext(writes) { putIfStillThere(id, changed) }
        }
        val gone = owners.keys - pagesNow
        if (gone.isNotEmpty()) withContext(writes) { search.removePages(gone) }
        val noLongerPdf = pdfStamps.keys.intersect(pagesNow) - pdfPagesNow
        if (noLongerPdf.isNotEmpty()) withContext(writes) {
            val stillPdf = _notebooks.value.flatMap { meta -> meta.pages.filter { it.pdf != null }.map { it.id } }.toSet()
            search.removePdfPages(noLongerPdf - stillPdf)
        }
    }

    /** Source PDF pages still missing search rows or completion stamps, grouped by notebook. */
    suspend fun pendingPdfText(): Map<NotebookId, Set<PdfTextKey>> = withContext(reads) {
        val notebooksWithPdf = _notebooks.value.filter { meta -> meta.pages.any { it.pdf != null } }
        if (notebooksWithPdf.isEmpty() || search === SearchIndex.None) return@withContext emptyMap()
        val stamps = search.pdfPageStamps()
        buildMap {
            for (meta in notebooksWithPdf) {
                val pending = meta.pages.mapNotNullTo(linkedSetOf()) { page ->
                    PdfTextKey.of(page.pdf)?.takeUnless { stamps[page.id] == it.stamp }
                }
                if (pending.isNotEmpty()) put(meta.notebookId, pending)
            }
        }
    }

    /** Reuses the package cache or extracts once, then publishes only to pages that still show this PDF source. */
    suspend fun indexPdfText(id: NotebookId, key: PdfTextKey, extract: suspend () -> String?) {
        val cached = withContext(reads) { store.readPdfText(id, key) }
        val text = cached ?: extract() ?: return
        val normalized = SearchText.prepare(text)
        withContext(writes) {
            val pages = find(id)?.pages.orEmpty().filter { page ->
                val pdf = page.pdf
                pdf != null && pdf.asset == key.asset && pdf.pageIndex == key.pageIndex
            }
            if (pages.isEmpty()) return@withContext
            if (cached == null) store.writePdfText(id, key, text)
            search.putPdfPageTexts(id.value, pages.map { PageText(it.id, normalized, key.stamp) })
        }
    }

    /** Runs in the write lane. */
    private fun textChanged(id: NotebookId, pageId: PageId) {
        if (search === SearchIndex.None) return
        textJobs.remove(pageId.value)?.cancel()
        val scope = background
        if (scope == null) {
            putIfStillThere(id, listOf(readPageText(id, pageId, store.pageStamp(id, pageId))))
            return
        }
        textJobs[pageId.value] = scope.launch {
            val self = coroutineContext[Job]
            delay(TEXT_INDEX_DELAY_MILLIS)
            // The stamp is read before the page: a write in between leaves a stale stamp, which the next check repairs.
            val text = withContext(reads) { readPageText(id, pageId, store.pageStamp(id, pageId)) }
            withContext(writes) {
                putIfStillThere(id, listOf(text))
                if (textJobs[pageId.value] === self) textJobs.remove(pageId.value)
            }
        }
    }

    private fun readPageText(id: NotebookId, pageId: PageId, stamp: String): PageText {
        val text = try {
            SearchText.ofPage(store.readPage(id, pageId))
        } catch (_: IOException) {
            "" // Unreadable now; the stamp will differ once the page is written again.
        }
        return PageText(pageId.value, text, stamp)
    }

    /** Runs in the write lane. A page deleted while its text was read must not come back. */
    private fun putIfStillThere(id: NotebookId, pages: List<PageText>) {
        val current = find(id)?.pages?.mapTo(HashSet()) { it.id } ?: return
        pages.filter { it.pageId in current }.takeIf { it.isNotEmpty() }?.let { search.putPageTexts(id.value, it) }
    }

    /** Rewrites a page log as one snapshot record. Called when a log has grown long with undo and erase records. */
    suspend fun compactPage(id: NotebookId, pageId: PageId, content: PageLogEntry) {
        withContext(writes) { store.pageLog(id, pageId).compact(content) }
    }

    // Assets (decision 0008). Copying a large photo uses the read dispatcher so page writes never wait for it.

    /** Copies a picked picture unchanged into the notebook and returns its asset name. */
    suspend fun importAsset(id: NotebookId, extension: String, open: () -> java.io.InputStream): String =
        withContext(reads) { open().use { input -> store.importAsset(id, input, extension) } }

    /** Stores generated bytes (a cover picture) as an asset and returns its name. */
    suspend fun writeAsset(id: NotebookId, extension: String, bytes: ByteArray): String =
        importAsset(id, extension) { bytes.inputStream() }

    /** The bytes of an asset, or null if it is missing or unreadable. */
    suspend fun readAsset(id: NotebookId, name: String): ByteArray? = withContext(reads) {
        try {
            store.assetFile(id, name).takeIf { it.isFile }?.readBytes()
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    /** Path of an asset; only for reading on a background thread. */
    fun assetFile(id: NotebookId, name: String): java.io.File = store.assetFile(id, name)

    // Thumbnails are a cache: they use the read dispatcher so they never wait behind page writes, and a
    // failed write is ignored because the picture is simply rendered again next time.

    /** See [NotebookStore.pageStamp]. Read it before reading the page, so a later write makes the key stale. */
    suspend fun pageStamp(id: NotebookId, pageId: PageId): String = withContext(reads) { store.pageStamp(id, pageId) }

    suspend fun readThumbnail(id: NotebookId, pageId: PageId, key: String): ByteArray? =
        withContext(reads) { store.readThumbnail(id, pageId, key) }

    suspend fun writeThumbnail(id: NotebookId, pageId: PageId, key: String, bytes: ByteArray) {
        withContext(reads) {
            try {
                store.writeThumbnail(id, pageId, key, bytes)
            } catch (_: IOException) {
                // Disk full or package deleted meanwhile: nothing is lost, the picture is rendered again.
            }
        }
    }

    suspend fun addPage(id: NotebookId, at: Int, page: PageMeta) =
        update(id) { meta -> meta.copy(pages = meta.pages.toMutableList().apply { add(at.coerceIn(0, size), page) }) }

    /** Inserts several pages at once (imported PDF pages), as one metadata write. */
    suspend fun addPages(id: NotebookId, at: Int, pages: List<PageMeta>) =
        update(id) { meta -> meta.copy(pages = meta.pages.toMutableList().apply { addAll(at.coerceIn(0, size), pages) }) }

    suspend fun deletePage(id: NotebookId, pageId: PageId): NotebookMeta? {
        val updated = update(id) { meta ->
            if (meta.pages.size <= 1) meta else meta.copy(pages = meta.pages.filterNot { it.id == pageId.value })
        }
        if (updated != null && updated.pages.none { it.id == pageId.value }) {
            withContext(writes) {
                store.deletePage(id, pageId)
                search.removePages(listOf(pageId.value))
            }
        }
        return updated
    }

    suspend fun movePage(id: NotebookId, from: Int, to: Int) = update(id) { meta ->
        if (from !in meta.pages.indices || to !in meta.pages.indices) {
            meta
        } else {
            meta.copy(pages = meta.pages.toMutableList().apply { add(to, removeAt(from)) })
        }
    }

    companion object {
        const val DEFAULT_TITLE = "Untitled"
        const val DEFAULT_FOLDER_NAME = "New folder"
        const val SEARCH_LIMIT = 200

        // Typing or undoing a few times in a row reads the page once.
        const val TEXT_INDEX_DELAY_MILLIS = 1_500L
    }
}
