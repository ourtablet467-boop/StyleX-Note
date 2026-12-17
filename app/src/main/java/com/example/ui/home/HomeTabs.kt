package com.example.ui.home

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import androidx.credentials.CredentialManager
import coil.compose.AsyncImage
import com.example.data.model.*
import com.example.data.remote.onGoogleSignInClicked
import com.example.data.remote.signOutGoogle
import com.example.ui.common.StyleXTemplateStudioDialog
import com.example.ui.common.TemplateStudioMode
import com.example.ui.common.drawPaperTemplatePattern
import com.example.ui.theme.*
import com.example.util.DocumentImporter
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch
import java.io.File
import java.util.*

@Composable
fun HomeTabContent(
    state: MainHomeUiState,
    homeViewModel: HomeViewModel,
    onOpenDrawer: () -> Unit,
    onOpenBookstore: () -> Unit,
    onOpenShareTab: () -> Unit,
    onOpenNotebook: (String) -> Unit,
    onCreateNotebook: (String, PaperTemplate, Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val bgPrimary = scheme.background
    val cardSurface = scheme.surface
    val textPrimary = scheme.onBackground
    val textSecondary = scheme.onSurfaceVariant
    val borderColor = scheme.outlineVariant

    var showCreatePopup by remember { mutableStateOf(false) }
    var showStandardCreateDialog by remember { mutableStateOf(false) }
    var showAddFolderDialog by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var moveTargetIds by remember { mutableStateOf<Set<String>?>(null) }
    var renameNoteTarget by remember { mutableStateOf<NotebookDocument?>(null) }
    var renameNoteText by remember { mutableStateOf("") }
    var renameFolderTarget by remember { mutableStateOf<NotebookFolder?>(null) }
    var renameFolderText by remember { mutableStateOf("") }
    var pendingDeleteFolder by remember { mutableStateOf<NotebookFolder?>(null) }
    var pendingTrashedFolderAction by remember { mutableStateOf<NotebookFolder?>(null) }
    var pendingPermanentDeleteIds by remember { mutableStateOf<Set<String>?>(null) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var newTitle by remember { mutableStateOf("") }
    var newFolderName by remember { mutableStateOf("") }
    var selectedTemplate by remember { mutableStateOf(state.settings.defaultTemplate) }
    var cameraFeedback by remember { mutableStateOf<String?>(null) }
    var pendingPhotoUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(state.selectedDrawerSection, state.selectedFolderId) {
        selectionMode = false
        selectedIds = emptySet()
    }

    // File / PDF / PPT / DOC / EPUB document picker
    val openFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val created = homeViewModel.importFileIntoNewNotebook(context, uri, context.contentResolver.getType(uri))
                if (created != null) {
                    onOpenNotebook(created.id)
                }
            }
        }
    }

    // Zero-permission Photo Picker for images
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val originalName = DocumentImporter.resolveDisplayName(context, uri) ?: "Study Diagram"
                val created = homeViewModel.importImageIntoNewNotebook(context, uri, originalName)
                if (created != null) {
                    onOpenNotebook(created.id)
                }
            }
        }
    }

    // Camera capture via FileProvider
    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingPhotoUri
        if (success && uri != null) {
            scope.launch {
                val created = homeViewModel.importImageIntoNewNotebook(context, uri, "Scanned Paper Note")
                if (created != null) {
                    onOpenNotebook(created.id)
                }
            }
        }
    }

    val activeFolder = state.folders.firstOrNull { it.id == state.selectedFolderId && !it.isTrashed }
    val isTrashSection = state.selectedDrawerSection == HomeDrawerSection.TRASH

    val activeFolders = remember(state.folders, state.selectedDrawerSection, state.searchQuery, state.sortOrder) {
        val raw = when (state.selectedDrawerSection) {
            HomeDrawerSection.HOME -> state.folders.filter { !it.isTrashed }
            HomeDrawerSection.FOLDERS -> if (state.selectedFolderId == null) state.folders.filter { !it.isTrashed } else emptyList()
            HomeDrawerSection.FAVOURITES -> state.folders.filter { !it.isTrashed && it.isFavourite }
            HomeDrawerSection.TRASH -> state.folders.filter { it.isTrashed }
            HomeDrawerSection.ALL_NOTES, HomeDrawerSection.RECENT, HomeDrawerSection.NOTEBOOKS -> emptyList()
        }
        val searched = if (state.searchQuery.isBlank()) raw else {
            val q = state.searchQuery.trim()
            raw.filter { it.name.contains(q, ignoreCase = true) || it.subject.contains(q, ignoreCase = true) }
        }
        when (state.sortOrder) {
            HomeSortOrder.NAME -> searched.sortedBy { it.name.lowercase(Locale.getDefault()) }
            else -> searched.sortedByDescending { it.updatedAtMs }
        }
    }

    // Compute filtered & sorted notes per strictly separated section
    val filteredNotebooks = remember(
        state.notebooks,
        state.selectedDrawerSection,
        state.selectedFolderId,
        state.searchQuery,
        state.sortOrder
    ) {
        val base = when (state.selectedDrawerSection) {
            HomeDrawerSection.TRASH -> state.notebooks.filter { it.isTrashed }
            HomeDrawerSection.FAVOURITES -> state.notebooks.filter { !it.isTrashed && it.isFavourite }
            HomeDrawerSection.NOTEBOOKS -> state.notebooks.filter {
                !it.isTrashed && it.category == DocumentCategory.BOOK_NOTEBOOK
            }
            HomeDrawerSection.FOLDERS -> {
                if (state.selectedFolderId != null) {
                    state.notebooks.filter { !it.isTrashed && it.folderId == state.selectedFolderId }
                } else {
                    emptyList()
                }
            }
            HomeDrawerSection.RECENT -> state.notebooks.filter { !it.isTrashed }
                .sortedByDescending { maxOf(it.lastOpenedAtMs, it.updatedAtMs) }
                .take(12)
            HomeDrawerSection.ALL_NOTES -> state.notebooks.filter {
                !it.isTrashed && it.category == DocumentCategory.NOTE
            }
            HomeDrawerSection.HOME -> state.notebooks.filter {
                !it.isTrashed && it.category == DocumentCategory.NOTE &&
                    (state.selectedFolderId == null || it.folderId == state.selectedFolderId)
            }
        }
        val queryFiltered = if (state.searchQuery.isBlank()) {
            base
        } else {
            val q = state.searchQuery.trim()
            base.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.subjectTag.contains(q, ignoreCase = true)
            }
        }
        if (state.selectedDrawerSection == HomeDrawerSection.RECENT) {
            queryFiltered.sortedByDescending { maxOf(it.lastOpenedAtMs, it.updatedAtMs) }
        } else {
            when (state.sortOrder) {
                HomeSortOrder.LAST_MODIFIED -> queryFiltered.sortedByDescending { it.updatedAtMs }
                HomeSortOrder.LAST_OPEN -> queryFiltered.sortedByDescending { maxOf(it.lastOpenedAtMs, it.updatedAtMs) }
                HomeSortOrder.DATE_CREATED -> queryFiltered.sortedByDescending { it.createdAtMs }
                HomeSortOrder.NAME -> queryFiltered.sortedBy { it.title.lowercase(Locale.getDefault()) }
            }
        }
    }

    val sectionTitle = activeFolder?.name ?: state.selectedDrawerSection.title

    fun toggleSelectItem(id: String) {
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
        selectionMode = selectedIds.isNotEmpty() || selectionMode
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgPrimary)
    ) {
        // 1. Top Bar: Hamburger | Search Pill | Select (√) | View Toggle | Sort
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(
                onClick = onOpenDrawer,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("home_hamburger_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Menu,
                    contentDescription = "Open navigation menu",
                    tint = textPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }

            // Pill Search Bar
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp),
                shape = RoundedCornerShape(20.dp),
                color = cardSurface,
                border = BorderStroke(1.dp, borderColor)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = textSecondary.copy(alpha = 0.7f),
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (state.searchQuery.isEmpty()) {
                            Text(
                                text = "Search notes, notebooks...",
                                color = textSecondary.copy(alpha = 0.65f),
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = state.searchQuery,
                            onValueChange = { homeViewModel.setSearchQuery(it) },
                            singleLine = true,
                            cursorBrush = SolidColor(CyanSpark),
                            textStyle = TextStyle(color = textPrimary, fontSize = 13.sp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("home_search_input")
                        )
                    }
                    if (state.searchQuery.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = textSecondary,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { homeViewModel.setSearchQuery("") }
                        )
                    }
                }
            }

            if (isTrashSection) {
                IconButton(
                    onClick = {
                        if (selectionMode) {
                            selectionMode = false
                            selectedIds = emptySet()
                        } else {
                            selectionMode = true
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("home_select_toggle")
                ) {
                    Icon(
                        imageVector = if (selectionMode) Icons.Rounded.CheckCircle else Icons.Rounded.CheckCircleOutline,
                        contentDescription = "Select multiple",
                        tint = if (selectionMode) ElectricViolet else textPrimary.copy(alpha = 0.85f),
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            IconButton(
                onClick = { homeViewModel.toggleGridView() },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("home_view_toggle_button")
            ) {
                Icon(
                    imageVector = if (state.isGridView) Icons.Rounded.ViewAgenda else Icons.Rounded.GridView,
                    contentDescription = "Toggle grid or list view",
                    tint = ElectricVioletBright,
                    modifier = Modifier.size(21.dp)
                )
            }

            Box {
                IconButton(
                    onClick = { showSortMenu = true },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("home_sort_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sort,
                        contentDescription = "Sort documents",
                        tint = textPrimary.copy(alpha = 0.85f),
                        modifier = Modifier.size(21.dp)
                    )
                }
                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { showSortMenu = false },
                    modifier = Modifier.testTag("home_sort_dropdown")
                ) {
                    HomeSortOrder.entries.forEach { order ->
                        DropdownMenuItem(
                            text = { Text(order.label, fontSize = 13.sp) },
                            leadingIcon = {
                                if (state.sortOrder == order) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = ElectricViolet, modifier = Modifier.size(18.dp))
                                }
                            },
                            onClick = {
                                homeViewModel.setSortOrder(order)
                                showSortMenu = false
                            },
                            modifier = Modifier.testTag("sort_opt_${order.name.lowercase()}")
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Keep folders on top", fontSize = 13.sp) },
                        trailingIcon = {
                            if (state.keepFoldersOnTop) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = ElectricViolet, modifier = Modifier.size(18.dp))
                            }
                        },
                        onClick = {
                            homeViewModel.toggleKeepFoldersOnTop()
                            showSortMenu = false
                        },
                        modifier = Modifier.testTag("sort_keep_folders_on_top")
                    )
                }
            }
        }

        // Trash Bin Batch Restore / Permanent Delete Action Bar (never shown on Home)
        if (isTrashSection && (selectionMode || selectedIds.isNotEmpty())) {
            val allFilteredIds = filteredNotebooks.map { it.id }.toSet()
            val allSelected = allFilteredIds.isNotEmpty() && selectedIds.containsAll(allFilteredIds)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
                    .testTag("home_multiselect_bar"),
                shape = RoundedCornerShape(14.dp),
                color = ElectricViolet.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${selectedIds.size} selected",
                        color = textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(
                        onClick = {
                            selectedIds = if (allSelected) emptySet() else allFilteredIds
                        },
                        modifier = Modifier.testTag("home_multiselect_all")
                    ) {
                        Text(if (allSelected) "Deselect All" else "Select All", fontSize = 12.sp)
                    }
                    FilledTonalButton(
                        onClick = {
                            homeViewModel.restoreNotebooks(selectedIds)
                            selectedIds = emptySet()
                            selectionMode = false
                        },
                        enabled = selectedIds.isNotEmpty(),
                        modifier = Modifier.testTag("trash_multiselect_restore")
                    ) {
                        Icon(Icons.Rounded.RestoreFromTrash, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Restore", fontSize = 12.sp)
                    }
                    Button(
                        onClick = { pendingPermanentDeleteIds = selectedIds },
                        enabled = selectedIds.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = RosePdf),
                        modifier = Modifier.testTag("trash_multiselect_delete")
                    ) {
                        Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Delete Forever", fontSize = 12.sp)
                    }
                    IconButton(
                        onClick = {
                            selectionMode = false
                            selectedIds = emptySet()
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Exit selection mode", tint = textSecondary)
                    }
                }
            }
        }

        cameraFeedback?.let { msg ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(10.dp),
                color = cardSurface,
                border = BorderStroke(1.dp, AmberHighlighter.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(msg, color = textPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { cameraFeedback = null }) {
                        Text("Dismiss", color = SoftViolet, fontSize = 12.sp)
                    }
                }
            }
        }

        val showNotesGrid = !(state.selectedDrawerSection == HomeDrawerSection.FOLDERS && state.selectedFolderId == null)
        val showCreateCard = state.selectedDrawerSection == HomeDrawerSection.HOME ||
            state.selectedDrawerSection == HomeDrawerSection.ALL_NOTES
        val showFoldersStrip = activeFolders.isNotEmpty() || state.selectedDrawerSection == HomeDrawerSection.FOLDERS

        @Composable
        fun renderFoldersSectionHeader() {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isTrashSection) "Trashed Folders" else "Folders",
                    color = textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                if (state.selectedDrawerSection == HomeDrawerSection.HOME ||
                    (state.selectedDrawerSection == HomeDrawerSection.FOLDERS && state.selectedFolderId == null)
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .testTag("home_add_folder_button")
                            .clickable { showAddFolderDialog = true }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = ElectricViolet,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Add Folder",
                            color = ElectricViolet,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Scrollable Home Content with adaptive 3-column x ~3.5-row (portrait) / 4-column (landscape) density
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val gridColumns = if (maxWidth > maxHeight) 4 else 3

            LazyVerticalGrid(
                columns = GridCells.Fixed(gridColumns),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 2. Section Header + Sort label
                item(key = "section_header", span = { GridItemSpan(gridColumns) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (state.selectedDrawerSection == HomeDrawerSection.FOLDERS && state.selectedFolderId != null) {
                                    IconButton(
                                        onClick = { homeViewModel.setDrawerSection(HomeDrawerSection.FOLDERS, null) },
                                        modifier = Modifier.size(34.dp).testTag("folder_back_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ArrowBackIosNew,
                                            contentDescription = "Back to folders",
                                            tint = SoftViolet,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = sectionTitle,
                                    color = textPrimary,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "${filteredNotebooks.size} documents · ${state.sortOrder.label}",
                                color = textSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                // Folders on top when enabled (or when in FOLDERS list)
                if (showFoldersStrip && (state.keepFoldersOnTop || !showNotesGrid)) {
                    item(key = "folders_top_hdr", span = { GridItemSpan(gridColumns) }) {
                        renderFoldersSectionHeader()
                    }
                    val folderRows = activeFolders.chunked(2)
                    gridItems(
                        items = folderRows,
                        key = { pair -> "ftop_${pair.joinToString { it.id }}" },
                        span = { GridItemSpan(gridColumns) }
                    ) { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { folder ->
                                val folderNoteCount = state.notebooks.count {
                                    !it.isTrashed && it.folderId == folder.id
                                }
                                FolderCardItem(
                                    folder = folder,
                                    displayCount = folderNoteCount,
                                    isSelected = state.selectedFolderId == folder.id,
                                    cardSurface = cardSurface,
                                    textPrimary = textPrimary,
                                    borderColor = borderColor,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        if (folder.isTrashed) {
                                            pendingTrashedFolderAction = folder
                                        } else {
                                            homeViewModel.setDrawerSection(HomeDrawerSection.FOLDERS, folder.id)
                                        }
                                    },
                                    onToggleFavourite = { homeViewModel.toggleFolderFavourite(folder.id) },
                                    onRename = {
                                        renameFolderTarget = folder
                                        renameFolderText = folder.name
                                    },
                                    onTrash = { homeViewModel.trashFolder(folder.id) },
                                    onRestore = { homeViewModel.restoreFolder(folder.id) },
                                    onDeleteForever = { pendingDeleteFolder = folder }
                                )
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }

                // 3. Adaptive 3-col (portrait) / 4-col (landscape) Notes Grid or List
                if (showNotesGrid) {
                    if (state.isGridView) {
                        if (showCreateCard) {
                            item(key = "home_create_card") {
                                CreateNoteCard(
                                    textPrimary = textPrimary,
                                    textSecondary = textSecondary,
                                    onClick = { showCreatePopup = true }
                                )
                            }
                        }
                        gridItems(
                            items = filteredNotebooks,
                            key = { "grid_${it.id}" }
                        ) { doc ->
                            NotebookCoverGridCard(
                                doc = doc,
                                isTrashView = isTrashSection,
                                selectionMode = isTrashSection && (selectionMode || selectedIds.isNotEmpty()),
                                isSelected = doc.id in selectedIds,
                                textPrimary = textPrimary,
                                textSecondary = textSecondary,
                                borderColor = borderColor,
                                onOpen = {
                                    if (isTrashSection && (selectionMode || selectedIds.isNotEmpty())) {
                                        toggleSelectItem(doc.id)
                                    } else {
                                        onOpenNotebook(doc.id)
                                    }
                                },
                                onLongPressInSelection = { toggleSelectItem(doc.id) },
                                onToggleFav = { homeViewModel.toggleFavourite(doc.id) },
                                onMoveToFolder = { moveTargetIds = setOf(doc.id) },
                                onRename = {
                                    renameNoteTarget = doc
                                    renameNoteText = doc.title
                                },
                                onDuplicate = { homeViewModel.duplicateNotebook(doc.id) },
                                onShare = {
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, doc.title)
                                        putExtra(Intent.EXTRA_TEXT, "StyleX Note: ${doc.title} (${doc.pages.size} pages)")
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Share Note"))
                                },
                                onDeleteOrTrash = {
                                    if (isTrashSection) pendingPermanentDeleteIds = setOf(doc.id)
                                    else homeViewModel.deleteNotebook(doc.id)
                                },
                                onRestore = { homeViewModel.restoreNotebook(doc.id) }
                            )
                        }
                    } else {
                        if (showCreateCard) {
                            item(key = "home_create_list_row", span = { GridItemSpan(gridColumns) }) {
                                CreateNoteListRow(onClick = { showCreatePopup = true })
                            }
                        }
                        gridItems(
                            items = filteredNotebooks,
                            key = { "list_${it.id}" },
                            span = { GridItemSpan(gridColumns) }
                        ) { doc ->
                            NotebookListRowCard(
                                doc = doc,
                                isTrashView = isTrashSection,
                                selectionMode = isTrashSection && (selectionMode || selectedIds.isNotEmpty()),
                                isSelected = doc.id in selectedIds,
                                cardSurface = cardSurface,
                                textPrimary = textPrimary,
                                textSecondary = textSecondary,
                                borderColor = borderColor,
                                onOpen = {
                                    if (isTrashSection && (selectionMode || selectedIds.isNotEmpty())) {
                                        toggleSelectItem(doc.id)
                                    } else {
                                        onOpenNotebook(doc.id)
                                    }
                                },
                                onLongPressInSelection = { toggleSelectItem(doc.id) },
                                onToggleFav = { homeViewModel.toggleFavourite(doc.id) },
                                onMoveToFolder = { moveTargetIds = setOf(doc.id) },
                                onRename = {
                                    renameNoteTarget = doc
                                    renameNoteText = doc.title
                                },
                                onDuplicate = { homeViewModel.duplicateNotebook(doc.id) },
                                onShare = {
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, doc.title)
                                        putExtra(Intent.EXTRA_TEXT, "StyleX Note: ${doc.title} (${doc.pages.size} pages)")
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Share Note"))
                                },
                                onDeleteOrTrash = {
                                    if (isTrashSection) pendingPermanentDeleteIds = setOf(doc.id)
                                    else homeViewModel.deleteNotebook(doc.id)
                                },
                                onRestore = { homeViewModel.restoreNotebook(doc.id) }
                            )
                        }
                    }
                }

                // Empty states for separated sections
                if (filteredNotebooks.isEmpty() && activeFolders.isEmpty()) {
                    item(key = "empty_section", span = { GridItemSpan(gridColumns) }) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = cardSurface,
                            border = BorderStroke(1.dp, borderColor)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = when (state.selectedDrawerSection) {
                                        HomeDrawerSection.TRASH -> Icons.Rounded.DeleteOutline
                                        HomeDrawerSection.NOTEBOOKS -> Icons.Rounded.AutoStories
                                        HomeDrawerSection.RECENT -> Icons.Rounded.Schedule
                                        HomeDrawerSection.FAVOURITES -> Icons.Rounded.StarOutline
                                        else -> Icons.Rounded.FolderOpen
                                    },
                                    contentDescription = null,
                                    tint = SoftViolet,
                                    modifier = Modifier.size(34.dp)
                                )
                                Text(
                                    text = when (state.selectedDrawerSection) {
                                        HomeDrawerSection.TRASH -> "Trash Bin is empty"
                                        HomeDrawerSection.NOTEBOOKS -> "No Bookstore notebooks yet"
                                        HomeDrawerSection.RECENT -> "No recent documents"
                                        HomeDrawerSection.FAVOURITES -> "No favourites yet"
                                        HomeDrawerSection.FOLDERS -> if (state.selectedFolderId != null) "This folder has no notes" else "No folders yet"
                                        else -> "No notes match"
                                    },
                                    color = textPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (state.selectedDrawerSection == HomeDrawerSection.NOTEBOOKS) {
                                    Text(
                                        text = "Purchased or opened study books from the Bookstore appear here.",
                                        color = textSecondary,
                                        fontSize = 12.sp,
                                        textAlign = TextAlign.Center
                                    )
                                    Button(
                                        onClick = onOpenBookstore,
                                        colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                                    ) {
                                        Text("Browse Bookstore")
                                    }
                                }
                            }
                        }
                    }
                }

                // Folders below notes when keepFoldersOnTop is toggled off
                if (showFoldersStrip && showNotesGrid && !state.keepFoldersOnTop) {
                    item(key = "folders_bot_hdr", span = { GridItemSpan(gridColumns) }) {
                        renderFoldersSectionHeader()
                    }
                    val folderRows = activeFolders.chunked(2)
                    gridItems(
                        items = folderRows,
                        key = { pair -> "fbot_${pair.joinToString { it.id }}" },
                        span = { GridItemSpan(gridColumns) }
                    ) { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { folder ->
                                val folderNoteCount = state.notebooks.count {
                                    !it.isTrashed && it.folderId == folder.id
                                }
                                FolderCardItem(
                                    folder = folder,
                                    displayCount = folderNoteCount,
                                    isSelected = state.selectedFolderId == folder.id,
                                    cardSurface = cardSurface,
                                    textPrimary = textPrimary,
                                    borderColor = borderColor,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        if (folder.isTrashed) {
                                            pendingTrashedFolderAction = folder
                                        } else {
                                            homeViewModel.setDrawerSection(HomeDrawerSection.FOLDERS, folder.id)
                                        }
                                    },
                                    onToggleFavourite = { homeViewModel.toggleFolderFavourite(folder.id) },
                                    onRename = {
                                        renameFolderTarget = folder
                                        renameFolderText = folder.name
                                    },
                                    onTrash = { homeViewModel.trashFolder(folder.id) },
                                    onRestore = { homeViewModel.restoreFolder(folder.id) },
                                    onDeleteForever = { pendingDeleteFolder = folder }
                                )
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    // "+ Create" Popup Menu (merged single "Import files", removed "Create New Folder")
    if (showCreatePopup) {
        CreateActionsPopupDialog(
            onDismiss = { showCreatePopup = false },
            onCreateNewNote = {
                showCreatePopup = false
                showStandardCreateDialog = true
            },
            onCreateInfiniteNote = {
                showCreatePopup = false
                onCreateNotebook("Infinite Canvas Note", PaperTemplate.DOTTED, true)
            },
            onImportFiles = {
                showCreatePopup = false
                openFileLauncher.launch(
                    arrayOf(
                        "application/pdf",
                        "application/vnd.ms-powerpoint",
                        "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                        "application/msword",
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                        "application/epub+zip",
                        "text/plain"
                    )
                )
            },
            onImportImage = {
                showCreatePopup = false
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onTakePhoto = {
                showCreatePopup = false
                val uri = createTempScanUri(context)
                pendingPhotoUri = uri
                try {
                    takePictureLauncher.launch(uri)
                } catch (_: ActivityNotFoundException) {
                    cameraFeedback = "No camera app available on this device; use Import image instead."
                }
            },
            onQuickNote = {
                showCreatePopup = false
                onCreateNotebook("Quick Note", PaperTemplate.BLANK, false)
            }
        )
    }

    // Move Selected / Single Note to Folder Dialog
    val moveIds = moveTargetIds
    if (moveIds != null && moveIds.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { moveTargetIds = null },
            title = { Text("Move ${moveIds.size} Note(s) to Folder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.folders.filterNot { it.isTrashed }.forEach { folder ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    homeViewModel.moveNotebooksToFolder(moveIds, folder.id)
                                    moveTargetIds = null
                                    selectedIds = emptySet()
                                    selectionMode = false
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = scheme.surfaceVariant
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Folder, contentDescription = null, tint = ElectricViolet, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(folder.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            }
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                homeViewModel.moveNotebooksToFolder(moveIds, null)
                                moveTargetIds = null
                                selectedIds = emptySet()
                                selectionMode = false
                            },
                        shape = RoundedCornerShape(10.dp),
                        color = scheme.surfaceVariant.copy(alpha = 0.55f)
                    ) {
                        Text(
                            text = "Unassign Folder (All Notes)",
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { moveTargetIds = null }) { Text("Cancel") }
            }
        )
    }

    // Rename Note Dialog
    val renameDoc = renameNoteTarget
    if (renameDoc != null) {
        AlertDialog(
            onDismissRequest = { renameNoteTarget = null },
            title = { Text("Rename Note") },
            text = {
                OutlinedTextField(
                    value = renameNoteText,
                    onValueChange = { renameNoteText = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("rename_note_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        homeViewModel.renameNotebook(renameDoc.id, renameNoteText)
                        renameNoteTarget = null
                    },
                    modifier = Modifier.testTag("rename_note_confirm")
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameNoteTarget = null }) { Text("Cancel") }
            }
        )
    }

    // Rename Folder Dialog
    val renameFld = renameFolderTarget
    if (renameFld != null) {
        AlertDialog(
            onDismissRequest = { renameFolderTarget = null },
            title = { Text("Rename Folder") },
            text = {
                OutlinedTextField(
                    value = renameFolderText,
                    onValueChange = { renameFolderText = it },
                    label = { Text("Folder Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    homeViewModel.renameFolder(renameFld.id, renameFolderText)
                    renameFolderTarget = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameFolderTarget = null }) { Text("Cancel") }
            }
        )
    }

    // Trashed Folder Tap / Action Dialog (never opens contents while in Trash)
    val trashedFld = pendingTrashedFolderAction
    if (trashedFld != null) {
        AlertDialog(
            onDismissRequest = { pendingTrashedFolderAction = null },
            title = { Text("${trashedFld.name} (In Trash)") },
            text = {
                Text("Folders in Trash Bin cannot be opened directly. Restore this folder to access it, or delete it permanently.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        homeViewModel.restoreFolder(trashedFld.id)
                        pendingTrashedFolderAction = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent)
                ) { Text("Restore Folder") }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingDeleteFolder = trashedFld
                    pendingTrashedFolderAction = null
                }) {
                    Text("Delete Forever", color = RosePdf)
                }
            }
        )
    }

    // Permanent Folder Delete Confirmation Dialog
    val deleteFld = pendingDeleteFolder
    if (deleteFld != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteFolder = null },
            title = { Text("Delete Folder Permanently?") },
            text = {
                Text("Delete \"${deleteFld.name}\"? Notes inside will not be lost—they will remain unassigned in All Notes.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        homeViewModel.deleteFolderForever(deleteFld.id)
                        pendingDeleteFolder = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RosePdf),
                    modifier = Modifier.testTag("confirm_delete_folder_button")
                ) { Text("Delete Folder") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteFolder = null }) { Text("Cancel") }
            }
        )
    }

    // Google Photos-style Permanent Delete Confirmation Dialog
    val deleteTargets = pendingPermanentDeleteIds
    if (deleteTargets != null && deleteTargets.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { pendingPermanentDeleteIds = null },
            title = { Text("Delete Forever?") },
            text = {
                Text(
                    "Permanently delete ${deleteTargets.size} selected item(s) from Trash Bin? This cannot be undone."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        homeViewModel.deleteNotebooksForever(deleteTargets)
                        pendingPermanentDeleteIds = null
                        selectedIds = selectedIds - deleteTargets
                        if (selectedIds.isEmpty()) selectionMode = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RosePdf),
                    modifier = Modifier.testTag("confirm_delete_forever_button")
                ) {
                    Text("Delete Forever")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPermanentDeleteIds = null }) { Text("Cancel") }
            }
        )
    }

    // StyleX Template Studio Dialog ("+ Create -> Create new note")
    if (showStandardCreateDialog) {
        StyleXTemplateStudioDialog(
            mode = TemplateStudioMode.CREATE_NOTE,
            initialTitle = newTitle,
            initialTemplate = state.settings.defaultTemplate,
            initialSizePreset = state.settings.defaultPageSize,
            initialIsLandscape = state.settings.defaultPageIsLandscape,
            initialPaperColorArgb = state.settings.defaultPaperColorArgb,
            initialDensity = state.settings.defaultTemplateDensity,
            initialLineWidth = state.settings.defaultTemplateLineWidth,
            savedCustomTemplates = state.settings.customTemplates,
            onDismiss = { showStandardCreateDialog = false },
            onImportCustomTemplatePdf = { uri -> homeViewModel.importCustomTemplateFromPdf(context, uri) },
            onImportCustomTemplateImage = { uri -> homeViewModel.importCustomTemplateFromImage(context, uri) },
            onDeleteCustomTemplate = { homeViewModel.deleteCustomTemplate(it) },
            onConfirm = { sel ->
                val resolvedTitle = sel.title.ifBlank {
                    sel.customTemplate?.name ?: "${sel.template.label} Notebook"
                }
                showStandardCreateDialog = false
                newTitle = ""
                scope.launch {
                    if (sel.setAsDefault) {
                        homeViewModel.setDefaultTemplateBundle(
                            template = sel.template,
                            sizePreset = sel.sizePreset,
                            isLandscape = sel.isLandscape,
                            paperColorArgb = sel.paperColorArgb,
                            density = sel.density,
                            lineWidth = sel.lineWidth,
                            customTemplatePath = sel.customTemplate?.previewImagePath
                        )
                    }
                    val created = homeViewModel.createNotebook(
                        title = resolvedTitle,
                        template = sel.template,
                        isInfiniteCanvas = false,
                        sizePreset = sel.sizePreset,
                        isLandscape = sel.isLandscape,
                        backgroundColorArgb = sel.paperColorArgb,
                        templateDensity = sel.density,
                        templateLineWidth = sel.lineWidth,
                        customTemplate = sel.customTemplate
                    )
                    onOpenNotebook(created.id)
                }
            }
        )
    }

    // Add Folder Dialog
    if (showAddFolderDialog) {
        AlertDialog(
            onDismissRequest = { showAddFolderDialog = false },
            title = { Text("Create New Folder") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text("Folder Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (newFolderName.isNotBlank()) {
                        homeViewModel.createFolder(newFolderName.trim())
                    }
                    newFolderName = ""
                    showAddFolderDialog = false
                }) {
                    Text("Create Folder")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddFolderDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun CreateNoteCard(
    textPrimary: Color,
    textSecondary: Color,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.84f),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(PageSizePreset.A4.aspectRatio)
                    .clip(RoundedCornerShape(8.dp))
                    .testTag("home_new_notebook_button")
                    .clickable(onClick = onClick),
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFFEBF3FF),
                shadowElevation = 2.dp,
                border = BorderStroke(1.5.dp, Color(0xFF93C5FD))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFD6E6FF)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Create note",
                            tint = Color(0xFF0F172A),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = "Create",
            color = textPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "Tap to create",
            color = textSecondary,
            fontSize = 9.5.sp,
            lineHeight = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CreateNoteListRow(onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .testTag("home_new_notebook_button")
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFEBF3FF),
        border = BorderStroke(1.2.dp, Color(0xFF93C5FD))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, tint = Color(0xFF0F172A), modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Create", color = Color(0xFF0F172A), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text("Tap here to create or import", color = Color(0xFF334155), fontSize = 11.sp)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NotebookCoverGridCard(
    doc: NotebookDocument,
    isTrashView: Boolean,
    selectionMode: Boolean,
    isSelected: Boolean,
    textPrimary: Color,
    textSecondary: Color,
    borderColor: Color,
    onOpen: () -> Unit,
    onLongPressInSelection: () -> Unit,
    onToggleFav: () -> Unit,
    onMoveToFolder: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onShare: () -> Unit,
    onDeleteOrTrash: () -> Unit,
    onRestore: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val firstPage = doc.pages.firstOrNull()
    val docAspectRatio = remember(doc.id, doc.pageAspectRatio, doc.updatedAtMs) {
        (firstPage?.aspectRatioOverride
            ?: firstPage?.sizePreset?.effectiveAspectRatio(firstPage.isLandscape)
            ?: doc.pageAspectRatio)
            .coerceIn(0.60f, 1.80f)
    }
    val firstPagePreviewPath = remember(doc.id, doc.updatedAtMs) {
        val candidate = firstPage?.backgroundImagePath
            ?: firstPage?.images?.firstOrNull()?.uriString
        candidate?.takeIf { File(it).exists() }
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .testTag("notebook_card_${doc.id}")
                .combinedClickable(
                    onClick = onOpen,
                    onLongClick = {
                        if (selectionMode) onLongPressInSelection() else menuExpanded = true
                    }
                )
        ) {
            // Uniform 0.84f cell container with true document aspect-ratio sheet inside (A4 portrait vs PPT landscape)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.84f),
                contentAlignment = Alignment.Center
            ) {
                val sheetModifier = if (docAspectRatio >= 0.84f) {
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(docAspectRatio)
                } else {
                    Modifier
                        .fillMaxHeight()
                        .aspectRatio(docAspectRatio)
                }
                Surface(
                    modifier = sheetModifier,
                    shape = RoundedCornerShape(7.dp),
                    color = Color(firstPage?.backgroundColorArgb ?: 0xFFFFFFFFL),
                    shadowElevation = 2.dp,
                    border = BorderStroke(
                        width = if (isSelected) 2.dp else 0.8.dp,
                        color = if (isSelected) ElectricViolet else borderColor.copy(alpha = 0.7f)
                    )
                ) {
                    if (firstPagePreviewPath != null) {
                        AsyncImage(
                            model = File(firstPagePreviewPath),
                            contentDescription = doc.title,
                            contentScale = ContentScale.Fit,
                            alignment = Alignment.Center,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        FirstPageVectorThumbnail(
                            page = firstPage,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                if (selectionMode) {
                    Icon(
                        imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = if (isSelected) "Selected" else "Not selected",
                        tint = if (isSelected) ElectricViolet else Color(0xFF475569),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(5.dp)
                            .size(18.dp)
                    )
                }
            }

            Spacer(Modifier.height(5.dp))

            // Exact Original Filename + Downward Chevron Menu Below Thumbnail
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = doc.title,
                    color = textPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 13.5.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Note options",
                    tint = textSecondary,
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .testTag("notebook_menu_${doc.id}")
                        .clickable { menuExpanded = true }
                )
            }
        }

        // In-place Long-Press & Chevron Context Menu anchored directly beside this exact card
        NoteContextMenuDropdown(
            expanded = menuExpanded,
            isTrashView = isTrashView,
            isFavourite = doc.isFavourite,
            onDismiss = { menuExpanded = false },
            onToggleFav = onToggleFav,
            onMoveToFolder = onMoveToFolder,
            onRename = onRename,
            onDuplicate = onDuplicate,
            onShare = onShare,
            onDeleteOrTrash = onDeleteOrTrash,
            onRestore = onRestore
        )
    }
}

