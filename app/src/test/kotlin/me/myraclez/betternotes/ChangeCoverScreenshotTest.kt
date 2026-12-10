package me.myraclez.betternotes

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import me.myraclez.betternotes.core.model.AppSettings
import me.myraclez.betternotes.core.model.CoverColors
import me.myraclez.betternotes.core.model.PaperColors
import me.myraclez.betternotes.core.model.PaperSize
import me.myraclez.betternotes.core.model.PaperTemplate
import me.myraclez.betternotes.core.storage.NewNotebook
import me.myraclez.betternotes.core.storage.NotebookRepository
import me.myraclez.betternotes.core.storage.NotebookStore
import me.myraclez.betternotes.core.storage.SettingsRepository
import me.myraclez.betternotes.design.BnTheme
import me.myraclez.betternotes.library.CoverImages
import me.myraclez.betternotes.library.LibraryScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi")
class ChangeCoverScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun savesASelectedCover() = changeCover("change-cover", save = true)

    @Test
    @Config(qualifiers = "w360dp-h800dp-port-mdpi")
    fun phoneCanCancelASelection() = changeCover("phone-change-cover", save = false)

    private fun changeCover(
        screenshot: String,
        save: Boolean,
    ) {
        val repository = NotebookRepository(NotebookStore(temp.root), Dispatchers.IO) { FIXED_TIME }
        val settings = SettingsRepository(temp.root, Dispatchers.IO)
        val request =
            NewNotebook(
                "Lecture notes",
                CoverColors.all.first(),
                PaperTemplate.RULED,
                PaperSize.A4,
                PaperColors.CREAM,
            )
        val notebook = runBlocking { repository.create(request) }
        compose.setContent {
            BnTheme {
                LibraryScreen(
                    repository,
                    settings,
                    AppSettings(),
                    CoverImages(repository, Dispatchers.IO),
                    onImportPdf = {},
                    tabStrip = {},
                    onOpen = {},
                    onSettings = {},
                )
            }
        }

        compose.onNodeWithContentDescription(notebook.title).performSemanticsAction(SemanticsActions.OnLongClick)
        compose.onNodeWithText("Change cover").performClick()
        compose.onNodeWithContentDescription("Green").assertIsSelected()
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Blue").performClick().assertIsSelected()
        compose.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/$screenshot.png", roborazziOptions = options)

        compose.onNodeWithText(if (save) "Save" else "Cancel").performClick()
        val expected = if (save) CoverColors.all[3] else notebook.coverColor
        if (save) compose.waitUntil(5_000) { repository.find(notebook.notebookId)?.coverColor == expected }
        compose.onNodeWithText("Change cover").assertDoesNotExist()
        assertEquals(expected, repository.find(notebook.notebookId)?.coverColor)
    }

    private companion object {
        val options = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))
        const val FIXED_TIME = 1_798_022_400_000L
    }
}
