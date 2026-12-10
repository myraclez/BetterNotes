package me.myraclez.betternotes.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.myraclez.betternotes.core.model.CoverColors
import me.myraclez.betternotes.design.Bn
import me.myraclez.betternotes.design.BnDialog
import me.myraclez.betternotes.design.BnType
import me.myraclez.betternotes.design.NotebookCover
import me.myraclez.betternotes.design.PillButton
import java.io.IOException

@Composable
internal fun ChangeCoverDialog(
    currentColor: Int?,
    onDismiss: () -> Unit,
    onSave: suspend (Int) -> Boolean,
) {
    var selected by rememberSaveable { mutableStateOf(currentColor) }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val save: () -> Unit = {
        val color = selected
        if (!saving && color != null && color != currentColor) {
            saving = true
            failed = false
            scope.launch {
                val saved =
                    try {
                        onSave(color)
                    } catch (_: IOException) {
                        false
                    }
                saving = false
                if (saved) onDismiss() else failed = true
            }
        }
    }

    BnDialog(
        onDismiss = { if (!saving) onDismiss() },
        modifier = Modifier.widthIn(max = 468.dp).fillMaxWidth(DIALOG_WIDTH),
    ) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.change_cover), style = BnType.groupTitle, color = Bn.colors.text)
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                CoverChoices(selected, onSelect = { if (!saving) selected = it }, compact = true)
            }
            if (failed) {
                Text(
                    stringResource(R.string.cover_save_failed),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = BnType.body,
                    color = Bn.colors.danger,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                PillButton(stringResource(R.string.cover_cancel), onDismiss, enabled = !saving, height = 48.dp)
                PillButton(
                    stringResource(R.string.cover_save),
                    save,
                    filled = true,
                    enabled = !saving && selected != null && selected != currentColor,
                    height = 48.dp,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CoverChoices(
    selected: Int?,
    onSelect: (Int) -> Unit,
    compact: Boolean,
) {
    val labels = stringArrayResource(R.array.cover_color_names)
    val spacing = if (compact) 8.dp else 16.dp
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalArrangement = Arrangement.spacedBy(spacing),
    ) {
        CoverColors.all.forEachIndexed { index, color ->
            Choice(selected = color == selected, description = labels[index], onClick = { onSelect(color) }) {
                NotebookCover(
                    Color(color),
                    width = if (compact) 48.dp else 66.dp,
                    height = if (compact) 61.dp else 84.dp,
                    showStar = false,
                )
            }
        }
    }
}

private const val DIALOG_WIDTH = 0.94f