@Composable
private fun FirstPageVectorThumbnail(
    page: NotebookPage?,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val bgArgb = page?.backgroundColorArgb ?: 0xFFFFFFFFL
        drawPaperTemplatePattern(
            template = page?.template ?: PaperTemplate.BLANK,
            backgroundColorArgb = bgArgb,
            density = page?.templateDensity ?: 5,
            lineWidth = page?.templateLineWidth ?: templateLineWidthFromLevel(5),
            isThumbnail = true
        )

        val scaleX = size.width / 1080f
        val scaleY = size.height / 1440f

        page?.textBoxes?.forEach { tb ->
            val bx = (tb.x * scaleX).coerceIn(8f, size.width - 24f)
            val by = (tb.y * scaleY).coerceIn(10f, size.height - 16f)
            val lines = tb.text.lines().take(6)
            lines.forEachIndexed { idx, line ->
                val wRatio = (line.length.coerceIn(6, 36) / 36f)
                val barW = ((size.width - bx - 10f) * wRatio).coerceAtLeast(14f)
                val py = (by + idx * 6f).coerceAtMost(size.height - 6f)
                drawLine(
                    color = Color(tb.colorArgb).copy(alpha = 0.65f),
                    start = Offset(bx, py),
                    end = Offset(bx + barW, py),
                    strokeWidth = 2f,
                    cap = StrokeCap.Round
                )
            }
        }

        page?.shapes?.forEach { sh ->
            val l = sh.left * scaleX
            val t = sh.top * scaleY
            val r = sh.right * scaleX
            val b = sh.bottom * scaleY
            drawRect(
                color = Color(sh.colorArgb),
                topLeft = Offset(l, t),
                size = Size((r - l).coerceAtLeast(4f), (b - t).coerceAtLeast(4f)),
                style = Stroke(width = 1.5f)
            )
        }

        page?.strokes?.forEach { st ->
            if (st.points.size >= 2) {
                val path = Path().apply {
                    moveTo(st.points.first().x * scaleX, st.points.first().y * scaleY)
                    for (i in 1 until st.points.size) {
                        lineTo(st.points[i].x * scaleX, st.points[i].y * scaleY)
                    }
                }
                drawPath(
                    path = path,
                    color = Color(st.colorArgb).copy(alpha = st.opacity),
                    style = Stroke(
                        width = (st.width * scaleX).coerceIn(1f, 4f),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }
        }
    }
}

@Composable
private fun NoteContextMenuDropdown(
    expanded: Boolean,
    isTrashView: Boolean,
    isFavourite: Boolean,
    onDismiss: () -> Unit,
    onToggleFav: () -> Unit,
    onMoveToFolder: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onShare: () -> Unit,
    onDeleteOrTrash: () -> Unit,
    onRestore: () -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("note_context_menu_dropdown")
    ) {
        if (isTrashView) {
            DropdownMenuItem(
                text = { Text("Restore Note") },
                leadingIcon = { Icon(Icons.Rounded.RestoreFromTrash, contentDescription = null, tint = EmeraldAccent) },
                onClick = { onDismiss(); onRestore() }
            )
            DropdownMenuItem(
                text = { Text("Delete Forever", color = RosePdf) },
                leadingIcon = { Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = RosePdf) },
                onClick = { onDismiss(); onDeleteOrTrash() }
            )
        } else {
            DropdownMenuItem(
                text = { Text(if (isFavourite) "Remove Favourite Category" else "Change Favourite Category") },
                leadingIcon = { Icon(Icons.Rounded.Star, contentDescription = null, tint = AmberHighlighter) },
                onClick = { onDismiss(); onToggleFav() }
            )
            DropdownMenuItem(
                text = { Text("Move to Folder / Notebook") },
                leadingIcon = { Icon(Icons.Rounded.DriveFileMove, contentDescription = null, tint = ElectricViolet) },
                onClick = { onDismiss(); onMoveToFolder() }
            )
            DropdownMenuItem(
                text = { Text("Rename Note") },
                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                onClick = { onDismiss(); onRename() }
            )
            DropdownMenuItem(
                text = { Text("Duplicate Note") },
                leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                onClick = { onDismiss(); onDuplicate() }
            )
            DropdownMenuItem(
                text = { Text("Share Note") },
                leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                onClick = { onDismiss(); onShare() }
            )
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text("Move to Trash", color = RosePdf) },
                leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = RosePdf) },
                onClick = { onDismiss(); onDeleteOrTrash() }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NotebookListRowCard(
    doc: NotebookDocument,
    isTrashView: Boolean,
    selectionMode: Boolean,
    isSelected: Boolean,
    cardSurface: Color,
    textPrimary: Color,
    textSecondary: Color,
    borderColor: Color,
    onOpen: () -> Unit,
    onLongPressInSelection: () -> Unit,
    onToggleFav: () -> Unit,
    onMoveToFolder: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onShare: () -> Unit,
    onDeleteOrTrash: () -> Unit,
    onRestore: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val relativeTime = remember(doc.updatedAtMs) { formatRelativeTime(doc.updatedAtMs) }
    val firstPage = doc.pages.firstOrNull()
    val firstPagePreviewPath = remember(doc.id, doc.updatedAtMs) {
        val candidate = firstPage?.backgroundImagePath
            ?: firstPage?.images?.firstOrNull()?.uriString
        candidate?.takeIf { File(it).exists() }
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .testTag("notebook_card_${doc.id}")
            .combinedClickable(
                onClick = onOpen,
                onLongClick = { if (selectionMode) onLongPressInSelection() else menuExpanded = true }
            ),
        shape = RoundedCornerShape(14.dp),
        color = cardSurface,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) ElectricViolet else borderColor
        )
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(36.dp)
                    .height(48.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .border(0.8.dp, borderColor, RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (firstPagePreviewPath != null) {
                    AsyncImage(
                        model = File(firstPagePreviewPath),
                        contentDescription = doc.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    FirstPageVectorThumbnail(page = firstPage, modifier = Modifier.fillMaxSize())
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(doc.title, color = textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${doc.pages.size} pgs · $relativeTime", color = textSecondary, fontSize = 11.sp)
            }
            if (selectionMode) {
                Icon(
                    imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = if (isSelected) "Selected" else "Not selected",
                    tint = if (isSelected) ElectricViolet else textSecondary
                )
            } else {
                IconButton(onClick = onToggleFav) {
                    Icon(
                        imageVector = if (doc.isFavourite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        contentDescription = "Favourite",
                        tint = if (doc.isFavourite) AmberHighlighter else textSecondary
                    )
                }
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("notebook_menu_${doc.id}")
                    ) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Note options", tint = textSecondary)
                    }
                    NoteContextMenuDropdown(
                        expanded = menuExpanded,
                        isTrashView = isTrashView,
                        isFavourite = doc.isFavourite,
                        onDismiss = { menuExpanded = false },
                        onToggleFav = onToggleFav,
                        onMoveToFolder = onMoveToFolder,
                        onRename = onRename,
                        onDuplicate = onDuplicate,
                        onShare = onShare,
                        onDeleteOrTrash = onDeleteOrTrash,
                        onRestore = onRestore
                    )
                }
            }
        }
    }
}

