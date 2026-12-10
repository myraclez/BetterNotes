package me.myraclez.betternotes.library

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import me.myraclez.betternotes.core.model.AppSettings
import me.myraclez.betternotes.core.model.CoverColors
import me.myraclez.betternotes.core.model.PaperColors
import me.myraclez.betternotes.core.model.PaperGeometry
import me.myraclez.betternotes.core.model.PaperSize
import me.myraclez.betternotes.core.model.PaperTemplate
import me.myraclez.betternotes.core.storage.NewNotebook
import me.myraclez.betternotes.design.Bn
import me.myraclez.betternotes.design.BnDialog
import me.myraclez.betternotes.design.BnTextField
import me.myraclez.betternotes.design.BnType
import me.myraclez.betternotes.design.NotebookCover
import me.myraclez.betternotes.design.PillButton
import me.myraclez.betternotes.design.Segmented
import me.myraclez.betternotes.design.isCompact

/** Create dialog (design: NewNotebook): title, cover and paper on the left, choices on the right. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewNotebookDialog(settings: AppSettings, onDismiss: () -> Unit, onCreate: (NewNotebook) -> Unit) {
    val colors = Bn.colors
    var title by remember { mutableStateOf("") }
    var cover by remember { mutableIntStateOf(CoverColors.all.first()) }
    var template by remember { mutableStateOf(settings.defaultTemplate) }
    var paperColor by remember { mutableIntStateOf(settings.defaultPaperColor) }
    var size by remember { mutableStateOf(settings.paperSize) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val create = { onCreate(NewNotebook(title, cover, template, size, paperColor)) }

    if (isCompact()) {
        // Phones: one scrolling column with the same choices, buttons pinned at the bottom.
        BnDialog(onDismiss = onDismiss, modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.92f)) {
            Column {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp)) {
                    Label("Title")
                    BnTextField(
                        value = title,
                        onValueChange = { title = it },
                        placeholder = "Untitled notebook",
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                        onDone = create,
                    )
                    Spacer(Modifier.height(22.dp))
                    GroupTitle("Cover")
                    CoverChoices(cover, onSelect = { cover = it }, compact = true)
                    Spacer(Modifier.height(22.dp))
                    GroupTitle("Paper")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        PaperTemplate.entries.forEach { t ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Choice(selected = t == template, description = templateLabel(t), onClick = { template = t }) {
                                    PaperSample(t, paperColor, Modifier.size(56.dp, 72.dp))
                                }
                                Text(templateLabel(t), style = BnType.small, color = colors.textDim, modifier = Modifier.padding(top = 6.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Text("Paper color", style = BnType.label, color = colors.textDim, modifier = Modifier.padding(bottom = 8.dp))
                    Segmented(PaperColors.all, paperColor, label = ::paperColorLabel, onSelect = { paperColor = it })
                    Spacer(Modifier.height(14.dp))
                    Text("Size", style = BnType.label, color = colors.textDim, modifier = Modifier.padding(bottom = 8.dp))
                    Segmented(PaperSize.entries, size, label = { it.label }, onSelect = { size = it })
                }
                Row(
                    Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                ) {
                    PillButton("Cancel", onDismiss)
                    PillButton("Create", create, filled = true)
                }
            }
        }
        return
    }

    BnDialog(onDismiss = onDismiss, modifier = Modifier.width(860.dp).height(640.dp)) {
        Column {
            Row(Modifier.weight(1f)) {
                Column(
                    Modifier
                        .width(264.dp)
                        .fillMaxHeight()
                        .background(colors.bgDialogSide)
                        .padding(start = 22.dp, end = 22.dp, top = 26.dp),
                ) {
                    Label("Title")
                    BnTextField(
                        value = title,
                        onValueChange = { title = it },
                        placeholder = "Untitled notebook",
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                        onDone = create,
                    )
                    Spacer(Modifier.height(26.dp))
                    Label("Cover")
                    PreviewBox(selected = true) {
                        NotebookCover(Color(cover), width = 110.dp, height = 140.dp, label = title.ifBlank { null }, showStar = false)
                    }
                    Spacer(Modifier.height(22.dp))
                    Label("Paper")
                    PreviewBox(selected = false) { PaperSample(template, paperColor, Modifier.size(110.dp, 140.dp)) }
                }
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(colors.bgDialogMain)
                        .verticalScroll(rememberScrollState())
                        .padding(26.dp),
                ) {
                    GroupTitle("Cover")
                    CoverChoices(cover, onSelect = { cover = it }, compact = false)
                    Spacer(Modifier.height(26.dp))
                    GroupTitle("Paper")
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        PaperTemplate.entries.forEach { t ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Choice(selected = t == template, description = templateLabel(t), onClick = { template = t }) {
                                    PaperSample(t, paperColor, Modifier.size(84.dp, 106.dp))
                                }
                                Text(templateLabel(t), style = BnType.small, color = colors.textDim, modifier = Modifier.padding(top = 8.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(22.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("Paper color", style = BnType.label, color = colors.textDim)
                        Segmented(PaperColors.all, paperColor, label = ::paperColorLabel, onSelect = { paperColor = it })
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("Size", style = BnType.label, color = colors.textDim)
                        Segmented(PaperSize.entries, size, label = { it.label }, onSelect = { size = it })
                    }
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .background(colors.bgDialogMain)
                    .padding(horizontal = 22.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
            ) {
                PillButton("Cancel", onDismiss)
                PillButton("Create", create, filled = true)
            }
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = BnType.label, color = Bn.colors.textDim, modifier = Modifier.padding(bottom = 8.dp))
}

@Composable
private fun GroupTitle(text: String) {
    Text(text, style = BnType.groupTitle.copy(fontSize = BnType.row.fontSize), color = Bn.colors.text, modifier = Modifier.padding(bottom = 14.dp))
}

@Composable
private fun PreviewBox(selected: Boolean, content: @Composable () -> Unit) {
    val colors = Bn.colors
    Box(
        Modifier
            .fillMaxWidth()
            .height(182.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF1A1A1A))
            .border(if (selected) 2.dp else 1.dp, if (selected) colors.primary else colors.divider, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
internal fun Choice(
    selected: Boolean,
    description: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = Bn.colors
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .border(2.dp, if (selected) colors.link else Color.Transparent, RoundedCornerShape(8.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics {
                contentDescription = description
                this.selected = selected
            }
            .padding(4.dp),
    ) { content() }
}

@Composable
private fun PaperSample(template: PaperTemplate, paperColor: Int, modifier: Modifier) {
    val rule = Color(PaperColors.ruleColorFor(paperColor))
    Canvas(modifier.background(Color(paperColor))) {
        // Sample shows the pattern at a fixed page width so the spacing looks like a real A4 page.
        val s = size.width / PaperSize.A4.width
        when (template) {
            PaperTemplate.BLANK -> Unit
            PaperTemplate.RULED -> {
                var y = PaperGeometry.TOP_MARGIN
                while (y * s < size.height) {
                    drawLine(rule, Offset(0f, y * s), Offset(size.width, y * s), 1f)
                    y += PaperGeometry.LINE_SPACING
                }
            }
            PaperTemplate.GRID -> {
                var v = PaperGeometry.GRID_SPACING
                while (v * s < maxOf(size.width, size.height)) {
                    if (v * s < size.height) drawLine(rule, Offset(0f, v * s), Offset(size.width, v * s), 1f)
                    if (v * s < size.width) drawLine(rule, Offset(v * s, 0f), Offset(v * s, size.height), 1f)
                    v += PaperGeometry.GRID_SPACING
                }
            }
            PaperTemplate.DOTTED -> {
                var y = PaperGeometry.DOT_SPACING
                while (y * s < size.height) {
                    var x = PaperGeometry.DOT_SPACING
                    while (x * s < size.width) {
                        drawCircle(rule, 1f, Offset(x * s, y * s))
                        x += PaperGeometry.DOT_SPACING
                    }
                    y += PaperGeometry.DOT_SPACING
                }
            }
        }
    }
}

private fun templateLabel(template: PaperTemplate) = when (template) {
    PaperTemplate.BLANK -> "Blank"
    PaperTemplate.RULED -> "Ruled"
    PaperTemplate.GRID -> "Grid"
    PaperTemplate.DOTTED -> "Dotted"
}

private fun paperColorLabel(color: Int) = when (color) {
    PaperColors.CREAM -> "Cream"
    PaperColors.WHITE -> "White"
    PaperColors.DARK -> "Dark"
    else -> "Custom"
}
