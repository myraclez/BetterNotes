package me.myraclez.betternotes

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import me.myraclez.betternotes.editor.EditorController
import me.myraclez.betternotes.editor.EditorToolbar
import me.myraclez.betternotes.editor.PagesPanel
import me.myraclez.betternotes.editor.ToolOptionsBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import me.myraclez.betternotes.core.model.AppSettings
import me.myraclez.betternotes.core.model.CoverColors
import me.myraclez.betternotes.core.model.PaperColors
import me.myraclez.betternotes.core.model.PaperSize
import me.myraclez.betternotes.core.model.PaperTemplate
import me.myraclez.betternotes.core.model.NotebookId
import me.myraclez.betternotes.core.model.PageMeta
import me.myraclez.betternotes.core.storage.ImportedNotebook
import me.myraclez.betternotes.core.storage.NewNotebook
import me.myraclez.betternotes.core.storage.NotebookRepository
import me.myraclez.betternotes.core.storage.NotebookStore
import me.myraclez.betternotes.core.storage.SettingsRepository
import me.myraclez.betternotes.design.BnTheme
import me.myraclez.betternotes.design.PasswordDialog
import me.myraclez.betternotes.design.TabInfo
import me.myraclez.betternotes.design.TabStrip
import me.myraclez.betternotes.library.CoverImages
import me.myraclez.betternotes.pdf.PdfPasswords
import me.myraclez.betternotes.pdf.PdfEngine
import me.myraclez.betternotes.pdf.PdfiumEngine
import me.myraclez.betternotes.library.ImportPdfDialog
import me.myraclez.betternotes.library.PdfImportTarget
import me.myraclez.betternotes.library.LibraryScreen
import me.myraclez.betternotes.library.NewNotebookDialog
import me.myraclez.betternotes.settings.SettingsScreen
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream

/**
 * Screenshot tests at the design's 1280 × 800 tablet size. Approved images live in app/src/test/screenshots and are
 * compared with the design artboards (docs/design). `./gradlew recordRoborazziDebug` re-records them.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi")
class ScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val temp = TemporaryFolder()

    private val titles = listOf(
        "Vocabeln", "Physik", "Ethik", "Latein", "Random", "Schulplaner", "Mathe Übungsheft", "Mathe Theorieheft",
        "Musik", "Deutsch", "Informatik", "Chemie",
    )

    private fun repositories(): Pair<NotebookRepository, SettingsRepository> {
        // A fixed clock keeps dates in the images stable between runs.
        val notebooks = NotebookRepository(NotebookStore(temp.root), Dispatchers.IO) { FIXED_TIME }
        val settings = SettingsRepository(temp.root, Dispatchers.IO)
        runBlocking {
            titles.forEachIndexed { index, title ->
                notebooks.create(NewNotebook(title, CoverColors.all[index % CoverColors.all.size], PaperTemplate.RULED, PaperSize.A4, PaperColors.CREAM))
            }
            notebooks.find(notebooks.notebooks.value[1].notebookId)?.let { notebooks.setFavorite(it.notebookId, true) }
            settings.load()
        }
        return notebooks to settings
    }

    private fun tabs(): @Composable () -> Unit = {
        TabStrip(
            tabs = listOf(TabInfo("1", "Latein"), TabInfo("2", "Deutsch"), TabInfo("3", "Schulplaner_2026-2027")),
            activeId = null,
            onHome = {},
            onSelect = {},
            onClose = {},
        )
    }

    @Test
    fun library() {
        val (notebooks, settings) = repositories()
        compose.setContent {
            BnTheme {
                LibraryScreen(notebooks, settings, AppSettings(), CoverImages(notebooks, Dispatchers.IO), onImportPdf = {}, tabStrip = tabs(), onOpen = {}, onSettings = {})
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/library.png", roborazziOptions = options)
    }

    @Test
    fun libraryFolders() {
        val (notebooks, settings) = repositories()
        runBlocking {
            val school = notebooks.createFolder("School", "")
            notebooks.createFolder("Projects", "")
            notebooks.createFolder("Maths", school.id)
            notebooks.notebooks.value.take(3).forEach { notebooks.moveToFolder(it.notebookId, school.id) }
        }
        compose.setContent {
            BnTheme {
                LibraryScreen(notebooks, settings, AppSettings(), CoverImages(notebooks, Dispatchers.IO), onImportPdf = {}, tabStrip = tabs(), onOpen = {}, onSettings = {})
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/library-folders.png", roborazziOptions = options)

        compose.onNodeWithContentDescription("School").performClick()
        compose.onRoot().captureRoboImage("src/test/screenshots/library-folder-open.png", roborazziOptions = options)
    }

    @Test
    fun libraryWithImportedPdf() {
        val notebooks = NotebookRepository(NotebookStore(temp.newFolder()), Dispatchers.IO) { FIXED_TIME }
        val (_, settings) = repositories()
        val covers = CoverImages(notebooks, Dispatchers.IO)
        runBlocking {
            notebooks.create(NewNotebook("Physik", CoverColors.all[3], PaperTemplate.RULED, PaperSize.A4, PaperColors.CREAM))
            val id = NotebookId.random()
            val pdf = notebooks.writeAsset(id, "pdf", byteArrayOf(1))
            val cover = notebooks.writeAsset(id, "png", fakePdfCover())
            val page = PageMeta.fromPdf(pdf, 0, 595f, 842f)
            val imported = notebooks.createImported(ImportedNotebook(id, "Lecture 3", CoverColors.all[0], listOf(page), coverImage = cover))
            covers.load(imported) // So the first frame already shows it.
        }
        compose.setContent {
            BnTheme {
                LibraryScreen(notebooks, settings, AppSettings(), covers, onImportPdf = {}, tabStrip = tabs(), onOpen = {}, onSettings = {})
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/library-pdf.png", roborazziOptions = options)
    }

    /** A white page with a heading and lines of text, as a PDF's first page would look. */
    private fun fakePdfCover(): ByteArray {
        val bitmap = Bitmap.createBitmap(320, 452, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(android.graphics.Color.WHITE)
        val ink = Paint().apply { color = 0xFF2B2B2B.toInt() }
        canvas.drawRect(32f, 40f, 220f, 58f, ink)
        ink.color = 0xFF9A9A9A.toInt()
        for (line in 0 until 16) canvas.drawRect(32f, 90f + line * 20f, if (line % 5 == 4) 180f else 288f, 96f + line * 20f, ink)
        return ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.toByteArray()
        }
    }

    @Test
    fun pdfPasswordDialog() {
        compose.setContent {
            BnTheme {
                PasswordDialog(
                    title = "Password needed",
                    message = "“Lecture 3” is protected. BetterNotes keeps the password only until the app closes.",
                    wrongPassword = true,
                    onUnlock = {},
                    onDismiss = {},
                    confirm = "Import",
                )
            }
        }
        compose.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/pdf-password.png", roborazziOptions = options)
    }

    @Test
    fun importPdfDialog() {
        val (notebooks, settings) = repositories()
        val pdf = FakePdf(24)
        val choices = FakePdf.choices()
        compose.setContent {
            BnTheme {
                LibraryScreen(notebooks, settings, AppSettings(), CoverImages(notebooks, Dispatchers.IO), onImportPdf = {}, tabStrip = tabs(), onOpen = {}, onSettings = {})
                ImportPdfDialog("Orwell_1984_Analyse.pdf", 3_250_000, pdf, choices, onConfirm = {}, onCancel = {})
            }
        }
        compose.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/import-pdf.png", roborazziOptions = options)
    }

    @Test
    fun importPdfDialogAddMode() {
        val (notebooks, _) = repositories()
        val deutsch = notebooks.notebooks.value.first { it.title == "Deutsch" }
        val choices = FakePdf.choices(PdfImportTarget.AddTo(deutsch.notebookId, currentPage = 3), notebooks.notebooks.value)
        compose.setContent {
            BnTheme { ImportPdfDialog("Orwell_1984_Analyse.pdf", 3_250_000, FakePdf(24), choices, onConfirm = {}, onCancel = {}) }
        }
        compose.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/import-pdf-add.png", roborazziOptions = options)
    }

    @Test
    fun newNotebookDialog() {
        compose.setContent {
            BnTheme { NewNotebookDialog(AppSettings(), onDismiss = {}, onCreate = {}) }
        }
        compose.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/new-notebook.png", roborazziOptions = options)
    }

    @Test
    fun settingsAppearance() {
        val (_, settings) = repositories()
        compose.setContent {
            BnTheme { SettingsScreen(settings, AppSettings(), "0.1.0", Dispatchers.IO, onBack = {}) }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/settings-appearance.png", roborazziOptions = options)
    }

    @Test
    fun startAnimation() {
        compose.mainClock.autoAdvance = false
        compose.setContent { Column { StartAnimation(loading = true) } }
        compose.mainClock.advanceTimeBy(300)
        compose.onRoot().captureRoboImage("src/test/screenshots/start-animation.png", roborazziOptions = options)
    }

    @Test
    fun editorToolbar() {
        val (notebooks, settings) = repositories()
        val id = notebooks.notebooks.value.first().notebookId
        compose.setContent {
            BnTheme {
                val scope = androidx.compose.runtime.rememberCoroutineScope()
                val controller = androidx.compose.runtime.remember { EditorController(id, notebooks, settings, scope, PdfiumEngine(), PdfPasswords()) }
                androidx.compose.runtime.LaunchedEffect(Unit) { controller.selectTool(me.myraclez.betternotes.core.model.Tool.PEN) }
                Column(androidx.compose.ui.Modifier.background(androidx.compose.ui.graphics.Color(0xFF1E1E1E))) {
                    TabStrip(
                        tabs = listOf(TabInfo("1", "Latein"), TabInfo("2", "Deutsch"), TabInfo("3", "Schulplaner_2026-2027")),
                        activeId = "2",
                        onHome = {},
                        onSelect = {},
                        onClose = {},
                    )
                    EditorToolbar(controller, pagesOpen = false, onTogglePages = {}, onAddPage = {}, onAddPageLong = {}, onMore = {})
                    androidx.compose.foundation.layout.Box(
                        androidx.compose.ui.Modifier.fillMaxWidth().height(80.dp),
                        contentAlignment = androidx.compose.ui.Alignment.TopCenter,
                    ) { ToolOptionsBar(controller, androidx.compose.ui.Modifier.padding(top = 8.dp)) }
                }
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/editor-toolbar.png", roborazziOptions = options)
    }

    @Test
    fun pagesPanelOutline() {
        val notebooks = NotebookRepository(NotebookStore(temp.newFolder()), Dispatchers.IO) { FIXED_TIME }
        val (_, settings) = repositories()
        val id = NotebookId.random()
        runBlocking {
            val pdf = notebooks.writeAsset(id, "pdf", byteArrayOf(1))
            // Page 12 (index 11) was left out at import, so "The room above the shop" is dimmed.
            val pages = FakePdf.choices().selected.sorted().map { PageMeta.fromPdf(pdf, it, 595f, 842f) }
            notebooks.createImported(ImportedNotebook(id, "Orwell 1984 Analyse", CoverColors.all[0], pages))
        }
        val engine = object : PdfEngine {
            override suspend fun open(file: java.io.File, password: String?) = FakePdf(24)
        }
        compose.setContent {
            BnTheme {
                val scope = androidx.compose.runtime.rememberCoroutineScope()
                val controller = androidx.compose.runtime.remember { EditorController(id, notebooks, settings, scope, engine, PdfPasswords()) }
                // Outline first: page pictures need the native ink renderer, which does not load on the JVM.
                var ready by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    controller.loadOutline()
                    controller.outlineOpen = true
                    ready = true
                }
                androidx.compose.foundation.layout.Row(androidx.compose.ui.Modifier.height(560.dp)) {
                    if (ready) PagesPanel(controller, onSelect = {}, onAdd = {})
                }
            }
        }
        compose.waitUntil(timeoutMillis = 5_000) { compose.onAllNodesWithText("Introduction").fetchSemanticsNodes().isNotEmpty() }
        compose.onRoot().captureRoboImage("src/test/screenshots/pages-outline.png", roborazziOptions = options)
    }

    @Test
    fun editorTabStrip() {
        compose.setContent {
            BnTheme {
                TabStrip(
                    tabs = listOf(TabInfo("1", "Latein"), TabInfo("2", "Deutsch"), TabInfo("3", "Schulplaner_2026-2027")),
                    activeId = "2",
                    onHome = {},
                    onSelect = {},
                    onClose = {},
                )
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/editor-tabs.png", roborazziOptions = options)
    }

    private companion object {
        const val FIXED_TIME = 1_795_550_000_000L

        // Tolerates anti-aliasing differences between Windows and Linux (CI) font rendering.
        val options = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))
    }
}
