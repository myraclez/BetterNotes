package me.myraclez.betternotes.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.launch
import me.myraclez.betternotes.core.model.AppSettings
import me.myraclez.betternotes.core.model.Folder
import me.myraclez.betternotes.core.model.FolderTree
import me.myraclez.betternotes.core.model.LibrarySort
import me.myraclez.betternotes.core.model.NotebookId
import me.myraclez.betternotes.core.model.NotebookMeta
import me.myraclez.betternotes.core.model.PageId
import me.myraclez.betternotes.core.storage.NotebookRepository
import me.myraclez.betternotes.core.storage.SettingsRepository
import me.myraclez.betternotes.design.Bn
import me.myraclez.betternotes.design.BnIcon
import me.myraclez.betternotes.design.BnIcons
import me.myraclez.betternotes.design.BnSizes
import me.myraclez.betternotes.design.BnType
import me.myraclez.betternotes.design.ConfirmDialog
import me.myraclez.betternotes.design.MenuPanel
import me.myraclez.betternotes.design.MenuPanelDivider
import me.myraclez.betternotes.design.MenuPanelItem
import me.myraclez.betternotes.design.NotebookCover
import me.myraclez.betternotes.design.PillButton
import me.myraclez.betternotes.design.RenameDialog
import me.myraclez.betternotes.design.isCompact
import java.text.DateFormat
import java.util.Date

enum class LibrarySection(val title: String) { DOCUMENTS("Documents"), FAVORITES("Favorites"), RECENT("Recent"), TRASH("Trash") }

