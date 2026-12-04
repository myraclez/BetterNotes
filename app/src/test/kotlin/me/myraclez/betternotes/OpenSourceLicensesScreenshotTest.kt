package me.myraclez.betternotes

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.Dispatchers
import me.myraclez.betternotes.core.model.AppSettings
import me.myraclez.betternotes.core.storage.SettingsRepository
import me.myraclez.betternotes.design.BnTheme
import me.myraclez.betternotes.settings.SettingsScreen
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OpenSourceLicensesScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule val temp = TemporaryFolder()

    @Test
    @Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi")
    fun tabletShowsBundledPdfiumTextAndReturnsToAbout() {
        openLicenses()
        capture("open-source-licenses.png")

        compose.onNodeWithText("PDFium").performClick()
        waitForText("Copyright 2014 The PDFium Authors")
        capture("pdfium-license.png")
        compose
            .onNode(hasScrollToIndexAction())
            .performScrollToNode(hasText("limitations under the License.", substring = true))

        pressBack()
        compose.onNodeWithText("PDFium").assertIsDisplayed()
        compose.onNodeWithText("FreeType").performScrollTo().performClick()
        waitForText("The FreeType Project LICENSE")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("copyright © <year>", substring = true))
        pressBack()
        pressBack()
        compose.onNodeWithText("BetterNotes").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w411dp-h891dp-port-mdpi")
    fun phoneShowsApacheTextAndCanScrollToBothPartsOfTheJpegLicense() {
        openLicenses()
        capture("phone-open-source-licenses.png")

        compose.onNodeWithText("AndroidX").performClick()
        waitForText("Version 2.0, January 2004")
        capture("phone-androidx-license.png")
        compose.onNodeWithText("Open source licenses").performClick()

        compose.onNodeWithText("libjpeg-turbo").performScrollTo().performClick()
        waitForText("libjpeg-turbo Licenses")
        compose
            .onNode(hasScrollToIndexAction())
            .performScrollToNode(hasText("The Independent JPEG Group's JPEG software", substring = true))
        pressBack()
        compose.onNodeWithText("libjpeg-turbo").assertIsDisplayed()

        pressBack()
        compose.onNodeWithText("BetterNotes").assertIsDisplayed()
        pressBack()
        compose.onNodeWithText("About").assertIsDisplayed()
    }

    private fun openLicenses() {
        val settings = SettingsRepository(temp.root, Dispatchers.IO)
        compose.setContent {
            BnTheme { SettingsScreen(settings, AppSettings(), "0.1.0", Dispatchers.IO, onBack = {}) }
        }
        compose.onNodeWithText("About").performClick()
        compose.onNodeWithText("Open source licenses").performClick()
    }

    private fun waitForText(text: String) {
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun pressBack() {
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
    }

    private fun capture(fileName: String) {
        val options = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))
        compose.onRoot().captureRoboImage("src/test/screenshots/$fileName", roborazziOptions = options)
    }
}