@Composable
private fun FolderCardItem(
    folder: NotebookFolder,
    displayCount: Int,
    isSelected: Boolean,
    cardSurface: Color,
    textPrimary: Color,
    borderColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onToggleFavourite: () -> Unit,
    onRename: () -> Unit,
    onTrash: () -> Unit,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val iconColor = remember(folder.subject) {
        when (folder.subject.uppercase()) {
            "BIOLOGY" -> RosePdf
            "PHYSICS" -> ElectricVioletBright
            "CHEMISTRY" -> EmeraldAccent
            else -> CyanSpark
        }
    }
    val folderIcon = remember(folder.subject) {
        when (folder.subject.uppercase()) {
            "BIOLOGY" -> Icons.Rounded.Biotech
            "PHYSICS" -> Icons.Rounded.Science
            "CHEMISTRY" -> Icons.Rounded.AutoStories
            else -> Icons.Rounded.Folder
        }
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .testTag("folder_card_${folder.id}")
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = cardSurface,
        border = BorderStroke(1.dp, if (isSelected) ElectricViolet else borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(iconColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(folderIcon, contentDescription = null, tint = iconColor, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = folder.name,
                        color = textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (folder.isFavourite) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = "Favourite folder",
                            tint = AmberHighlighter,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
                Text(
                    text = if (folder.isTrashed) "In Trash · $displayCount notes" else "$displayCount notes · ${folder.subject}",
                    color = SoftViolet,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Folder menu",
                    tint = textPrimary.copy(alpha = 0.65f),
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .testTag("folder_menu_${folder.id}")
                        .clickable { menuExpanded = true }
                )
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    if (folder.isTrashed) {
                        DropdownMenuItem(
                            text = { Text("Restore Folder") },
                            leadingIcon = { Icon(Icons.Rounded.RestoreFromTrash, contentDescription = null, tint = EmeraldAccent) },
                            onClick = { menuExpanded = false; onRestore() }
                        )
                        DropdownMenuItem(
                            text = { Text("Delete Permanently", color = RosePdf) },
                            leadingIcon = { Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = RosePdf) },
                            onClick = { menuExpanded = false; onDeleteForever() }
                        )
                    } else {
                        DropdownMenuItem(
                            text = { Text(if (folder.isFavourite) "Remove Favourite" else "Add to Favourites") },
                            leadingIcon = { Icon(Icons.Rounded.Star, contentDescription = null, tint = AmberHighlighter) },
                            onClick = { menuExpanded = false; onToggleFavourite() }
                        )
                        DropdownMenuItem(
                            text = { Text("Rename Folder") },
                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                            onClick = { menuExpanded = false; onRename() }
                        )
                        DropdownMenuItem(
                            text = { Text("Move to Trash", color = RosePdf) },
                            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = RosePdf) },
                            onClick = { menuExpanded = false; onTrash() }
                        )
                        DropdownMenuItem(
                            text = { Text("Delete Permanently", color = RosePdf) },
                            leadingIcon = { Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = RosePdf) },
                            onClick = { menuExpanded = false; onDeleteForever() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateActionsPopupDialog(
    onDismiss: () -> Unit,
    onCreateNewNote: () -> Unit,
    onCreateInfiniteNote: () -> Unit,
    onImportFiles: () -> Unit,
    onImportImage: () -> Unit,
    onTakePhoto: () -> Unit,
    onQuickNote: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home_create_popup"),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF141226),
            border = BorderStroke(1.dp, IndigoBorder)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 8.dp)
            ) {
                CreatePopupOptionRow(
                    icon = Icons.Rounded.EditNote,
                    iconTint = SoftViolet,
                    title = "Create new note",
                    subtitle = "Standard notebook page",
                    tag = "create_opt_standard",
                    onClick = onCreateNewNote
                )
                CreatePopupOptionRow(
                    icon = Icons.Rounded.OpenWith,
                    iconTint = ElectricVioletBright,
                    title = "No bound note",
                    subtitle = "Infinite canvas note",
                    tag = "create_opt_infinite",
                    onClick = onCreateInfiniteNote
                )
                HorizontalDivider(
                    color = IndigoBorder.copy(alpha = 0.5f),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
                CreatePopupOptionRow(
                    icon = Icons.Rounded.Download,
                    iconTint = Color(0xFFEA580C),
                    title = "Import files",
                    subtitle = "Supports PDF / PPT / DOC / EPUB",
                    tag = "create_opt_import_files",
                    onClick = onImportFiles
                )
                CreatePopupOptionRow(
                    icon = Icons.Rounded.Image,
                    iconTint = SoftViolet,
                    title = "Import image",
                    subtitle = "Photos and study diagrams",
                    tag = "create_opt_import_image",
                    onClick = onImportImage
                )
                CreatePopupOptionRow(
                    icon = Icons.Rounded.PhotoCamera,
                    iconTint = ElectricVioletBright,
                    title = "Take photo",
                    subtitle = "Scan whiteboard / paper",
                    tag = "create_opt_take_photo",
                    onClick = onTakePhoto
                )
                HorizontalDivider(
                    color = IndigoBorder.copy(alpha = 0.5f),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
                CreatePopupOptionRow(
                    icon = Icons.Rounded.Bolt,
                    iconTint = AmberHighlighter,
                    title = "Quick Note",
                    subtitle = "Instant scratchpad",
                    tag = "create_opt_quick_note",
                    onClick = onQuickNote
                )
            }
        }
    }
}

@Composable
private fun CreatePopupOptionRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .testTag(tag)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = iconTint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(16.dp))
        Column {
            Text(
                text = title,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                color = Color.White.copy(alpha = 0.58f),
                fontSize = 11.sp
            )
        }
    }
}

