package me.myraclez.betternotes

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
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
import me.myraclez.betternotes.core.model.Tool
import me.myraclez.betternotes.core.storage.NewNotebook
import me.myraclez.betternotes.core.storage.NotebookRepository
import me.myraclez.betternotes.core.storage.NotebookStore
import me.myraclez.betternotes.core.storage.SettingsRepository
import me.myraclez.betternotes.design.BnTheme
import me.myraclez.betternotes.design.TabInfo
import me.myraclez.betternotes.design.TabStrip
import me.myraclez.betternotes.editor.EditorController
import me.myraclez.betternotes.editor.EditorToolbar
import me.myraclez.betternotes.editor.ToolOptionsBar
import me.myraclez.betternotes.library.CoverImages
import me.myraclez.betternotes.pdf.PdfPasswords
import me.myraclez.betternotes.pdf.PdfiumEngine
import me.myraclez.betternotes.library.ImportPdfDialog
import me.myraclez.betternotes.library.LibraryScreen
import me.myraclez.betternotes.library.NewNotebookDialog
import me.myraclez.betternotes.settings.SettingsScreen
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The compact (phone) layouts at 411 × 891 dp, see docs/decisions/0004. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-port-mdpi")
class PhoneScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val temp = TemporaryFolder()

    private val titles = listOf("Vocabeln", "Physik", "Ethik", "Latein", "Random", "Schulplaner", "Mathe", "Musik", "Deutsch")

    private fun repositories(): Pair<NotebookRepository, SettingsRepository> {
        val notebooks = NotebookRepository(NotebookStore(temp.root), Dispatchers.IO) { FIXED_TIME }
        val settings = SettingsRepository(temp.root, Dispatchers.IO)
        runBlocking {
            titles.forEachIndexed { index, title ->
                notebooks.create(NewNotebook(title, CoverColors.all[index % CoverColors.all.size], PaperTemplate.RULED, PaperSize.A4, PaperColors.CREAM))
            }
            settings.load()
        }
        return notebooks to settings
    }

    private val tabs = listOf(TabInfo("1", "Latein"), TabInfo("2", "Deutsch"))

    @Test
    fun library() {
        val (notebooks, settings) = repositories()
        compose.setContent {
            BnTheme {
                LibraryScreen(
                    notebooks,
                    settings,
                    AppSettings(),
                    CoverImages(notebooks, Dispatchers.IO),
                    onImportPdf = {},
                    tabStrip = { TabStrip(tabs, activeId = null, onHome = {}, onSelect = {}, onClose = {}) },
                    onOpen = {},
                    onSettings = {},
                )
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/phone-library.png", roborazziOptions = options)
    }

    @Test
    fun newNotebookDialog() {
        compose.setContent { BnTheme { NewNotebookDialog(AppSettings(), onDismiss = {}, onCreate = {}) } }
        compose.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/phone-new-notebook.png", roborazziOptions = options)
    }

    @Test
    fun importPdfDialog() {
        compose.setContent {
            BnTheme { ImportPdfDialog("Orwell_1984_Analyse.pdf", 3_250_000, FakePdf(24), FakePdf.choices(), onConfirm = {}, onCancel = {}) }
        }
        compose.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/phone-import-pdf.png", roborazziOptions = options)
    }

    @Test
    fun settingsList() {
        val (_, settings) = repositories()
        compose.setContent { BnTheme { SettingsScreen(settings, AppSettings(), "0.1.0", Dispatchers.IO, onBack = {}) } }
        compose.onRoot().captureRoboImage("src/test/screenshots/phone-settings.png", roborazziOptions = options)
    }

    @Test
    fun editorToolbar() {
        val (notebooks, settings) = repositories()
        val id = notebooks.notebooks.value.first().notebookId
        compose.setContent {
            BnTheme {
                val scope = rememberCoroutineScope()
                val controller = remember { EditorController(id, notebooks, settings, scope, PdfiumEngine(), PdfPasswords()) }
                LaunchedEffect(Unit) { controller.selectTool(Tool.PEN) }
                Column(Modifier.background(Color(0xFF1E1E1E))) {
                    TabStrip(tabs, activeId = "2", onHome = {}, onSelect = {}, onClose = {})
                    EditorToolbar(controller, pagesOpen = false, onTogglePages = {}, onAddPage = {}, onAddPageLong = {}, onMore = {})
                    Box(Modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.TopCenter) {
                        ToolOptionsBar(controller, Modifier.padding(top = 8.dp, start = 8.dp, end = 8.dp))
                    }
                }
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/phone-editor-toolbar.png", roborazziOptions = options)
    }

    @Test
    fun startAnimation() {
        compose.mainClock.autoAdvance = false
        compose.setContent { StartAnimation(loading = true) }
        compose.mainClock.advanceTimeBy(300)
        compose.onRoot().captureRoboImage("src/test/screenshots/phone-start-animation.png", roborazziOptions = options)
    }

    /**
     * The launcher icon as a launcher shows it: the middle 72 of the 108 dp adaptive layers, cut to a rounded
     * square. Drawn at 400 dp so details can be compared with the artwork.
     */
    @Test
    fun appIcon() {
        compose.setContent {
            Box(Modifier.size(400.dp).clip(RoundedCornerShape(88.dp)), contentAlignment = Alignment.Center) {
                val layers = Modifier.requiredSize(600.dp)
                Image(painterResource(R.drawable.ic_launcher_background), null, layers, contentScale = ContentScale.FillBounds)
                Image(painterResource(R.drawable.ic_launcher_foreground), null, layers, contentScale = ContentScale.FillBounds)
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/app-icon.png", roborazziOptions = options)
    }

    @Test
    fun outlineSheet() {
        val notebooks = NotebookRepository(NotebookStore(temp.newFolder()), Dispatchers.IO) { FIXED_TIME }
        val settings = SettingsRepository(temp.root, Dispatchers.IO)
        val id = me.myraclez.betternotes.core.model.NotebookId.random()
        runBlocking {
            settings.load()
            val pdf = notebooks.writeAsset(id, "pdf", byteArrayOf(1))
            val pages = FakePdf.choices().selected.sorted().map { me.myraclez.betternotes.core.model.PageMeta.fromPdf(pdf, it, 595f, 842f) }
            notebooks.createImported(me.myraclez.betternotes.core.storage.ImportedNotebook(id, "Orwell 1984 Analyse", CoverColors.all[0], pages))
        }
        val engine = object : me.myraclez.betternotes.pdf.PdfEngine {
            override suspend fun open(file: java.io.File, password: String?) = FakePdf(24)
        }
        compose.setContent {
            BnTheme {
                val scope = rememberCoroutineScope()
                val controller = remember { EditorController(id, notebooks, settings, scope, engine, PdfPasswords()) }
                LaunchedEffect(Unit) {
                    controller.loadOutline()
                    controller.outlineOpen = true
                }
                Box(Modifier.background(Color(0xFF1E1E1E))) {
                    if (controller.outlineOpen) me.myraclez.betternotes.editor.OutlineSheet(controller, onSelect = {})
                }
            }
        }
        compose.waitUntil(timeoutMillis = 5_000) { compose.onAllNodesWithText("Introduction").fetchSemanticsNodes().isNotEmpty() }
        compose.onRoot().captureRoboImage("src/test/screenshots/phone-outline.png", roborazziOptions = options)
    }

    private companion object {
        const val FIXED_TIME = 1_795_550_000_000L
        val options = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))
    }
}
