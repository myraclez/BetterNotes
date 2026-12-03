package me.myraclez.betternotes

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import kotlinx.coroutines.delay
import me.myraclez.betternotes.core.model.NotebookId
import me.myraclez.betternotes.core.model.PageId
import me.myraclez.betternotes.design.Bn
import me.myraclez.betternotes.design.BnTheme
import me.myraclez.betternotes.design.TabInfo
import me.myraclez.betternotes.design.TabStrip
import me.myraclez.betternotes.editor.EditorScreen
import me.myraclez.betternotes.library.LibraryScreen
import me.myraclez.betternotes.library.PdfImportDialogs
import me.myraclez.betternotes.library.PdfImportTarget
import me.myraclez.betternotes.library.rememberPdfImport
import me.myraclez.betternotes.settings.SettingsScreen

/**
 * App shell: theme from settings, open notebook tabs, and which screen shows. Screens are plain state, not a
 * navigation library, because there are only three and tabs keep their order across them.
 */
@Composable
fun BetterNotesRoot(
    container: AppContainer,
    coldStart: Boolean,
    versionName: String,
    incomingPdf: Uri? = null,
    onIncomingPdfTaken: () -> Unit = {},
) {
    val settings by container.settings.settings.collectAsState()
    val loaded by container.notebooks.loaded.collectAsState()
    val notebooks by container.notebooks.notebooks.collectAsState()

    // Saved across process death: open tabs, the active tab ("" = library) and whether settings are open.
    var tabIds by rememberSaveable { mutableStateOf(listOf<String>()) }
    var activeId by rememberSaveable { mutableStateOf("") }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var animationDone by rememberSaveable { mutableStateOf(!coldStart) }

    LaunchedEffect(Unit) {
        if (!animationDone) {
            delay(START_ANIMATION_MILLIS)
            animationDone = true
        }
    }

    // Drop tabs whose notebook was deleted or trashed.
    LaunchedEffect(notebooks, loaded) {
        if (!loaded) return@LaunchedEffect
        val alive = notebooks.filter { !it.isTrashed }.mapTo(HashSet()) { it.id }
        tabIds = tabIds.filter { it in alive }
        if (activeId.isNotEmpty() && activeId !in alive) activeId = ""
    }

    val open: (NotebookId) -> Unit = { id ->
        if (id.value !in tabIds) tabIds = tabIds + id.value
        activeId = id.value
        settingsOpen = false
    }
    val close: (String) -> Unit = { id ->
        val index = tabIds.indexOf(id)
        tabIds = tabIds - id
        if (activeId == id) activeId = tabIds.getOrNull(index.coerceAtMost(tabIds.lastIndex)).orEmpty()
    }

    var jump by remember { mutableStateOf<Pair<NotebookId, PageId>?>(null) }
    val pdfImport = rememberPdfImport(container.pdfImporter, container.notebooks) { id, firstPage ->
        jump = container.notebooks.find(id)?.pages?.getOrNull(firstPage)?.let { id to it.pageId }
        open(id)
    }

    // "Open with" and "Share" (M2-T7): starts once the library is loaded (the dialog lists notebooks) and no other
    // import is running; a file sent during an import waits for it. The dialog can switch to adding pages.
    LaunchedEffect(incomingPdf, loaded, pdfImport.step) {
        val uri = incomingPdf ?: return@LaunchedEffect
        if (loaded && pdfImport.openFile(uri, PdfImportTarget.NewNotebook())) onIncomingPdfTaken()
    }

    BackHandler(enabled = settingsOpen || activeId.isNotEmpty()) {
        if (settingsOpen) settingsOpen = false else activeId = ""
    }

    BnTheme(primary = Color(settings.primaryColor), accent = Color(settings.accentColor)) {
        Box(
            Modifier.fillMaxSize().background(Bn.colors.bgLibrary).windowInsetsPadding(WindowInsets.safeDrawing)
                .onPreviewKeyEvent {
                    container.editorInput.markInput()
                    false
                },
        ) {
            val tabs = tabIds.mapNotNull { id -> notebooks.firstOrNull { it.id == id }?.let { TabInfo(id, it.title) } }
            val tabStrip: @Composable () -> Unit = {
                TabStrip(
                    tabs = tabs,
                    activeId = activeId.ifEmpty { null },
                    onHome = { activeId = "" },
                    onSelect = { activeId = it },
                    onClose = close,
                )
            }
            when {
                !loaded -> {
                    Unit
                }

                settingsOpen -> {
                    SettingsScreen(
                        container.settings,
                        settings,
                        versionName,
                        container.licenseDispatcher,
                        onBack = { settingsOpen = false },
                    )
                }

                // One editor per notebook: switching tabs must never leave the canvas wired to the previous notebook.
                activeId.isNotEmpty() -> {
                    key(activeId) {
                        EditorScreen(
                            notebookId = NotebookId(activeId),
                            repository = container.notebooks,
                            settingsRepository = container.settings,
                            pdfEngine = container.pdf,
                            pdfPasswords = container.pdfPasswords,
                            settings = settings,
                            tabStrip = tabStrip,
                            onNotebookMissing = { close(activeId) },
                            onInsertPdf = { page ->
                                pdfImport.start(PdfImportTarget.AddTo(NotebookId(activeId), page))
                            },
                            openAtPage = jump?.takeIf { it.first.value == activeId }?.second,
                            onOpenedAtPage = { jump = null },
                        )
                    }
                }

                else -> {
                    LibraryScreen(
                        repository = container.notebooks,
                        settingsRepository = container.settings,
                        settings = settings,
                        covers = container.covers,
                        onImportPdf = { folder -> pdfImport.start(PdfImportTarget.NewNotebook(folder)) },
                        tabStrip = tabStrip,
                        onOpen = open,
                        onSettings = { settingsOpen = true },
                        onOpenSearchHit = { id, page ->
                            jump = id to page
                            open(id)
                        },
                    )
                }
            }
            PdfImportDialogs(pdfImport)
        }
        val showAnimation = coldStart && settings.startAnimation && !animationDone
        if (showAnimation || !loaded) StartAnimation(loading = animationDone && !loaded)
    }
}

/** Open question 2 default: about 0.8 s, cold starts only. */
private const val START_ANIMATION_MILLIS = 800L
