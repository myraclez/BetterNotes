package me.myraclez.betternotes.editor

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.myraclez.betternotes.core.model.AppSettings
import me.myraclez.betternotes.core.model.Bounds
import me.myraclez.betternotes.core.model.ImageBox
import me.myraclez.betternotes.core.model.NotebookId
import me.myraclez.betternotes.core.model.NotebookMeta
import me.myraclez.betternotes.core.model.PageChange
import me.myraclez.betternotes.core.model.PageContent
import me.myraclez.betternotes.core.model.PageId
import me.myraclez.betternotes.core.model.PageLogEntry
import me.myraclez.betternotes.core.model.PageMeta
import me.myraclez.betternotes.core.model.PenStyle
import me.myraclez.betternotes.core.model.SavedPen
import me.myraclez.betternotes.core.model.StrokeRecord
import me.myraclez.betternotes.core.model.TextBox
import me.myraclez.betternotes.core.model.Tool
import me.myraclez.betternotes.core.model.UndoHistory
import me.myraclez.betternotes.core.storage.NotebookRepository
import me.myraclez.betternotes.core.storage.SearchSource
import me.myraclez.betternotes.core.storage.SearchText
import me.myraclez.betternotes.core.storage.SettingsRepository
import me.myraclez.betternotes.ink.InkCanvasView
import me.myraclez.betternotes.ink.TextPainter
import me.myraclez.betternotes.pdf.PdfEngine
import me.myraclez.betternotes.pdf.PdfLink
import me.myraclez.betternotes.pdf.PdfOutlineEntry
import me.myraclez.betternotes.pdf.PdfPasswords
import me.myraclez.betternotes.pdf.findNotebookPdfPage
import me.myraclez.betternotes.pdf.openablePdfAddress
import java.io.File

/** Strokes copied with the selection menu. Shared by all open notebooks, like a system clipboard. */
object InkClipboard {
    var strokes: List<StrokeRecord> = emptyList()
}

/**
 * State and actions of one open notebook. Owns the current page's [PageContent] on the main thread; every
 * change is applied in memory first (so ink never waits for the disk) and then queued for the page log.
 */
