package me.myraclez.betternotes.library

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import me.myraclez.betternotes.core.model.Folder
import me.myraclez.betternotes.core.model.NotebookId
import me.myraclez.betternotes.core.model.NotebookMeta
import me.myraclez.betternotes.core.model.PageRanges

/** Where an import was started: the library (a new notebook in a folder) or a notebook's Add page menu. */
sealed interface PdfImportTarget {
    data class NewNotebook(val folderId: String = Folder.TOP_LEVEL) : PdfImportTarget

    /** `currentPage` is the page open in the editor, counted from 0. */
    data class AddTo(val notebookId: NotebookId, val currentPage: Int) : PdfImportTarget
}

/**
 * What the import dialog (design: ImportPDF) has chosen so far. Snapshot state, so the dialog redraws on changes;
 * no Android types, so the rules are unit-tested.
 */
class ImportChoices(
    val pageCount: Int,
    defaultTitle: String,
    private val target: PdfImportTarget,
    /** Notebooks pages can be added to, most recently opened first. */
    val notebooks: List<NotebookMeta>,
) {
    enum class Mode { NEW, ADD }

    enum class Position { AFTER_CURRENT, START, END }

    var mode by mutableStateOf(if (target is PdfImportTarget.AddTo) Mode.ADD else Mode.NEW)
    var title by mutableStateOf(defaultTitle)
    var cover by mutableStateOf<PdfImporter.Cover>(PdfImporter.Cover.FirstPage)

    /** "Keep links and outline" (M2-T8). */
    var keepLinks by mutableStateOf(true)

    /** Chosen pages, indexes from 0. */
    var selected by mutableStateOf((0 until pageCount).toSet())
        private set

    /** The range field: follows taps on pages, and typing in it changes the pages once it reads. */
    var rangeText by mutableStateOf(PageRanges.format(selected))
        private set
    var rangeInvalid by mutableStateOf(false)
        private set

    var notebookId by mutableStateOf((target as? PdfImportTarget.AddTo)?.notebookId ?: notebooks.firstOrNull()?.notebookId)
        private set

    var position by mutableStateOf(if (target is PdfImportTarget.AddTo) Position.AFTER_CURRENT else Position.END)

    /** "After page N" is offered only for the notebook the import was started from. */
    val positions: List<Position>
        get() = if (currentPageOf(notebookId) != null) Position.entries else listOf(Position.START, Position.END)

    /** The editor's current page when adding to the notebook the import came from, else null. */
    fun currentPageOf(id: NotebookId?): Int? = (target as? PdfImportTarget.AddTo)?.takeIf { it.notebookId == id }?.currentPage

    val folderId: String get() = (target as? PdfImportTarget.NewNotebook)?.folderId ?: Folder.TOP_LEVEL

    val canConfirm: Boolean get() = selected.isNotEmpty() && (mode == Mode.NEW || notebookId != null)

    val confirmLabel: String
        get() {
            val count = selected.size
            return (if (mode == Mode.NEW) "Import " else "Add ") + count + if (count == 1) " page" else " pages"
        }

    fun toggle(index: Int) {
        if (index !in 0 until pageCount) return
        choosePages(if (index in selected) selected - index else selected + index)
    }

    fun selectAll() = choosePages((0 until pageCount).toSet())

    fun editRange(text: String) {
        rangeText = text
        val parsed = PageRanges.parse(text, pageCount)
        rangeInvalid = parsed == null && text.isNotBlank()
        if (parsed != null) selected = parsed
    }

    fun chooseNotebook(id: NotebookId) {
        notebookId = id
        if (position !in positions) position = Position.END
    }

    /** Where the pages go in a notebook of `pagesInNotebook` pages. */
    fun insertIndex(pagesInNotebook: Int): Int = when (position) {
        Position.START -> 0
        Position.END -> pagesInNotebook
        Position.AFTER_CURRENT -> ((currentPageOf(notebookId) ?: pagesInNotebook - 1) + 1).coerceIn(0, pagesInNotebook)
    }

    fun positionLabel(position: Position): String = when (position) {
        Position.AFTER_CURRENT -> "After page ${(currentPageOf(notebookId) ?: 0) + 1}"
        Position.START -> "At start"
        Position.END -> "At end"
    }

    private fun choosePages(pages: Set<Int>) {
        selected = pages
        rangeText = PageRanges.format(pages)
        rangeInvalid = false
    }
}