private fun formatRelativeTime(timestampMs: Long): String {
    val diff = (System.currentTimeMillis() - timestampMs).coerceAtLeast(0L)
    val mins = diff / 60_000L
    val hours = diff / 3_600_000L
    return when {
        mins < 15 -> "Just now"
        mins < 60 -> "${mins} mins ago"
        hours < 20 -> "$hours hours ago"
        hours < 48 -> "Yesterday"
        else -> "${hours / 24}d ago"
    }
}

private fun createTempScanUri(context: Context): Uri {
    val scanDir = File(context.cacheDir, "camera_scans").apply { mkdirs() }
    val photoFile = File(scanDir, "scan_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
}

@Composable
private fun StyleXSectionTopBar(
    title: String,
    subtitle: String,
    onOpenDrawer: () -> Unit,
    trailing: @Composable () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onOpenDrawer,
            modifier = Modifier
                .size(48.dp)
                .testTag("home_hamburger_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Menu,
                contentDescription = "Open navigation menu",
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.width(4.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        trailing()
    }
}

@Composable
fun BookstoreTabContent(
    state: MainHomeUiState,
    onOpenDrawer: () -> Unit,
    onCreateNotebookFromSample: (String, PaperTemplate) -> Unit,
    onAddListing: (String, String, String, String, String, String) -> Unit
) {
    var filter by remember { mutableStateOf("All") }
    var search by remember { mutableStateOf("") }
    var selectedListing by remember { mutableStateOf<BookstoreListing?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val filtered = remember(state.bookstoreItems, filter, search) {
        state.bookstoreItems.filter { item ->
            (filter == "All" || item.listingType.equals(filter, ignoreCase = true)) &&
                (search.isBlank() || item.title.contains(search, true) || item.subject.contains(search, true))
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        StyleXSectionTopBar(
            title = "Educational Bookstore",
            subtitle = "Buy, rent & donate study books",
            onOpenDrawer = onOpenDrawer,
            trailing = {
                FilledTonalButton(onClick = { showAddDialog = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Sell / Donate", fontSize = 12.sp)
                }
            }
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize().testTag("bookstore_screen"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search textbooks, notes, subjects...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("All", "Buy", "Rent", "Donate").forEach { tab ->
                        FilterChip(selected = filter == tab, onClick = { filter = tab }, label = { Text(tab) })
                    }
                }
            }
            items(filtered, key = { it.id }) { item ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { selectedListing = item },
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(ElectricViolet.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.MenuBook, contentDescription = null, tint = ElectricViolet)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${item.author} · ${item.subject} · ${item.pagesCount}p", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(shape = RoundedCornerShape(10.dp), color = ElectricViolet.copy(alpha = 0.14f)) {
                            Text(item.priceLabel, color = ElectricViolet, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                        }
                    }
                }
            }
        }
    }

    selectedListing?.let { listing ->
        AlertDialog(
            onDismissRequest = { selectedListing = null },
            title = { Text(listing.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${listing.listingType} · ${listing.priceLabel} · ${listing.pagesCount} pages", fontWeight = FontWeight.SemiBold, color = ElectricViolet)
                    Text(listing.description)
                }
            },
            confirmButton = {
                Button(onClick = {
                    selectedListing = null
                    onCreateNotebookFromSample(listing.title, listing.sampleTemplate)
                }) {
                    Text("Open Study Workbook")
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedListing = null }) { Text("Close") }
            }
        )
    }

    if (showAddDialog) {
        var title by remember { mutableStateOf("") }
        var author by remember { mutableStateOf("") }
        var subject by remember { mutableStateOf("") }
        var type by remember { mutableStateOf("Buy") }
        var price by remember { mutableStateOf("$8.00") }
        var desc by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Publish Study Material") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                    OutlinedTextField(value = author, onValueChange = { author = it }, label = { Text("Author") }, singleLine = true)
                    OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text("Subject") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Buy", "Rent", "Donate").forEach { t ->
                            FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t) })
                        }
                    }
                    if (type != "Donate") {
                        OutlinedTextField(value = price, onValueChange = { price = it }, label = { Text("Price") }, singleLine = true)
                    }
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, maxLines = 2)
                }
            },
            confirmButton = {
                Button(onClick = {
                    onAddListing(title, author, subject, type, price, desc)
                    showAddDialog = false
                }) { Text("Publish") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun MarketplaceTabContent(
    state: MainHomeUiState,
    onOpenDrawer: () -> Unit,
    onReportAdUnconfigured: (String) -> Unit
) {
    var pendingUnconfiguredOffer by remember { mutableStateOf<MarketplaceOfferItem?>(null) }
    val nowMs = System.currentTimeMillis()
    val grouped = remember(state.marketplaceOffers) {
        state.marketplaceOffers.groupBy { it.category }
    }

    Column(modifier = Modifier.fillMaxSize().testTag("marketplace_screen")) {
        StyleXSectionTopBar(
            title = "StyleX Marketplace",
            subtitle = "24h tool passes, permanent templates & creative add-ons",
            onOpenDrawer = onOpenDrawer
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MarketplaceCategory.entries.forEach { category ->
                val offers = grouped[category].orEmpty()
                if (offers.isNotEmpty()) {
                    item(key = "cat_${category.name}") {
                        Text(
                            text = category.label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    items(offers, key = { it.id }) { offer ->
                        val toolExpiryMs = state.settings.marketplaceToolExpiries[offer.id] ?: 0L
                        val remainingHours = ((toolExpiryMs - nowMs) / 3_600_000L).toInt().coerceAtLeast(0)
                        val isToolPassActive = offer.accessModel == MarketplaceAccessModel.TEMPORARY_24H && toolExpiryMs > nowMs
                        val isTemplateUnlocked = offer.accessModel == MarketplaceAccessModel.PERMANENT_OWNERSHIP &&
                            offer.id in state.settings.marketplaceUnlockedTemplates

                        Card(
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth().testTag("marketplace_offer_${offer.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(offer.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = when {
                                            isTemplateUnlocked || isToolPassActive -> EmeraldAccent.copy(alpha = 0.16f)
                                            offer.accessModel == MarketplaceAccessModel.COMING_SOON -> MaterialTheme.colorScheme.surfaceVariant
                                            else -> ElectricViolet.copy(alpha = 0.14f)
                                        }
                                    ) {
                                        Text(
                                            text = when {
                                                isToolPassActive -> "Active · ${remainingHours}h left"
                                                isTemplateUnlocked -> "Owned Permanently"
                                                else -> offer.accessModel.badge
                                            },
                                            color = when {
                                                isTemplateUnlocked || isToolPassActive -> EmeraldAccent
                                                offer.accessModel == MarketplaceAccessModel.COMING_SOON -> MaterialTheme.colorScheme.onSurfaceVariant
                                                else -> ElectricViolet
                                            },
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = offer.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    when {
                                        !offer.isFeatureImplemented -> {
                                            OutlinedButton(onClick = {}, enabled = false) {
                                                Text("Coming Soon")
                                            }
                                        }
                                        isToolPassActive -> {
                                            FilledTonalButton(onClick = {}, enabled = false) {
                                                Text("24h Pass Active")
                                            }
                                        }
                                        isTemplateUnlocked -> {
                                            FilledTonalButton(onClick = {}, enabled = false) {
                                                Text("Unlocked")
                                            }
                                        }
                                        else -> {
                                            Button(
                                                onClick = {
                                                    pendingUnconfiguredOffer = offer
                                                    onReportAdUnconfigured(offer.title)
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                                                modifier = Modifier.testTag("marketplace_cta_${offer.id}")
                                            ) {
                                                Text(
                                                    if (offer.accessModel == MarketplaceAccessModel.TEMPORARY_24H)
                                                        "Watch Ad (24h Pass)"
                                                    else
                                                        "Unlock Permanently"
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingUnconfiguredOffer?.let { offer ->
        AlertDialog(
            onDismissRequest = { pendingUnconfiguredOffer = null },
            title = { Text("Rewarded Ad Service Not Configured") },
            text = {
                Text(
                    "\"${offer.title}\" requires a configured rewarded ad SDK and server-side verification backend before a 24h pass or permanent unlock can be granted."
                )
            },
            confirmButton = {
                Button(onClick = { pendingUnconfiguredOffer = null }) { Text("Understood") }
            }
        )
    }
}

@Composable
fun ClassroomTabContent(
    state: MainHomeUiState,
    onOpenDrawer: () -> Unit,
    onOpenWhiteboard: (String, PaperTemplate) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        StyleXSectionTopBar(
            title = "StyleX Classroom",
            subtitle = "Classes, lecture recordings & collaborative whiteboards",
            onOpenDrawer = onOpenDrawer
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(state.classroomItems, key = { it.id }) { cls ->
                Card(shape = RoundedCornerShape(18.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.School, contentDescription = null, tint = ElectricViolet)
                            Spacer(Modifier.width(8.dp))
                            Text(cls.courseName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Text("${cls.instructor} · ${cls.schedule} · ${cls.studentsCount} students", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Live Whiteboard", fontSize = 11.sp, color = ElectricViolet, fontWeight = FontWeight.SemiBold)
                                    Text(cls.activeWhiteboardTitle, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    Text(cls.lectureRecordingDuration, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Button(
                                    onClick = { onOpenWhiteboard(cls.activeWhiteboardTitle, PaperTemplate.GRID) },
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                                ) {
                                    Text("Open Board", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ShareTabContent(
    state: MainHomeUiState,
    currentUser: FirebaseUser?,
    onOpenDrawer: () -> Unit,
    onPublishShare: (NotebookDocument, String) -> Unit,
    onRevokeShare: (String) -> Unit
) {
    val context = LocalContext.current
    val activeDocs = remember(state.notebooks) { state.notebooks.filterNot { it.isTrashed } }
    var selectedDoc by remember(activeDocs) { mutableStateOf(activeDocs.firstOrNull()) }
    var accessMode by remember { mutableStateOf("view") }

    Column(modifier = Modifier.fillMaxSize()) {
        StyleXSectionTopBar(
            title = "Share & Permissions",
            subtitle = "Export notes locally or publish access-controlled cloud links",
            onOpenDrawer = onOpenDrawer
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Card(shape = RoundedCornerShape(18.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Select Notebook to Share", fontWeight = FontWeight.SemiBold)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            activeDocs.forEach { doc ->
                                FilterChip(
                                    selected = selectedDoc?.id == doc.id,
                                    onClick = { selectedDoc = doc },
                                    label = { Text(doc.title, maxLines = 1) }
                                )
                            }
                        }
                        Text("Privacy Mode", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("private" to "Private", "view" to "Link View", "classroom" to "Classroom").forEach { (key, label) ->
                                FilterChip(selected = accessMode == key, onClick = { accessMode = key }, label = { Text(label) })
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = {
                                    val doc = selectedDoc ?: return@OutlinedButton
                                    val summary = buildString {
                                        appendLine("StyleX Note: ${doc.title}")
                                        appendLine("Pages: ${doc.pages.size}")
                                        doc.pages.flatMap { it.textBoxes }.take(3).forEach { appendLine("• ${it.text}") }
                                    }
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, doc.title)
                                        putExtra(Intent.EXTRA_TEXT, summary)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Share Note"))
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Share Text")
                            }
                            Button(
                                onClick = { selectedDoc?.let { onPublishShare(it, accessMode) } },
                                enabled = selectedDoc != null && currentUser != null,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                            ) {
                                Text(if (currentUser != null) "Save Cloud Share" else "Sign in to Sync")
                            }
                        }
                    }
                }
            }
            if (currentUser != null && state.mySharedNotes.isNotEmpty()) {
                item {
                    Text("Active Cloud Shares", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                items(state.mySharedNotes, key = { it.id }) { share ->
                    Card(shape = RoundedCornerShape(14.dp)) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(share.title, fontWeight = FontWeight.SemiBold)
                                Text("Access: ${share.accessMode} · ${share.pageCount} page(s)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { onRevokeShare(share.id) }) {
                                Text("Revoke", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileTabContent(
    state: MainHomeUiState,
    currentUser: FirebaseUser?,
    onOpenDrawer: () -> Unit,
    onAuthSuccess: () -> Unit,
    onSyncCloudNow: () -> Unit,
    onDefaultInputModeChange: (InputMode) -> Unit,
    onDefaultTemplateChange: (PaperTemplate) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    var isSigningIn by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        StyleXSectionTopBar(
            title = "Profile & Sync",
            subtitle = "Google sign-in, cloud backup & writing defaults",
            onOpenDrawer = onOpenDrawer
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Card(shape = RoundedCornerShape(18.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (currentUser == null) {
                            Text("Offline Local Workspace", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text(
                                "Your notebooks are saved offline on this device. Sign in with Google to enable cloud backup and controlled sharing.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = {
                                    isSigningIn = true
                                    authError = null
                                    onGoogleSignInClicked(
                                        context = context,
                                        credentialManager = credentialManager,
                                        onAuthSuccess = {
                                            isSigningIn = false
                                            onAuthSuccess()
                                        },
                                        onAuthError = { msg ->
                                            isSigningIn = false
                                            authError = msg
                                        },
                                        scope = scope,
                                        onAuthCancelled = { isSigningIn = false }
                                    )
                                },
                                enabled = !isSigningIn,
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                                modifier = Modifier.fillMaxWidth().testTag("profile_google_signin_button")
                            ) {
                                if (isSigningIn) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                                } else {
                                    Text("Sign in with Google")
                                }
                            }
                            authError?.let { err ->
                                Text(err, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier.size(46.dp).clip(CircleShape).background(ElectricViolet),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = (currentUser.displayName?.firstOrNull() ?: 'S').uppercase(),
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(currentUser.displayName ?: "StyleX Scholar", fontWeight = FontWeight.Bold)
                                    Text(currentUser.email ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onSyncCloudNow,
                                    enabled = !state.isSyncingCloud,
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                                ) {
                                    Text(if (state.isSyncingCloud) "Syncing..." else "Sync ${state.notebooks.count { !it.isTrashed }} Notes")
                                }
                                OutlinedButton(
                                    onClick = { signOutGoogle(credentialManager, scope) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Sign Out")
                                }
                            }
                        }
                    }
                }
            }
            item {
                Card(shape = RoundedCornerShape(18.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Writing Preferences", fontWeight = FontWeight.Bold)
                        Text("Default Input Mode", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            InputMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = state.settings.defaultInputMode == mode,
                                    onClick = { onDefaultInputModeChange(mode) },
                                    label = { Text(mode.label) }
                                )
                            }
                        }
                        Text("Default Paper Template", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            PaperTemplate.studioEntries.forEach { tmpl ->
                                FilterChip(
                                    selected = state.settings.defaultTemplate.canonical() == tmpl,
                                    onClick = { onDefaultTemplateChange(tmpl) },
                                    label = { Text(tmpl.label, fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
