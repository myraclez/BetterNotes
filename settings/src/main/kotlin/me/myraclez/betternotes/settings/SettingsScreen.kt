package me.myraclez.betternotes.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.launch
import me.myraclez.betternotes.core.model.AppSettings
import me.myraclez.betternotes.core.model.EraserMode
import me.myraclez.betternotes.core.model.PaperColors
import me.myraclez.betternotes.core.model.PaperSize
import me.myraclez.betternotes.core.model.PaperTemplate
import me.myraclez.betternotes.core.model.ThemeColors
import me.myraclez.betternotes.core.storage.SettingsRepository
import me.myraclez.betternotes.design.Bn
import me.myraclez.betternotes.design.BnIcon
import me.myraclez.betternotes.design.BnIcons
import me.myraclez.betternotes.design.BnSizes
import me.myraclez.betternotes.design.BnSwitch
import me.myraclez.betternotes.design.BnType
import me.myraclez.betternotes.design.ColorDot
import me.myraclez.betternotes.design.Segmented
import me.myraclez.betternotes.design.SettingsGroup
import me.myraclez.betternotes.design.SettingsRow
import me.myraclez.betternotes.design.isCompact

enum class SettingsPage(val title: String) {
    APPEARANCE("Appearance"),
    WRITING("Writing & Pages"),
    BACKUP("Backup"),
    INTEGRATIONS("ChatGPT & Browser"),
    SHORTCUTS("Keyboard & Gestures"),
    ABOUT("About"),
}