@Stable
class EditorController(
    val notebookId: NotebookId,
    private val repository: NotebookRepository,
    private val settingsRepository: SettingsRepository,
    private val scope: CoroutineScope,
    pdfEngine: PdfEngine,
    pdfPasswords: PdfPasswords,
    private val clock: () -> Long = System::currentTimeMillis,
    renderDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : InkCanvasView.Listener {
    var meta by mutableStateOf<NotebookMeta?>(repository.find(notebookId))
        private set
    var pageIndex by mutableIntStateOf(0)
        private set
    var pageLoaded by mutableStateOf(false)
        private set
    var tool by mutableStateOf(Tool.PEN)
        private set
    var pen by mutableStateOf(PenStyle.DEFAULT_PEN)
        private set
    var highlighter by mutableStateOf(PenStyle.DEFAULT_HIGHLIGHTER)
        private set
    var optionsOpen by mutableStateOf(false)
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set
    var selection by mutableStateOf<List<StrokeRecord>>(emptyList())
        private set
    var readOnly by mutableStateOf(false)
        private set
    var eraserMode by mutableStateOf(me.myraclez.betternotes.core.model.EraserMode.STROKE)
        private set

    /** Bumped whenever zoom, scroll or the selection position changes, so overlays recompute their place. */
    var viewportTick by mutableIntStateOf(0)
        private set

    private var canvas: InkCanvasView? = null
    private var content: PageContent? = null
    private var currentPage: PageMeta? = null
    private var pageLoadGeneration = 0L

    /** The open page shows a PDF page, so its paper template cannot be changed. */
    val currentPageIsPdf: Boolean get() = currentPage?.isPdfPage == true
    internal val displayedPageId: PageId? get() = if (pageLoaded) currentPage?.pageId else null
    private val histories = HashMap<String, UndoHistory>()
    private var eraseDrag: PageChange? = null
    private var lastTouchMillis = 0L
    private val writes = Channel<Pair<PageId, PageLogEntry>>(Channel.UNLIMITED)
    private val pendingWrites = MutableStateFlow(0)

    /** Bumped on every change to the current page, so its thumbnail can be redrawn. */
    var contentVersion by mutableIntStateOf(0)
        private set

    internal var searchTextVersion by mutableIntStateOf(0)
        private set

    /** Decoded pictures of this notebook, shared by the canvas and the thumbnails. */
    internal val images = NotebookImages(notebookId, repository)

    /** The asset name of a protected PDF waiting for its password; the screen shows the prompt while set. */
    var lockedPdf by mutableStateOf<String?>(null)
        private set
    var wrongPdfPassword by mutableStateOf(false)
        private set

    /** Bumped when a PDF becomes drawable, so page pictures drawn without it are redrawn. */
    var pdfVersion by mutableIntStateOf(0)
        private set

    /** The PDFs behind imported pages, opened on first use (decision 0013). */
    private val pdfs =
        NotebookPdfs(notebookId, repository, pdfEngine, pdfPasswords) { asset ->
            // From a drawing thread; each PDF reports at most once while the notebook is open.
            scope.launch { if (lockedPdf == null) lockedPdf = asset }
        }

    /** Links of the page on screen (M2-T8); empty on paper pages and with links turned off at import. */
    private var links: List<PdfLink> = emptyList()
    private var linksJob: Job? = null

    /** A web address from a tapped PDF link, waiting for the user to agree to open it outside the app. */
    var pendingWebLink by mutableStateOf<String?>(null)
        private set

    /** The notebook's PDF outlines for the pages panel (M2-T8); empty when no PDF has one. */
    internal var outline by mutableStateOf<List<PdfNavigation.OutlineSection>>(emptyList())
        private set

    /** The outline is shown: in the pages panel on tablets, as a sheet over the editor on phones. */
    var outlineOpen by mutableStateOf(false)

    // By asset: an asset is named by its content, so its outline never changes.
    private val outlines = HashMap<String, List<PdfOutlineEntry>>()
    private val renderDispatcher = renderDispatcher

    private val thumbnails = PageThumbnails(notebookId, repository, renderDispatcher, images, pdfs) { pendingWrites.first { it == 0 } }
    private val pagePngExporter = PagePngExporter(renderDispatcher, images, pdfs)

    init {
        // One consumer keeps records in the order they were made.
        scope.launch {
            for ((pageId, entry) in writes) {
                try {
                    repository.appendToPage(notebookId, pageId, entry)
                } finally {
                    pendingWrites.update { it - 1 }
                }
            }
        }
        scope.launch {
            repository.notebooks.collect { list -> meta = list.firstOrNull { it.id == notebookId.value } }
        }
    }

    fun applySettings(settings: AppSettings) {
        pen = settings.pen.toStyle()
        highlighter = settings.highlighter.toStyle()
        eraserMode = settings.eraserMode
        canvas?.let { configure(it, settings) }
    }

    private fun configure(
        view: InkCanvasView,
        settings: AppSettings,
    ) {
        view.pen = pen
        view.highlighter = highlighter
        view.eraserMode = settings.eraserMode
        view.eraseHighlighterOnly = settings.eraseHighlighterOnly
        view.fingerDraws = settings.fingerDraws
        view.stylusButtonErases = settings.stylusButtonErases
    }

    fun attach(
        view: InkCanvasView,
        settings: AppSettings,
    ) {
        canvas = view
        view.listener = this
        view.imageSource = images
        view.pdfSource = pdfs
        view.tool = tool
        view.readOnly = readOnly
        configure(view, settings)
        val page = currentPage
        val loaded = content
        if (page != null && loaded != null) view.show(page, loaded)
    }

    fun detach(view: InkCanvasView) {
        if (canvas === view) {
            view.listener = null
            canvas = null
        }
    }

    /** Opens a requested page directly, or resumes the last page. */
    suspend fun start(openAtPage: PageId? = null) {
        val notebook = meta ?: return
        val index = openAtPage?.let { page -> notebook.pages.indexOfFirst { it.id == page.value } } ?: -1
        goToPage(if (index >= 0) index else notebook.lastOpenedPageIndex.coerceIn(0, notebook.pages.lastIndex))
    }

    suspend fun goToPage(index: Int) {
        val notebook = meta ?: return
        if (index !in notebook.pages.indices) return
        finishEraseDrag()
        finishEdits()
        maybeCompactCurrentPage()
        val page = notebook.pages[index]
        val generation = ++pageLoadGeneration
        pageLoaded = false
        val loaded = repository.readPage(notebookId, page.pageId)
        if (generation != pageLoadGeneration) return
        content = loaded
        currentPage = page
        pageIndex = index
        loadLinks(page)
        selection = emptyList()
        updateUndoState()
        canvas?.show(page, loaded)
        pageLoaded = true
        repository.markOpened(notebookId, index)
    }

    internal suspend fun goToSearchPage(pageId: PageId) {
        if (pageLoaded && displayedPageId == pageId) return
        val index = meta?.pages?.indexOfFirst { it.pageId == pageId } ?: return
        goToPage(index)
    }

    internal suspend fun searchHighlights(request: NotebookSearchHighlight): List<Bounds> {
        val page = currentPage?.takeIf { it.pageId == request.pageId } ?: return emptyList()
        val boxes = if (SearchSource.TEXT in request.sources) content?.texts.orEmpty().toList() else emptyList()
        val typed =
            if (boxes.isEmpty()) {
                emptyList()
            } else {
                withContext(renderDispatcher) {
                    val painter = TextPainter()
                    buildList {
                        for (box in boxes) {
                            val remaining = MAX_SEARCH_HIGHLIGHTS - size
                            val ranges = SearchText.matchingWords(box.text, request.query, remaining)
                            addAll(painter.selectionBounds(box, ranges, remaining))
                            if (size == MAX_SEARCH_HIGHLIGHTS) break
                        }
                    }
                }
            }
        val background = page.pdf
        return if (background != null && SearchSource.PDF in request.sources) {
            typed + pdfs.textHighlights(background, request.query)
        } else {
            typed
        }
    }

    private fun loadLinks(page: PageMeta) {
        links = emptyList()
        linksJob?.cancel()
        val pdf = page.pdf ?: return
        linksJob =
            scope.launch {
                val found = pdfs.links(pdf)
                if (currentPage?.id == page.id) links = found
            }
    }

    /** A finger tap (or any tap in read-only mode): follows a PDF link under it, if any. */
    override fun onPageTap(
        pageX: Float,
        pageY: Float,
    ) {
        val pdf = currentPage?.pdf ?: return
        val link = PdfNavigation.linkAt(links, pageX, pageY, LINK_SLOP) ?: return
        when (val target = link.target) {
            is PdfLink.Target.Page -> {
                // A page left out at import has nowhere to go; the tap does nothing.
                val index =
                    findNotebookPdfPage(meta?.pages.orEmpty(), pdf.asset, target.index, from = pageIndex) ?: return
                scope.launch { goToPage(index) }
            }

            // Never opened directly: the screen asks first (AGENTS.md section 9).
            is PdfLink.Target.Web -> {
                pendingWebLink = openablePdfAddress(target.address)
            }
        }
    }

    fun dismissWebLink() {
        pendingWebLink = null
    }

    /** Refreshes [outline]; each PDF's outline is read once while the notebook is open. */
    suspend fun loadOutline() {
        val pages = meta?.pages.orEmpty()
        for (asset in PdfNavigation.outlinedPdfs(pages)) {
            if (asset !in outlines) pdfs.outline(asset).takeIf { it.isNotEmpty() }?.let { outlines[asset] = it }
        }
        outline = PdfNavigation.outline(pages) { outlines[it].orEmpty() }
    }

    fun selectTool(next: Tool) {
        if (tool == next && (next == Tool.PEN || next == Tool.HIGHLIGHTER || next == Tool.ERASER || next == Tool.SHAPES)) {
            optionsOpen = !optionsOpen
            return
        }
        if (next != Tool.TEXT) finishTextEdit()
        if (next != Tool.IMAGE) finishImageEdit()
        tool = next
        optionsOpen = false
        canvas?.tool = next
        if (next != Tool.LASSO) selection = emptyList()
    }

    fun updatePen(style: PenStyle) {
        pen = style
        canvas?.pen = style
        scope.launch { settingsRepository.update { it.copy(pen = SavedPen.from(style)) } }
    }

    fun updateHighlighter(style: PenStyle) {
        highlighter = style
        canvas?.highlighter = style
        scope.launch { settingsRepository.update { it.copy(highlighter = SavedPen.from(style)) } }
    }

    fun updateEraserMode(mode: me.myraclez.betternotes.core.model.EraserMode) {
        eraserMode = mode
        canvas?.eraserMode = mode
        scope.launch { settingsRepository.update { it.copy(eraserMode = mode) } }
    }

    fun toggleReadOnly() {
        finishEdits()
        readOnly = !readOnly
        canvas?.readOnly = readOnly
        if (readOnly) clearSelection()
    }

    // --- Edits -------------------------------------------------------------------------------------------

    private fun history(): UndoHistory? = currentPage?.let { histories.getOrPut(it.id) { UndoHistory() } }

    /** Applies a change to memory, redraws, queues it for disk and (optionally) records it for undo. */
    private fun commit(
        change: PageChange,
        recordUndo: Boolean,
    ) {
        val page = content ?: return
        val pageMeta = currentPage ?: return
        if (change.isEmpty) return
        val entry = page.apply(change, clock())
        canvas?.applyChange(change)
        if (recordUndo) history()?.record(change)
        pendingWrites.update { it + 1 }
        writes.trySend(pageMeta.pageId to entry)
        thumbnails.invalidate(pageMeta.id)
        contentVersion++
        if (change.addedTexts.isNotEmpty() || change.removedTexts.isNotEmpty()) searchTextVersion++
        updateUndoState()
        touchNotebook()
    }

    private fun touchNotebook() {
        val now = clock()
        if (now - lastTouchMillis < TOUCH_INTERVAL_MILLIS) return
        lastTouchMillis = now
        scope.launch { repository.update(notebookId, touch = true) { it.copy(modifiedAtMillis = now) } }
    }

    private fun updateUndoState() {
        val h = history()
        canUndo = h?.canUndo == true
        canRedo = h?.canRedo == true
    }

    fun undo() {
        finishEraseDrag()
        finishEdits()
        val change = history()?.undo() ?: return
        clearSelection()
        commit(change, recordUndo = false)
    }

    fun redo() {
        finishEraseDrag()
        finishEdits()
        val change = history()?.redo() ?: return
        clearSelection()
        commit(change, recordUndo = false)
    }

    override fun onStrokeFinished(stroke: StrokeRecord) {
        commit(PageChange(added = listOf(stroke), removed = emptyList()), recordUndo = true)
    }

    override fun onErase(change: PageChange) {
        commit(change, recordUndo = false)
        eraseDrag = eraseDrag?.then(change) ?: change
    }

    override fun onEraseEnd() = finishEraseDrag()

    private fun finishEraseDrag() {
        val drag = eraseDrag ?: return
        eraseDrag = null
        history()?.record(drag)
        updateUndoState()
    }

    override fun onLassoSelected(strokes: List<StrokeRecord>) {
        selection = strokes
        canvas?.select(strokes)
    }

    override fun onSelectionMoved(
        dx: Float,
        dy: Float,
    ) {
        val before = selection
        val moved = before.map { it.translated(it.id, dx, dy) }
        commit(PageChange(added = moved, removed = before), recordUndo = true)
        selection = moved
        canvas?.select(moved)
    }

    override fun onSelectionDismissed() {
        selection = emptyList()
    }

    override fun onViewportChanged() {
        viewportTick++
    }

    override fun onPageSwipe(direction: Int) {
        scope.launch { goToPage(pageIndex + direction) }
    }

    fun clearSelection() {
        selection = emptyList()
        canvas?.clearSelection()
    }

    fun deleteSelection() {
        val selected = selection
        clearSelection()
        commit(PageChange(added = emptyList(), removed = selected), recordUndo = true)
    }

    fun copySelection() {
        InkClipboard.strokes = selection
    }

    fun cutSelection() {
        copySelection()
        deleteSelection()
    }

    fun duplicateSelection() {
        val page = content ?: return
        val (dx, dy) = copyOffset(selection)
        val copies = selection.map { it.translated(page.nextStrokeId(), dx, dy) }
        commit(PageChange(added = copies, removed = emptyList()), recordUndo = true)
        selection = copies
        canvas?.select(copies)
    }

    fun recolorSelection(color: Int) {
        val before = selection
        val recolored = before.map { it.withColor(it.id, color) }
        commit(PageChange(added = recolored, removed = before), recordUndo = true)
        selection = recolored
        canvas?.select(recolored)
    }

    /** Copies sit a little down and right of the original, or up and left where the page edge leaves no room. */
    private fun copyOffset(strokes: List<StrokeRecord>): Pair<Float, Float> {
        val page = currentPage ?: return DUPLICATE_OFFSET to DUPLICATE_OFFSET
        val bounds =
            me.myraclez.betternotes.core.model.Bounds
                .ofAll(strokes)
        val dx =
            bounds.clampShiftX(DUPLICATE_OFFSET, page.width).takeIf { it == DUPLICATE_OFFSET }
                ?: bounds.clampShiftX(-DUPLICATE_OFFSET, page.width)
        val dy =
            bounds.clampShiftY(DUPLICATE_OFFSET, page.height).takeIf { it == DUPLICATE_OFFSET }
                ?: bounds.clampShiftY(-DUPLICATE_OFFSET, page.height)
        return dx to dy
    }

    val canPaste: Boolean get() = InkClipboard.strokes.isNotEmpty()

    fun paste() {
        val page = content ?: return
        val strokes = InkClipboard.strokes
        if (strokes.isEmpty()) return
        val (dx, dy) = copyOffset(strokes)
        val pasted = strokes.map { it.translated(page.nextStrokeId(), dx, dy) }
        commit(PageChange(added = pasted, removed = emptyList()), recordUndo = true)
        if (tool != Tool.LASSO) selectTool(Tool.LASSO)
        selection = pasted
        canvas?.select(pasted)
    }

    // --- Text boxes (decision 0007) ----------------------------------------------------------------------

    /** The text box being typed in, or null. The editor shows it as a text field over the page. */
    var editingText by mutableStateOf<TextBox?>(null)
        private set
    private var editingOriginal: TextBox? = null

    /** A tap with the Text tool: edit the box under it, or start a new one (a tap while editing only finishes). */
    override fun onToolTap(
        tool: Tool,
        pageX: Float,
        pageY: Float,
    ) {
        if (readOnly) return
        if (tool == Tool.IMAGE) return onImageTap(pageX, pageY)
        if (tool != Tool.TEXT) return
        val wasEditing = editingText != null
        finishTextEdit()
        val hit = content?.textAt(pageX, pageY)
        when {
            hit != null -> startTextEdit(hit, original = hit)
            !wasEditing -> createText(pageX, pageY)
        }
    }

    private fun createText(
        x: Float,
        y: Float,
    ) {
        val page = content ?: return
        val meta = currentPage ?: return
        val fontSize = TextBox.DEFAULT_FONT_SIZE
        val left = x.coerceIn(0f, (meta.width - TextBox.MIN_WIDTH).coerceAtLeast(0f))
        val width = minOf(TextBox.DEFAULT_WIDTH, meta.width - left - TEXT_MARGIN).coerceAtLeast(TextBox.MIN_WIDTH)
        val lineHeight = canvas?.measureTextHeight("", width, fontSize) ?: (fontSize * LINE_HEIGHT_GUESS)
        // The tap marks the middle of the first line, where a finger or pen tip naturally points.
        val top = (y - lineHeight / 2f).coerceIn(0f, (meta.height - lineHeight).coerceAtLeast(0f))
        startTextEdit(TextBox(page.nextStrokeId(), left, top, width, lineHeight, "", pen.color, fontSize), original = null)
    }

    private fun startTextEdit(
        box: TextBox,
        original: TextBox?,
    ) {
        editingOriginal = original
        editingText = box
        canvas?.setEditingText(box)
    }

    fun updateEditingText(text: String) {
        val box = editingText ?: return
        editingText = box.copy(text = text, height = measured(box.copy(text = text)))
    }

    /** Moves the open box by (dx, dy) page units, keeping it on the page. */
    fun moveEditingText(
        dx: Float,
        dy: Float,
    ) {
        val box = editingText ?: return
        val meta = currentPage ?: return
        val x = (box.x + dx).coerceIn(0f, (meta.width - box.width).coerceAtLeast(0f))
        val y = (box.y + dy).coerceIn(0f, (meta.height - box.height).coerceAtLeast(0f))
        editingText = box.copy(x = x, y = y)
    }

    /** Saves the open box: new, changed or (when emptied) deleted, as one undo step. */
    fun finishTextEdit() {
        val draft = editingText ?: return
        val original = editingOriginal
        val saved = draft.copy(height = measured(draft))
        val change =
            when {
                saved.text.isBlank() -> {
                    original?.let { PageChange(emptyList(), emptyList(), removedTexts = listOf(it)) }
                }

                original == null -> {
                    PageChange(emptyList(), emptyList(), addedTexts = listOf(saved))
                }

                saved != original -> {
                    PageChange(emptyList(), emptyList(), addedTexts = listOf(saved), removedTexts = listOf(original))
                }

                else -> {
                    null
                }
            }
        // Commit while the box is still hidden, then show it: the page then never shows the old text again.
        change?.let { commit(it, recordUndo = true) }
        closeTextEditor()
    }

    fun deleteEditingText() {
        val original = editingOriginal
        if (original != null) commit(PageChange(emptyList(), emptyList(), removedTexts = listOf(original)), recordUndo = true)
        closeTextEditor()
    }

    private fun closeTextEditor() {
        editingText = null
        editingOriginal = null
        canvas?.setEditingText(null)
    }

    private fun measured(box: TextBox): Float = canvas?.measureTextHeight(box.text, box.width, box.fontSize) ?: box.height

    // --- Pictures (decision 0008) ------------------------------------------------------------------------

    /** The picture being moved or resized, or null. The canvas draws it; the editor adds the frame and handles. */
    var editingImage by mutableStateOf<ImageBox?>(null)
        private set
    private var imageOriginal: ImageBox? = null

    /** Set by the screen: opens the system photo picker. */
    var onPickImage: (() -> Unit)? = null

    /** Where the next picked picture goes (its center), in page units; null means the middle of the page. */
    private var pendingImagePoint: Pair<Float, Float>? = null

    /** The Image tool button: choose a picture for the middle of the page. */
    fun pickImage() {
        if (readOnly) return
        selectTool(Tool.IMAGE)
        pendingImagePoint = null
        onPickImage?.invoke()
    }

    private fun onImageTap(
        pageX: Float,
        pageY: Float,
    ) {
        val wasEditing = editingImage != null
        finishImageEdit()
        val hit = content?.imageAt(pageX, pageY)
        when {
            hit != null -> {
                startImageEdit(hit)
            }

            !wasEditing -> {
                pendingImagePoint = pageX to pageY
                onPickImage?.invoke()
            }
        }
    }

    /**
     * Copies the picked picture unchanged into the notebook, places it fitted to the page and opens it for
     * moving and resizing. The insert is saved at once (its own undo step).
     */
    suspend fun insertImage(
        mimeType: String?,
        open: () -> java.io.InputStream,
    ) {
        val asset =
            try {
                repository.importAsset(notebookId, extensionFor(mimeType), open)
            } catch (e: java.io.IOException) {
                android.util.Log.w(TAG, "Picture could not be copied", e)
                return
            }
        val size = withContext(renderDispatcher) { images.pixelSize(asset) } ?: return
        val page = content ?: return
        val meta = currentPage ?: return
        val (width, height) =
            ImageBox.fittedSize(
                size.width,
                size.height,
                meta.width * ImageBox.INITIAL_PAGE_SHARE,
                meta.height * ImageBox.INITIAL_PAGE_SHARE,
            )
        val (cx, cy) = pendingImagePoint ?: (meta.width / 2f to meta.height / 2f)
        pendingImagePoint = null
        val x = (cx - width / 2f).coerceIn(0f, (meta.width - width).coerceAtLeast(0f))
        val y = (cy - height / 2f).coerceIn(0f, (meta.height - height).coerceAtLeast(0f))
        val box = ImageBox(page.nextStrokeId(), x, y, width, height, asset)
        finishEdits()
        commit(PageChange(emptyList(), emptyList(), addedImages = listOf(box)), recordUndo = true)
        if (tool != Tool.IMAGE) selectTool(Tool.IMAGE)
        startImageEdit(box)
    }

    private fun startImageEdit(box: ImageBox) {
        imageOriginal = box
        editingImage = box
        canvas?.setEditingImage(box)
    }

    /** Moves the open picture by (dx, dy) page units, keeping it on the page. */
    fun moveEditingImage(
        dx: Float,
        dy: Float,
    ) {
        val box = editingImage ?: return
        val meta = currentPage ?: return
        val x = (box.x + dx).coerceIn(0f, (meta.width - box.width).coerceAtLeast(0f))
        val y = (box.y + dy).coerceIn(0f, (meta.height - box.height).coerceAtLeast(0f))
        update(box.copy(x = x, y = y))
    }

    /** Grows or shrinks the open picture from its bottom-right corner, keeping its aspect ratio and the page. */
    fun resizeEditingImage(dx: Float) {
        val box = editingImage ?: return
        val meta = currentPage ?: return
        val maxWidth = minOf(meta.width - box.x, (meta.height - box.y) * box.width / box.height)
        update(box.resizedToWidth((box.width + dx).coerceAtMost(maxWidth)))
    }

    private fun update(box: ImageBox) {
        editingImage = box
        canvas?.setEditingImage(box)
        viewportTick++
    }

    fun finishImageEdit() {
        val draft = editingImage ?: return
        val original = imageOriginal
        if (original != null && draft != original) {
            commit(PageChange(emptyList(), emptyList(), addedImages = listOf(draft), removedImages = listOf(original)), recordUndo = true)
        }
        closeImageEditor()
    }

    fun deleteEditingImage() {
        val original = imageOriginal
        if (original != null) commit(PageChange(emptyList(), emptyList(), removedImages = listOf(original)), recordUndo = true)
        closeImageEditor()
    }

    private fun closeImageEditor() {
        editingImage = null
        imageOriginal = null
        canvas?.setEditingImage(null)
    }

    /** Ends text and picture editing, saving what changed. */
    internal fun finishEdits() {
        finishTextEdit()
        finishImageEdit()
    }

    private fun extensionFor(mimeType: String?): String =
        when (mimeType?.lowercase()) {
            "image/jpeg", "image/jpg" -> "jpg"
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            "image/heic" -> "heic"
            "image/heif" -> "heif"
            "image/avif" -> "avif"
            else -> "img"
        }

    // --- Pages -------------------------------------------------------------------------------------------

    /** A small picture of a page for the pages panel. Call from the main thread. */
    suspend fun thumbnail(
        page: PageMeta,
        widthPx: Int,
    ): androidx.compose.ui.graphics.ImageBitmap {
        // Copied here, on the main thread, because the page content is only changed on the main thread.
        val live =
            content
                ?.takeIf {
                    currentPage?.id == page.id
                }?.let { PageThumbnails.LivePage(it.strokes.toList(), it.texts.toList(), it.images.toList()) }
        return thumbnails.thumbnail(page, widthPx, live)
    }

    /** Captures the loaded page on the main thread and writes a shareable PNG on a background lane. */
    suspend fun exportCurrentPagePng(destination: File) {
        check(pageLoaded) { "No page is loaded" }
        val page = checkNotNull(currentPage)
        finishEraseDrag()
        finishEdits()
        val snapshot = checkNotNull(content).snapshot(clock())
        pagePngExporter.write(page, snapshot, destination)
    }

    suspend fun addPageAfterCurrent() {
        val current = currentPage ?: meta?.pages?.getOrNull(pageIndex) ?: return
        val page = current.nextPaperPage()
        repository.addPage(notebookId, pageIndex + 1, page)
        goToPage(pageIndex + 1)
    }

    suspend fun deleteCurrentPage() {
        closeTextEditor()
        closeImageEditor()
        val page = currentPage ?: return
        val notebook = meta ?: return
        if (notebook.pages.size <= 1) return
        val index = pageIndex
        content = null
        currentPage = null
        histories.remove(page.id)
        thumbnails.invalidate(page.id)
        repository.deletePage(notebookId, page.pageId)
        goToPage(index.coerceAtMost((meta?.pages?.lastIndex ?: 0)))
    }

    suspend fun changeTemplate(template: me.myraclez.betternotes.core.model.PaperTemplate) {
        val page = currentPage ?: return
        if (page.isPdfPage) return // PDF pages keep their PDF background (decision 0013).
        val updated = page.copy(template = template)
        repository.update(notebookId) { m -> m.copy(pages = m.pages.map { if (it.id == page.id) updated else it }) }
        currentPage = updated
        content?.let { canvas?.show(updated, it, keepZoom = true) }
    }

    /** Long logs (many erases and undos) are rewritten as one snapshot when the user leaves the page. */
    private fun maybeCompactCurrentPage() {
        val page = content ?: return
        val pageMeta = currentPage ?: return
        if (page.appliedEntries < COMPACT_AFTER_ENTRIES) return
        val snapshot = page.snapshot(clock())
        scope.launch { repository.compactPage(notebookId, pageMeta.pageId, snapshot) }
    }

    fun unlockPdf(password: String) {
        val asset = lockedPdf ?: return
        scope.launch {
            if (pdfs.unlock(asset, password)) {
                lockedPdf = null
                wrongPdfPassword = false
                thumbnails.invalidateAll()
                pdfVersion++
                canvas?.pdfSource = pdfs // Redraws the tiles.
                currentPage?.let(::loadLinks)
            } else {
                wrongPdfPassword = true
            }
        }
    }

    /** Cancelled prompt: the pages show "PDF missing" until the notebook is opened again. */
    fun skipLockedPdf() {
        lockedPdf = null
        wrongPdfPassword = false
    }

    /** Called when the editor closes; pending records are already queued and finish in the background. */
    fun close() {
        finishEraseDrag()
        finishEdits()
        maybeCompactCurrentPage()
        pdfs.close()
    }

    private companion object {
        const val MAX_SEARCH_HIGHLIGHTS = 512
        const val TOUCH_INTERVAL_MILLIS = 5_000L
        const val DUPLICATE_OFFSET = 20f

        // Page units around a PDF link that still count as a tap on it; fingers are wider than links.
        const val LINK_SLOP = 6f
        const val TAG = "EditorController"
        const val COMPACT_AFTER_ENTRIES = 400

        /** Space kept between a new text box and the right page edge. */
        const val TEXT_MARGIN = 24f
        const val LINE_HEIGHT_GUESS = 1.2f
    }
}
