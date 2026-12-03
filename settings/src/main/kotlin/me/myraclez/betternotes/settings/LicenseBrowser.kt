package me.myraclez.betternotes.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.CoroutineDispatcher
import me.myraclez.betternotes.design.Bn
import me.myraclez.betternotes.design.BnIcon
import me.myraclez.betternotes.design.BnIcons
import me.myraclez.betternotes.design.BnSizes
import me.myraclez.betternotes.design.BnType
import me.myraclez.betternotes.design.SettingsGroup
import me.myraclez.betternotes.design.SettingsRow
import java.io.IOException

private val appComponents =
    listOf(
        LicenseComponent.PDFIUM,
        LicenseComponent.PDFIUM_BINARIES,
        LicenseComponent.ANDROIDX,
        LicenseComponent.KOTLIN,
    )
private val pdfiumComponents = LicenseComponent.entries - appComponents.toSet()

@Composable
internal fun LicenseBrowser(
    license: LicenseComponent?,
    dispatcher: CoroutineDispatcher,
    onBack: () -> Unit,
    onSelect: (LicenseComponent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listScroll = rememberScrollState()
    val listTitle = stringResource(R.string.open_source_licenses)
    Column(modifier.fillMaxWidth()) {
        BackLink(if (license == null) SettingsPage.ABOUT.title else listTitle, onBack)
        Text(
            if (license == null) listTitle else stringResource(license.title),
            style = BnType.settingsTitle,
            color = Bn.colors.text,
            modifier = Modifier.padding(bottom = BnSizes.settingsHeaderSpacing).semantics { heading() },
        )
        if (license == null) {
            Column(Modifier.verticalScroll(listScroll)) {
                SettingsGroup(title = stringResource(R.string.license_app_dependencies)) {
                    appComponents.forEachIndexed { index, component ->
                        val subtitle =
                            when (component) {
                                LicenseComponent.ANDROIDX -> stringResource(R.string.license_androidx_components)
                                LicenseComponent.KOTLIN -> stringResource(R.string.license_kotlin_components)
                                else -> null
                            }
                        LicenseRow(
                            stringResource(component.title),
                            first = index == 0,
                            subtitle = subtitle,
                        ) { onSelect(component) }
                    }
                }
                Spacer(Modifier.height(BnSizes.settingsGroupSpacing))
                SettingsGroup(title = stringResource(R.string.license_pdfium_libraries)) {
                    pdfiumComponents.forEachIndexed { index, component ->
                        LicenseRow(stringResource(component.title), first = index == 0) { onSelect(component) }
                    }
                }
            }
        } else {
            key(license) { LicenseText(license, dispatcher) }
        }
    }
}

@Composable
internal fun LicenseRow(
    title: String,
    first: Boolean = false,
    subtitle: String? = null,
    onClick: () -> Unit,
) {
    SettingsRow(title, subtitle = subtitle, first = first, onClick = onClick) {
        BnIcon(BnIcons.ChevronRight, Bn.colors.textMuted)
    }
}

@Composable
private fun LicenseText(
    license: LicenseComponent,
    dispatcher: CoroutineDispatcher,
) {
    val assets = LocalContext.current.assets
    val text by produceState<List<String>?>(null, assets, dispatcher) {
        value =
            try {
                license.readText(assets, dispatcher)
            } catch (_: IOException) {
                emptyList()
            }
    }
    val blocks = text
    when {
        blocks == null -> {
            Text(
                stringResource(R.string.license_loading),
                style = BnType.body,
                color = Bn.colors.textMuted,
            )
        }

        blocks.isEmpty() -> {
            Text(
                stringResource(R.string.license_unavailable),
                style = BnType.body,
                color = Bn.colors.textMuted,
            )
        }

        else -> {
            LazyColumn(Modifier.fillMaxWidth()) {
                items(blocks) { block -> Text(block, style = BnType.body, color = Bn.colors.text) }
            }
        }
    }
}