/** Settings (designs: SettingsAppearance, SettingsWriting, SettingsBackup, SettingsIntegrations, SettingsShortcuts). */
@Composable
fun SettingsScreen(
    settingsRepository: SettingsRepository,
    settings: AppSettings,
    versionName: String,
    licenseDispatcher: CoroutineDispatcher,
    onBack: () -> Unit,
) {
    val colors = Bn.colors
    val scope = rememberCoroutineScope()
    val compact = isCompact()
    var selectedPage by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    val page = selectedPage ?: SettingsPage.APPEARANCE.takeUnless { compact }
    var licensesOpen by rememberSaveable { mutableStateOf(false) }
    var license by rememberSaveable { mutableStateOf<LicenseComponent?>(null) }
    val selectPage: (SettingsPage) -> Unit = {
        selectedPage = it
        licensesOpen = false
        license = null
    }
    val goUp: () -> Unit = {
        when {
            license != null -> license = null
            licensesOpen -> licensesOpen = false
            else -> selectedPage = null
        }
    }
    BackHandler(enabled = licensesOpen || (compact && page != null), onBack = goUp)
    val update: ((AppSettings) -> AppSettings) -> Unit = { change -> scope.launch { settingsRepository.update(change) } }

    Row(Modifier.fillMaxSize().background(colors.bgLibrary)) {
        if (!compact) {
            SettingsSidebar(page, onBack, selectPage)
        }
        val pane = Modifier.weight(1f).fillMaxHeight()
        if (licensesOpen) {
            Column(pane.padding(padding(compact))) {
                LicenseBrowser(
                    license,
                    licenseDispatcher,
                    goUp,
                    onSelect = { license = it },
                    modifier = Modifier.widthIn(max = BnSizes.settingsPaneMaxWidth),
                )
            }
        } else {
            Column(pane.verticalScroll(rememberScrollState()).padding(padding(compact))) {
                Column(Modifier.widthIn(max = BnSizes.settingsPaneMaxWidth)) {
                    SettingsHeading(page, compact, onBack, goUp)
                    if (page == null) {
                        SettingsPage.entries.forEach { entry ->
                            NavRow(iconFor(entry), entry.title, active = false) { selectPage(entry) }
                        }
                    } else {
                        PageContent(page, settings, versionName, update, onOpenLicenses = { licensesOpen = true })
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSidebar(
    page: SettingsPage?,
    onBack: () -> Unit,
    selectPage: (SettingsPage) -> Unit,
) {
    val colors = Bn.colors
    Column(
        Modifier
            .width(260.dp)
            .fillMaxHeight()
            .background(colors.bgSidebar)
            .padding(horizontal = 12.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BackLink("Library", onBack)
        Text(
            "Settings",
            style = BnType.sidebarTitle,
            color = colors.text,
            modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 20.dp),
        )
        SettingsPage.entries.forEach { entry ->
            NavRow(iconFor(entry), entry.title, entry == page) { selectPage(entry) }
        }
    }
}

@Composable
private fun SettingsHeading(
    page: SettingsPage?,
    compact: Boolean,
    onBack: () -> Unit,
    goUp: () -> Unit,
) {
    if (compact) {
        if (page == null) BackLink("Library", onBack) else BackLink("Settings", goUp)
    }
    Text(
        page?.title ?: "Settings",
        style = BnType.settingsTitle,
        color = Bn.colors.text,
        modifier =
            if (compact) {
                Modifier.padding(start = 8.dp, top = 8.dp, bottom = BnSizes.settingsHeaderSpacing)
            } else {
                Modifier.padding(bottom = BnSizes.settingsGroupSpacing)
            },
    )
}

private fun padding(compact: Boolean) = if (compact) BnSizes.settingsCompactPanePadding else BnSizes.settingsPanePadding

private fun iconFor(page: SettingsPage): ImageVector = when (page) {
    SettingsPage.APPEARANCE -> BnIcons.Palette
    SettingsPage.WRITING -> BnIcons.Pen
    SettingsPage.BACKUP -> BnIcons.Cloud
    SettingsPage.INTEGRATIONS -> BnIcons.Globe
    SettingsPage.SHORTCUTS -> BnIcons.Keyboard
    SettingsPage.ABOUT -> BnIcons.Info
}

@Composable
private fun NavRow(icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    val colors = Bn.colors
    Row(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) colors.navActive else Color.Transparent)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BnIcon(icon, if (active) Color.White else colors.textSoft)
        Text(label, style = BnType.row, color = if (active) Color.White else colors.textSoft)
    }
}

@Composable
private fun Gap() = Spacer(Modifier.height(BnSizes.settingsGroupSpacing))

@Composable
private fun AppearancePage(settings: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit) {
    SettingsGroup(title = "Colors") {
        SettingsRow("Primary color", subtitle = "Toolbar, tabs, buttons and selection", first = true) {}
        ColorChoices(ThemeColors.primaryChoices, settings.primaryColor) { color -> update { it.copy(primaryColor = color) } }
        SettingsRow("Accent color", subtitle = "Used rarely: notes that are not backed up yet") {}
        ColorChoices(ThemeColors.accentChoices, settings.accentColor) { color -> update { it.copy(accentColor = color) } }
    }
    Gap()
    SettingsGroup(title = "Start") {
        SettingsRow("Start animation", subtitle = "Plays for about 0.8 s on a cold start only", first = true) {
            BnSwitch(settings.startAnimation, { on -> update { it.copy(startAnimation = on) } }, "Start animation")
        }
    }
}

@Composable
private fun ColumnScope.ColorChoices(choices: List<Int>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        choices.forEach { argb ->
            ColorDot(Color(argb), argb == selected, "Color", { onSelect(argb) }, size = 26.dp)
        }
    }
}

@Composable
private fun WritingPage(settings: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit) {
    SettingsGroup(title = "Stylus and touch") {
        SettingsRow("Draw with finger", subtitle = "Turned off automatically once a stylus is used, so your palm cannot draw", first = true) {
            BnSwitch(settings.fingerDraws, { on -> update { it.copy(fingerDraws = on) } }, "Draw with finger")
        }
        SettingsRow("Stylus button erases", subtitle = "Hold the side button to erase") {
            BnSwitch(settings.stylusButtonErases, { on -> update { it.copy(stylusButtonErases = on) } }, "Stylus button erases")
        }
    }
    Gap()
    SettingsGroup(title = "Eraser") {
        SettingsRow("Eraser", first = true, wide = true) {
            Segmented(EraserMode.entries, settings.eraserMode, label = { if (it == EraserMode.STROKE) "Whole stroke" else "Precise" }, onSelect = { mode ->
                update { it.copy(eraserMode = mode) }
            })
        }
        SettingsRow("Erase highlighter only") {
            BnSwitch(settings.eraseHighlighterOnly, { on -> update { it.copy(eraseHighlighterOnly = on) } }, "Erase highlighter only")
        }
    }
    Gap()
    SettingsGroup(title = "New notebooks") {
        SettingsRow("Paper", first = true, wide = true) {
            Segmented(PaperTemplate.entries, settings.defaultTemplate, label = { it.name.lowercase().replaceFirstChar(Char::uppercase) }, onSelect = { t ->
                update { it.copy(defaultTemplate = t) }
            })
        }
        SettingsRow("Paper color", wide = true) {
            Segmented(PaperColors.all, settings.defaultPaperColor, label = {
                when (it) {
                    PaperColors.CREAM -> "Cream"
                    PaperColors.WHITE -> "White"
                    else -> "Dark"
                }
            }, onSelect = { c -> update { it.copy(defaultPaperColor = c) } })
        }
        SettingsRow("Size", wide = true) {
            Segmented(PaperSize.entries, settings.paperSize, label = { it.label }, onSelect = { s -> update { it.copy(defaultPaperSize = s.name) } })
        }
    }
}

@Composable
private fun BackupPage() {
    SettingsGroup(title = "Status") {
        SettingsRow(
            "Everything is saved on this tablet",
            subtitle = "Each stroke is written to storage within a second. No account and no server.",
            first = true,
        ) {}
    }
    Gap()
    SettingsGroup(title = "Cloud and SD card backups") {
        SettingsRow(
            "Coming in milestone M3",
            subtitle = "Encrypted snapshots to Google Drive or a folder you pick. Backups never sync back on their own.",
            first = true,
        ) {}
    }
}

@Composable
private fun IntegrationsPage() {
    SettingsGroup(title = "ChatGPT panel") {
        SettingsRow(
            "Coming in milestone M4",
            subtitle = "Opens with Ctrl+Alt+Right Shift and uses your own OpenAI account. Nothing is sent until you press Send.",
            first = true,
        ) {}
    }
    Gap()
    SettingsGroup(title = "Browser") {
        SettingsRow("Coming in milestone M4", subtitle = "Opens next to your notes with Ctrl+B.", first = true) {}
    }
}

@Composable
private fun ShortcutsPage() {
    val shortcuts = listOf(
        "Undo" to "Ctrl+Z",
        "Redo" to "Ctrl+Shift+Z or Ctrl+Y",
        "Copy selection" to "Ctrl+C",
        "Cut selection" to "Ctrl+X",
        "Paste" to "Ctrl+V",
        "Duplicate selection" to "Ctrl+D",
        "Delete selection" to "Delete",
        "Zoom and scroll" to "Two fingers",
        "Next or previous page" to "Two-finger swipe left or right",
        "Erase with the stylus" to "Hold the side button",
    )
    SettingsGroup(title = "Shortcuts and gestures") {
        shortcuts.forEachIndexed { index, (action, keys) ->
            SettingsRow(action, first = index == 0) { Text(keys, style = BnType.label, color = Bn.colors.textMuted) }
        }
    }
}

@Composable
private fun AboutPage(
    versionName: String,
    onOpenLicenses: () -> Unit,
) {
    SettingsGroup {
        SettingsRow("BetterNotes", subtitle = "Version $versionName", first = true) {}
        SettingsRow(
            "Privacy",
            subtitle =
                "Local-first. No account, no analytics, no telemetry. " +
                    "Your notes never leave this tablet unless you export or back them up.",
        ) {}
        LicenseRow(stringResource(R.string.open_source_licenses), onClick = onOpenLicenses)
    }
}

@Composable
private fun PageContent(
    page: SettingsPage,
    settings: AppSettings,
    versionName: String,
    update: ((AppSettings) -> AppSettings) -> Unit,
    onOpenLicenses: () -> Unit,
) {
    when (page) {
        SettingsPage.APPEARANCE -> AppearancePage(settings, update)
        SettingsPage.WRITING -> WritingPage(settings, update)
        SettingsPage.BACKUP -> BackupPage()
        SettingsPage.INTEGRATIONS -> IntegrationsPage()
        SettingsPage.SHORTCUTS -> ShortcutsPage()
        SettingsPage.ABOUT -> AboutPage(versionName, onOpenLicenses)
    }
}

@Composable
internal fun BackLink(
    label: String,
    onClick: () -> Unit,
) {
    val colors = Bn.colors
    Row(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BnIcon(BnIcons.ChevronLeft, colors.link, size = 16.dp)
        Text(label, style = BnType.row, color = colors.link)
    }
}