/** The library (design: Main). */
@Composable
fun LibraryScreen(
    repository: NotebookRepository,
    settingsRepository: SettingsRepository,
    settings: AppSettings,
    covers: CoverImages,
    /** Starts a PDF import into the given folder (the app hosts the flow, see [rememberPdfImport]). */
    onImportPdf: (folderId: String) -> Unit,
    tabStrip: @Composable () -> Unit,
    onOpen: (NotebookId) -> Unit,
    onSettings: () -> Unit,
    onOpenSearchHit: (NotebookId, PageId) -> Unit = { id, _ -> onOpen(id) },
) {
    val colors = Bn.colors
    val scope = rememberCoroutineScope()
    val notebooks by repository.notebooks.collectAsState()
    var section by remember { mutableStateOf(LibrarySection.DOCUMENTS) }
    var newOpen by remember { mutableStateOf(false) }
    var createOpen by remember { mutableStateOf(false) }
    var sortOpen by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<NotebookMeta?>(null) }
    var renaming by remember { mutableStateOf<NotebookMeta?>(null) }
    var changingCover by remember { mutableStateOf<NotebookMeta?>(null) }
    var deleting by remember { mutableStateOf<NotebookMeta?>(null) }
    var emptyingTrash by remember { mutableStateOf(false) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    val libraryFocus = remember { FocusRequester() }
    LaunchedEffect(searchOpen) { if (!searchOpen) libraryFocus.requestFocus() }

    // Folders (decision 0010). Only Documents shows them; the other sections list every notebook.
    val folders by repository.folders.collectAsState()
    val tree = remember(folders) { FolderTree(folders) }
    var openFolder by remember { mutableStateOf(Folder.TOP_LEVEL) }
    var newFolderOpen by remember { mutableStateOf(false) }
    var folderMenuFor by remember { mutableStateOf<Folder?>(null) }
    var renamingFolder by remember { mutableStateOf<Folder?>(null) }
    var deletingFolder by remember { mutableStateOf<Folder?>(null) }
    var moving by remember { mutableStateOf<NotebookMeta?>(null) }
    // A folder deleted meanwhile falls back to the top level.
    val currentFolder = if (section == LibrarySection.DOCUMENTS) tree.shownFolder(openFolder) else Folder.TOP_LEVEL
    val shownFolders = remember(tree, currentFolder, section) {
        if (section == LibrarySection.DOCUMENTS) tree.children(currentFolder) else emptyList()
    }
    val itemCounts = remember(notebooks, tree) { folderItemCounts(notebooks, tree) }
    val goUp = { openFolder = tree.path(currentFolder).dropLast(1).lastOrNull()?.id ?: Folder.TOP_LEVEL }
    BackHandler(enabled = currentFolder != Folder.TOP_LEVEL, onBack = goUp)
    BackHandler(enabled = searchOpen) { searchOpen = false }

    val shown = remember(notebooks, section, settings.librarySort, tree, currentFolder) {
        visibleNotebooks(notebooks, section, settings.librarySort, tree, currentFolder)
    }

    Column(
        Modifier.fillMaxSize().background(colors.bgLibrary)
            .onPreviewKeyEvent { event ->
                when {
                    event.type != KeyEventType.KeyDown -> false
                    event.isCtrlPressed && event.key == Key.F -> {
                        searchOpen = true
                        true
                    }
                    searchOpen && event.key == Key.Escape -> {
                        searchOpen = false
                        true
                    }
                    else -> false
                }
            }
            .focusRequester(libraryFocus)
            .focusable(),
    ) {
        tabStrip()
        val compact = isCompact()
        val trashCount = notebooks.count { it.isTrashed }
        Row(Modifier.weight(1f).fillMaxWidth()) {
            if (!compact) Sidebar(
                section,
                onSection = {
                    searchOpen = false
                    section = it
                },
                trashCount = trashCount,
            )
            Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = if (compact) 16.dp else 36.dp)) {
                if (searchOpen) {
                    LibrarySearch(
                        repository = repository,
                        notebooks = notebooks,
                        onClose = { searchOpen = false },
                        onOpenNotebook = onOpen,
                        onOpenPage = onOpenSearchHit,
                    )
                    return@Column
                }
                Row(Modifier.fillMaxWidth().height(BnSizes.libraryHeaderHeight), verticalAlignment = Alignment.CenterVertically) {
                    if (compact) SectionPicker(section, trashCount, onSection = { section = it }, modifier = Modifier.weight(1f))
                    Spacer(Modifier.weight(if (compact) 0.01f else 1f))
                    IconAction(BnIcons.Search, stringResource(R.string.library_search_action)) { searchOpen = true }
                    IconAction(BnIcons.Settings, "Settings", onClick = onSettings)
                }
                Row(
                    Modifier.fillMaxWidth().padding(bottom = if (compact) 14.dp else 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val folder = tree.find(currentFolder)
                    if (folder != null) {
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            IconAction(BnIcons.ChevronLeft, "Back", onClick = goUp)
                            Text(
                                folder.name,
                                style = if (compact) BnType.groupTitle else BnType.libraryTitle,
                                color = colors.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else if (compact) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        Text(section.title, style = BnType.libraryTitle, color = colors.text, modifier = Modifier.weight(1f))
                    }
                    if (section == LibrarySection.TRASH) {
                        if (shown.isNotEmpty()) PillButton("Empty trash", { emptyingTrash = true })
                    } else {
                        Box {
                            PillButton("New", { newOpen = true }, filled = true, leading = BnIcons.Plus, trailing = BnIcons.ChevronDown)
                            if (newOpen) {
                                NewMenu(
                                    onDismiss = { newOpen = false },
                                    onNotebook = { newOpen = false; createOpen = true },
                                    onImportPdf = { newOpen = false; onImportPdf(currentFolder) },
                                    onFolder = { newOpen = false; section = LibrarySection.DOCUMENTS; newFolderOpen = true },
                                )
                            }
                        }
                        Box {
                            PillButton(sortLabel(settings.librarySort), { sortOpen = true }, trailing = BnIcons.ChevronDown)
                            if (sortOpen) {
                                SortMenu(
                                    onDismiss = { sortOpen = false },
                                    onSort = { sort ->
                                        sortOpen = false
                                        scope.launch { settingsRepository.update { it.copy(librarySort = sort) } }
                                    },
                                )
                            }
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(colors.dividerSoft))
                if (shown.isEmpty() && shownFolders.isEmpty()) {
                    EmptyState(section, inFolder = currentFolder != Folder.TOP_LEVEL, onCreate = { createOpen = true }, modifier = Modifier.weight(1f))
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = if (compact) 104.dp else 150.dp),
                        contentPadding = PaddingValues(top = if (compact) 20.dp else 30.dp, bottom = 40.dp),
                        verticalArrangement = Arrangement.spacedBy(if (compact) 22.dp else 30.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        items(shownFolders, key = { "folder:" + it.id }) { folder ->
                            FolderTile(
                                folder,
                                itemCount = itemCounts[folder.id] ?: 0,
                                coverScale = if (compact) COMPACT_COVER_SCALE else 1f,
                                onOpen = { openFolder = folder.id },
                                onMenu = { folderMenuFor = folder },
                            )
                        }
                        items(shown, key = { it.id }) { notebook ->
                            NotebookTile(
                                notebook,
                                covers = covers,
                                coverScale = if (compact) COMPACT_COVER_SCALE else 1f,
                                onOpen = { if (!notebook.isTrashed) onOpen(notebook.notebookId) else menuFor = notebook },
                                onMenu = { menuFor = notebook },
                            )
                        }
                    }
                }
            }
        }
    }

    if (createOpen) {
        NewNotebookDialog(
            settings = settings,
            onDismiss = { createOpen = false },
            onCreate = { request ->
                createOpen = false
                scope.launch { onOpen(repository.create(request.copy(folderId = currentFolder)).notebookId) }
            },
        )
    }
    if (newFolderOpen) {
        RenameDialog(
            current = "",
            title = "New folder",
            confirm = "Create",
            onRename = { name ->
                newFolderOpen = false
                scope.launch { repository.createFolder(name, currentFolder) }
            },
            onDismiss = { newFolderOpen = false },
        )
    }
    folderMenuFor?.let { folder ->
        FolderMenu(
            folder,
            onDismiss = { folderMenuFor = null },
            onOpen = { folderMenuFor = null; openFolder = folder.id },
            onRename = { folderMenuFor = null; renamingFolder = folder },
            onDelete = { folderMenuFor = null; deletingFolder = folder },
        )
    }
    renamingFolder?.let { folder ->
        RenameDialog(
            current = folder.name,
            title = "Rename folder",
            onRename = { name ->
                renamingFolder = null
                scope.launch { repository.renameFolder(folder.id, name) }
            },
            onDismiss = { renamingFolder = null },
        )
    }
    deletingFolder?.let { folder ->
        val inside = tree.withDescendants(folder.id)
        val count = notebooks.count { !it.isTrashed && tree.shownFolder(it.folderId) in inside }
        ConfirmDialog(
            title = "Delete folder “${folder.name}”?",
            message = if (count == 0) {
                "The folder and any folders inside it will be removed. It holds no notebooks."
            } else {
                "$count notebook(s) inside will move to the trash, where you can still restore them."
            },
            confirm = "Delete folder",
            onConfirm = {
                deletingFolder = null
                scope.launch { repository.deleteFolder(folder.id) }
            },
            onDismiss = { deletingFolder = null },
        )
    }
    moving?.let { notebook ->
        MoveToFolderMenu(
            title = notebook.title,
            current = tree.shownFolder(notebook.folderId),
            tree = tree,
            onDismiss = { moving = null },
            onMove = { target ->
                moving = null
                scope.launch { repository.moveToFolder(notebook.notebookId, target) }
            },
        )
    }
    menuFor?.let { notebook ->
        NotebookMenu(
            notebook = notebook,
            onDismiss = { menuFor = null },
            onOpen = { menuFor = null; onOpen(notebook.notebookId) },
            onRename = { menuFor = null; renaming = notebook },
            onFavorite = { menuFor = null; scope.launch { repository.setFavorite(notebook.notebookId, !notebook.favorite) } },
            onChangeCover = {
                menuFor = null
                changingCover = notebook
            },
            onDuplicate = { menuFor = null; scope.launch { repository.duplicate(notebook.notebookId) } },
            onMove = { menuFor = null; moving = notebook },
            onTrash = { menuFor = null; scope.launch { repository.moveToTrash(notebook.notebookId) } },
            onRestore = { menuFor = null; scope.launch { repository.restore(notebook.notebookId) } },
            onDelete = { menuFor = null; deleting = notebook },
        )
    }
    renaming?.let { notebook ->
        RenameDialog(
            current = notebook.title,
            onRename = { title ->
                renaming = null
                scope.launch { repository.rename(notebook.notebookId, title) }
            },
            onDismiss = { renaming = null },
        )
    }
    changingCover?.let { notebook ->
        ChangeCoverDialog(
            currentColor = notebook.coverColor.takeIf { notebook.coverImage.isEmpty() },
            onDismiss = { changingCover = null },
            onSave = { color -> repository.changeCover(notebook.notebookId, color) },
        )
    }
    deleting?.let { notebook ->
        ConfirmDialog(
            title = "Delete “${notebook.title}” for good?",
            message = "It will be removed from this tablet and cannot be restored here. Backups you made earlier still contain it.",
            confirm = "Delete",
            onConfirm = {
                deleting = null
                scope.launch { repository.deletePermanently(notebook.notebookId) }
            },
            onDismiss = { deleting = null },
        )
    }
    if (emptyingTrash) {
        val trashed = notebooks.filter { it.isTrashed }
        ConfirmDialog(
            title = "Empty the trash?",
            message = "${trashed.size} notebook(s) will be deleted for good and cannot be restored here.",
            confirm = "Empty trash",
            onConfirm = {
                emptyingTrash = false
                scope.launch { trashed.forEach { repository.deletePermanently(it.notebookId) } }
            },
            onDismiss = { emptyingTrash = false },
        )
    }
}

internal fun visibleNotebooks(
    all: List<NotebookMeta>,
    section: LibrarySection,
    sort: LibrarySort,
    tree: FolderTree = FolderTree(emptyList()),
    folderId: String = Folder.TOP_LEVEL,
): List<NotebookMeta> {
    val filtered = when (section) {
        LibrarySection.DOCUMENTS -> all.filter { !it.isTrashed && tree.shownFolder(it.folderId) == folderId }
        LibrarySection.FAVORITES -> all.filter { !it.isTrashed && it.favorite }
        LibrarySection.RECENT -> all.filter { !it.isTrashed }.sortedByDescending { it.lastOpenedAtMillis }.take(RECENT_COUNT)
        LibrarySection.TRASH -> all.filter { it.isTrashed }.sortedByDescending { it.trashedAtMillis }
    }
    if (section == LibrarySection.RECENT || section == LibrarySection.TRASH) return filtered
    return when (sort) {
        LibrarySort.DATE -> filtered.sortedByDescending { it.modifiedAtMillis }
        LibrarySort.NAME -> filtered.sortedBy { it.title.lowercase() }
        LibrarySort.CREATED -> filtered.sortedByDescending { it.createdAtMillis }
    }
}

/** Subfolders plus notebooks directly inside each folder, for the folder tiles. */
internal fun folderItemCounts(notebooks: List<NotebookMeta>, tree: FolderTree): Map<String, Int> {
    val counts = HashMap<String, Int>()
    for (notebook in notebooks) {
        if (!notebook.isTrashed) counts.merge(tree.shownFolder(notebook.folderId), 1, Int::plus)
    }
    for ((folder, _) in tree.flattened()) {
        val subfolders = tree.children(folder.id).size
        if (subfolders > 0) counts.merge(folder.id, subfolders, Int::plus)
    }
    return counts
}

private const val RECENT_COUNT = 24

/** Covers on phones are smaller so at least three fit side by side. */
private const val COMPACT_COVER_SCALE = 0.78f

private fun sortLabel(sort: LibrarySort) = when (sort) {
    LibrarySort.DATE -> "Date"
    LibrarySort.NAME -> "Name"
    LibrarySort.CREATED -> "Created"
}

@Composable
private fun Sidebar(section: LibrarySection, onSection: (LibrarySection) -> Unit, trashCount: Int) {
    val colors = Bn.colors
    Column(
        Modifier
            .width(BnSizes.sidebarWidth)
            .fillMaxHeight()
            .background(colors.bgSidebar)
            .padding(start = 12.dp, end = 12.dp, top = 34.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("BetterNotes", style = BnType.sidebarTitle, color = colors.text, modifier = Modifier.padding(start = 12.dp, bottom = 28.dp))
        NavItem(BnIcons.Folder, "Documents", section == LibrarySection.DOCUMENTS) { onSection(LibrarySection.DOCUMENTS) }
        NavItem(BnIcons.Star, "Favorites", section == LibrarySection.FAVORITES) { onSection(LibrarySection.FAVORITES) }
        NavItem(BnIcons.Clock, "Recent", section == LibrarySection.RECENT) { onSection(LibrarySection.RECENT) }
        Box(Modifier.padding(horizontal = 8.dp, vertical = 12.dp).fillMaxWidth().height(1.dp).background(colors.bgMenu))
        NavItem(BnIcons.Trash, if (trashCount > 0) "Trash ($trashCount)" else "Trash", section == LibrarySection.TRASH) { onSection(LibrarySection.TRASH) }
        Spacer(Modifier.weight(1f))
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BnIcon(BnIcons.Cloud, colors.textMuted, size = 18.dp)
            Column {
                Text("Saved on this tablet", style = BnType.label, color = colors.textSoft)
                Text("Cloud backups arrive in M3", style = BnType.small, color = colors.textMuted)
            }
        }
    }
}

@Composable
private fun NavItem(icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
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
internal fun IconAction(icon: ImageVector, description: String, onClick: () -> Unit) {
    val colors = Bn.colors
    Box(
        Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        BnIcon(icon, colors.textSoft)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NotebookTile(notebook: NotebookMeta, covers: CoverImages, coverScale: Float, onOpen: () -> Unit, onMenu: () -> Unit) {
    val colors = Bn.colors
    val coverImage by key(notebook.id, notebook.coverImage) {
        produceState(covers.cached(notebook)) {
            if (value == null) value = covers.load(notebook)
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onOpen, onLongClick = onMenu, role = Role.Button)
            .semantics { contentDescription = notebook.title },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        NotebookCover(
            Color(notebook.coverColor),
            width = BnSizes.coverWidth * coverScale,
            height = BnSizes.coverHeight * coverScale,
            label = notebook.title.takeIf { it.length <= 18 },
            favorite = notebook.favorite,
            image = coverImage,
        )
        Row(
            Modifier
                .padding(top = 12.dp)
                .clip(RoundedCornerShape(6.dp))
                .clickable(role = Role.Button, onClick = onMenu)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(notebook.title, style = BnType.row, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            BnIcon(BnIcons.ChevronDown, Color(0xFFA8A8A8), size = 14.dp)
        }
        Text(
            formatDate(if (notebook.isTrashed) notebook.trashedAtMillis else notebook.modifiedAtMillis),
            style = BnType.caption,
            color = colors.textMuted,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

private fun formatDate(millis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))

@Composable
private fun EmptyState(section: LibrarySection, inFolder: Boolean, onCreate: () -> Unit, modifier: Modifier = Modifier) {
    val colors = Bn.colors
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        val message = if (inFolder) {
            "This folder is empty."
        } else {
            when (section) {
                LibrarySection.DOCUMENTS -> "No notebooks yet."
                LibrarySection.FAVORITES -> "Star a notebook to find it here."
                LibrarySection.RECENT -> "Notebooks you open show up here."
                LibrarySection.TRASH -> "The trash is empty."
            }
        }
        Text(message, style = BnType.row, color = colors.textMuted)
        if (section == LibrarySection.DOCUMENTS) {
            Spacer(Modifier.height(16.dp))
            PillButton("New notebook", onCreate, filled = true, leading = BnIcons.Plus)
        }
    }
}

@Composable
private fun NewMenu(onDismiss: () -> Unit, onNotebook: () -> Unit, onImportPdf: () -> Unit, onFolder: () -> Unit) {
    Popup(alignment = Alignment.TopEnd, offset = IntOffset(0, 110), onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        MenuPanel {
            MenuPanelItem("Notebook", onNotebook, icon = BnIcons.Notebook)
            MenuPanelItem("Import PDF", onImportPdf, icon = BnIcons.ImportPdf)
            DisabledItem("Import image", BnIcons.Image, "M2")
            DisabledItem("Scan document", BnIcons.Scan, "M2")
            MenuPanelDivider()
            MenuPanelItem("Folder", onFolder, icon = BnIcons.Folder)
        }
    }
}

@Composable
private fun DisabledItem(label: String, icon: ImageVector, milestone: String) {
    val colors = Bn.colors
    Row(
        Modifier.fillMaxWidth().height(36.dp).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BnIcon(icon, colors.textDisabled, size = 18.dp)
        Text(label, style = BnType.body, color = colors.textDisabled, modifier = Modifier.weight(1f))
        Text(milestone, style = BnType.small, color = colors.textDisabled)
    }
}

@Composable
private fun SortMenu(onDismiss: () -> Unit, onSort: (LibrarySort) -> Unit) {
    Popup(alignment = Alignment.TopEnd, offset = IntOffset(0, 110), onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        MenuPanel(width = 200.dp) {
            MenuPanelItem("Date modified", { onSort(LibrarySort.DATE) })
            MenuPanelItem("Name", { onSort(LibrarySort.NAME) })
            MenuPanelItem("Date created", { onSort(LibrarySort.CREATED) })
        }
    }
}

@Composable
private fun NotebookMenu(
    notebook: NotebookMeta,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onFavorite: () -> Unit,
    onChangeCover: () -> Unit,
    onDuplicate: () -> Unit,
    onMove: () -> Unit,
    onTrash: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    Popup(alignment = Alignment.Center, onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        MenuPanel(width = 240.dp) {
            Text(
                notebook.title,
                style = BnType.label,
                color = Bn.colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            )
            if (notebook.isTrashed) {
                MenuPanelItem("Restore", onRestore, icon = BnIcons.Undo)
                MenuPanelDivider()
                MenuPanelItem("Delete for good", onDelete, icon = BnIcons.Trash, danger = true)
            } else {
                MenuPanelItem("Open", onOpen, icon = BnIcons.Notebook)
                MenuPanelItem("Rename", onRename, icon = BnIcons.Text)
                MenuPanelItem(if (notebook.favorite) "Remove from favorites" else "Add to favorites", onFavorite, icon = BnIcons.Star)
                MenuPanelItem(stringResource(R.string.change_cover), onChangeCover, icon = BnIcons.Palette)
                MenuPanelItem("Duplicate", onDuplicate, icon = BnIcons.Copy)
                MenuPanelItem("Move to folder", onMove, icon = BnIcons.Folder)
                MenuPanelDivider()
                MenuPanelItem("Move to trash", onTrash, icon = BnIcons.Trash, danger = true)
            }
        }
    }
}

/** Phones: the section title doubles as the section menu, replacing the sidebar. */
@Composable
private fun SectionPicker(section: LibrarySection, trashCount: Int, onSection: (LibrarySection) -> Unit, modifier: Modifier = Modifier) {
    val colors = Bn.colors
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button) { open = true }
                .padding(end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(section.title, style = BnType.sidebarTitle, color = colors.text, maxLines = 1)
            BnIcon(BnIcons.ChevronDown, colors.textMuted, size = 18.dp)
        }
        if (open) {
            Popup(alignment = Alignment.TopStart, offset = IntOffset(0, 120), onDismissRequest = { open = false }, properties = PopupProperties(focusable = true)) {
                MenuPanel(width = 220.dp) {
                    val pick: (LibrarySection) -> Unit = {
                        open = false
                        onSection(it)
                    }
                    MenuPanelItem("Documents", { pick(LibrarySection.DOCUMENTS) }, icon = BnIcons.Folder)
                    MenuPanelItem("Favorites", { pick(LibrarySection.FAVORITES) }, icon = BnIcons.Star)
                    MenuPanelItem("Recent", { pick(LibrarySection.RECENT) }, icon = BnIcons.Clock)
                    MenuPanelDivider()
                    MenuPanelItem(if (trashCount > 0) "Trash ($trashCount)" else "Trash", { pick(LibrarySection.TRASH) }, icon = BnIcons.Trash)
                }
            }
        }
    }
}
