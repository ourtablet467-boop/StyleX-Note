package com.example.ui.home

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.LocalWorkspaceRepository
import com.example.data.local.WorkspacePreferences
import com.example.data.local.WorkspaceSettingsState
import com.example.data.model.*
import com.example.data.remote.CloudNotebook
import com.example.data.remote.CloudRepository
import com.example.data.remote.CloudSharedNote
import com.example.util.DocumentImporter
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID

enum class MainDestination(val label: String) {
    HOME("HOME"),
    BOOKSTORE("BOOKSTORE"),
    CLASSROOM("CLASSROOM"),
    SHARE("SHARE"),
    PROFILE("PROFILE")
}

enum class HomeDrawerSection(val title: String) {
    HOME("Home"),
    ALL_NOTES("All Notes"),
    RECENT("Recent"),
    FAVOURITES("Favourites"),
    FOLDERS("Folders"),
    NOTEBOOKS("Notebooks"),
    TRASH("Trash Bin")
}

enum class HomeSortOrder(val label: String) {
    LAST_MODIFIED("Last modified"),
    LAST_OPEN("Last open"),
    DATE_CREATED("Date created"),
    NAME("Name")
}

data class MainHomeUiState(
    val notebooks: List<NotebookDocument> = emptyList(),
    val folders: List<NotebookFolder> = emptyList(),
    val settings: WorkspaceSettingsState = WorkspaceSettingsState(),
    val bookstoreItems: List<BookstoreListing> = defaultBookstoreListings(),
    val marketplaceOffers: List<MarketplaceOfferItem> = defaultMarketplaceOffers(),
    val classroomItems: List<ClassroomItem> = defaultClassroomItems(),
    val cloudNotebooks: List<CloudNotebook> = emptyList(),
    val mySharedNotes: List<CloudSharedNote> = emptyList(),
    val selectedDrawerSection: HomeDrawerSection = HomeDrawerSection.HOME,
    val selectedFolderId: String? = null,
    val searchQuery: String = "",
    val isGridView: Boolean = true,
    val sortOrder: HomeSortOrder = HomeSortOrder.LAST_MODIFIED,
    val keepFoldersOnTop: Boolean = false,
    val showBookCovers: Boolean = true,
    val isSyncingCloud: Boolean = false,
    val statusMessage: String? = null
)

class HomeViewModel(
    private val localRepo: LocalWorkspaceRepository,
    private val preferences: WorkspacePreferences,
    private val cloudRepo: CloudRepository
) : ViewModel() {

    private val _extraState = MutableStateFlow(MainHomeUiState())

    val uiState: StateFlow<MainHomeUiState> = combine(
        localRepo.notebooks,
        preferences.settingsFlow,
        preferences.foldersFlow,
        _extraState
    ) { docs, prefs, folders, extra ->
        extra.copy(notebooks = docs, settings = prefs, folders = folders)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = MainHomeUiState()
    )

    init {
        viewModelScope.launch {
            localRepo.ensureSeededIfEmpty()
        }
    }

    fun startCloudObserversIfSignedIn() {
        val user = Firebase.auth.currentUser ?: return
        viewModelScope.launch {
            cloudRepo.ensureUserProfile(
                displayName = user.displayName ?: "StyleX Scholar",
                email = user.email,
                photoUrl = user.photoUrl?.toString()
            )
        }
        viewModelScope.launch {
            cloudRepo.observeCloudNotebooks()
                .catch { /* logged in repo */ }
                .collect { cloudDocs ->
                    _extraState.update { it.copy(cloudNotebooks = cloudDocs) }
                }
        }
        viewModelScope.launch {
            cloudRepo.observeMySharedNotes()
                .catch { /* logged in repo */ }
                .collect { shares ->
                    _extraState.update { it.copy(mySharedNotes = shares) }
                }
        }
    }

    fun setSearchQuery(query: String) {
        _extraState.update { it.copy(searchQuery = query) }
    }

    fun setDrawerSection(section: HomeDrawerSection, folderId: String? = null) {
        _extraState.update {
            it.copy(
                selectedDrawerSection = section,
                selectedFolderId = folderId
            )
        }
    }

    fun toggleGridView() {
        _extraState.update { it.copy(isGridView = !it.isGridView) }
    }

    fun setSortOrder(order: HomeSortOrder) {
        _extraState.update {
            it.copy(
                sortOrder = order,
                statusMessage = "Sorted by ${order.label}"
            )
        }
    }

    fun toggleKeepFoldersOnTop() {
        _extraState.update {
            val next = !it.keepFoldersOnTop
            it.copy(
                keepFoldersOnTop = next,
                statusMessage = if (next) "Folders pinned on top" else "Folders mixed with notes"
            )
        }
    }

    fun toggleBookCovers() {
        _extraState.update { it.copy(showBookCovers = !it.showBookCovers) }
    }

    suspend fun createNotebook(
        title: String,
        template: PaperTemplate,
        isInfiniteCanvas: Boolean = false,
        subjectTag: String = "NOTES",
        folderId: String? = null,
        category: DocumentCategory = DocumentCategory.NOTE,
        sizePreset: PageSizePreset = uiState.value.settings.defaultPageSize,
        isLandscape: Boolean = uiState.value.settings.defaultPageIsLandscape,
        backgroundColorArgb: Long = uiState.value.settings.defaultPaperColorArgb,
        templateDensity: Int = uiState.value.settings.defaultTemplateDensity,
        templateLineWidth: Float = uiState.value.settings.defaultTemplateLineWidth,
        customTemplate: CustomTemplateEntry? = null
    ): NotebookDocument {
        val resolvedFolder = folderId ?: uiState.value.selectedFolderId
        val resolvedSubject = if (resolvedFolder != null) {
            uiState.value.folders.firstOrNull { it.id == resolvedFolder }?.subject ?: subjectTag
        } else {
            subjectTag
        }
        val effectiveTemplate = if (customTemplate != null) PaperTemplate.BLANK else template
        return localRepo.createNotebook(
            title = title,
            template = effectiveTemplate,
            isInfiniteCanvas = isInfiniteCanvas,
            subjectTag = resolvedSubject,
            folderId = resolvedFolder,
            category = category,
            sizePreset = sizePreset,
            isLandscape = isLandscape,
            backgroundColorArgb = backgroundColorArgb,
            templateDensity = templateDensity,
            templateLineWidth = templateLineWidth,
            customBackgroundImagePath = customTemplate?.previewImagePath,
            customSourcePdfPath = customTemplate?.sourcePdfPath,
            customPdfPageIndex = customTemplate?.pdfPageIndex ?: -1,
            aspectRatioOverride = customTemplate?.aspectRatio
        )
    }

    suspend fun importCustomTemplateFromPdf(context: Context, uri: Uri): CustomTemplateEntry? {
        val originalName = DocumentImporter.resolveDisplayName(context, uri) ?: "Custom PDF Template"
        val res = DocumentImporter.importPdfProgressive(context, uri)
        return res.fold(
            onSuccess = { progressive ->
                val first = progressive.pageMetas.firstOrNull() ?: return@fold null
                val entry = CustomTemplateEntry(
                    id = "ct_${UUID.randomUUID().toString().take(8)}",
                    name = originalName,
                    previewImagePath = first.targetPath,
                    sourcePdfPath = progressive.localPdfPath,
                    pdfPageIndex = first.pdfPageIndex,
                    aspectRatio = first.aspectRatio
                )
                preferences.addCustomTemplate(entry)
                _extraState.update { it.copy(statusMessage = "Imported custom PDF template \"$originalName\"") }
                entry
            },
            onFailure = { err ->
                _extraState.update { it.copy(statusMessage = err.localizedMessage ?: "Failed to import custom PDF template") }
                null
            }
        )
    }

    suspend fun importCustomTemplateFromImage(context: Context, uri: Uri): CustomTemplateEntry? {
        val originalName = DocumentImporter.resolveDisplayName(context, uri) ?: "Custom Image Template"
        val res = DocumentImporter.copyImageToInternalStorage(context, uri)
        return res.fold(
            onSuccess = { path ->
                val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeFile(path, opts)
                val ratio = if (opts.outWidth > 0 && opts.outHeight > 0) {
                    (opts.outWidth.toFloat() / opts.outHeight.toFloat()).coerceIn(0.45f, 2.0f)
                } else {
                    PageSizePreset.A4.aspectRatio
                }
                val entry = CustomTemplateEntry(
                    id = "ct_${UUID.randomUUID().toString().take(8)}",
                    name = originalName,
                    previewImagePath = path,
                    aspectRatio = ratio
                )
                preferences.addCustomTemplate(entry)
                _extraState.update { it.copy(statusMessage = "Imported custom image template \"$originalName\"") }
                entry
            },
            onFailure = { err ->
                _extraState.update { it.copy(statusMessage = err.localizedMessage ?: "Failed to import custom image template") }
                null
            }
        )
    }

    fun deleteCustomTemplate(id: String) {
        viewModelScope.launch { preferences.removeCustomTemplate(id) }
    }

    suspend fun setDefaultTemplateBundle(
        template: PaperTemplate,
        sizePreset: PageSizePreset,
        isLandscape: Boolean,
        paperColorArgb: Long,
        density: Int,
        lineWidth: Float,
        customTemplatePath: String?
    ) {
        preferences.setDefaultTemplateBundle(
            template = template,
            sizePreset = sizePreset,
            isLandscape = isLandscape,
            paperColorArgb = paperColorArgb,
            density = density,
            lineWidth = lineWidth,
            customTemplatePath = customTemplatePath
        )
    }

    suspend fun createBookNotebookFromStore(
        title: String,
        template: PaperTemplate
    ): NotebookDocument {
        return localRepo.createNotebook(
            title = title,
            template = template,
            isInfiniteCanvas = false,
            subjectTag = "BOOK",
            folderId = null,
            category = DocumentCategory.BOOK_NOTEBOOK
        )
    }

    fun renameNotebook(id: String, newTitle: String) {
        val clean = newTitle.trim().take(80)
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val doc = localRepo.getNotebook(id) ?: return@launch
            localRepo.saveNotebook(
                doc.copy(
                    title = clean,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
            _extraState.update { it.copy(statusMessage = "Renamed to \"$clean\"") }
        }
    }

    fun duplicateNotebook(id: String) {
        viewModelScope.launch {
            val doc = localRepo.getNotebook(id) ?: return@launch
            val now = System.currentTimeMillis()
            val copyPages = doc.pages.mapIndexed { idx, page ->
                page.copy(
                    id = "pg_${UUID.randomUUID().toString().replace("-", "").take(8)}",
                    index = idx
                )
            }
            val copyDoc = doc.copy(
                id = "nb_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                title = "${doc.title} Copy",
                updatedAtMs = now,
                createdAtMs = now,
                lastOpenedAtMs = 0L,
                isCloudSynced = false,
                isShared = false,
                shareCode = null,
                isTrashed = false,
                pages = copyPages
            )
            localRepo.saveNotebook(copyDoc)
            _extraState.update { it.copy(statusMessage = "Duplicated \"${doc.title}\"") }
        }
    }

    fun setNotebookFavourite(id: String, favourite: Boolean) {
        viewModelScope.launch {
            val doc = localRepo.getNotebook(id) ?: return@launch
            localRepo.saveNotebook(doc.copy(isFavourite = favourite))
            _extraState.update {
                it.copy(
                    statusMessage = if (favourite) "Added to Favourites" else "Removed from Favourites"
                )
            }
        }
    }

    fun toggleFavourite(id: String) {
        viewModelScope.launch {
            val doc = localRepo.getNotebook(id) ?: return@launch
            localRepo.saveNotebook(doc.copy(isFavourite = !doc.isFavourite))
        }
    }

    fun deleteNotebook(id: String) {
        viewModelScope.launch {
            val doc = localRepo.getNotebook(id) ?: return@launch
            if (doc.isTrashed) {
                localRepo.deleteNotebook(id)
                _extraState.update { it.copy(statusMessage = "Deleted permanently") }
            } else {
                localRepo.saveNotebook(doc.copy(isTrashed = true))
                _extraState.update { it.copy(statusMessage = "Moved to Trash Bin") }
            }
        }
    }

    fun restoreNotebook(id: String) {
        viewModelScope.launch {
            val doc = localRepo.getNotebook(id) ?: return@launch
            localRepo.saveNotebook(doc.copy(isTrashed = false))
            _extraState.update { it.copy(statusMessage = "Restored from Trash") }
        }
    }

    fun createFolder(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            preferences.addFolder(name)
            _extraState.update { it.copy(statusMessage = "Folder \"$name\" created") }
        }
    }

    fun renameFolder(folderId: String, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch {
            preferences.renameFolder(folderId, newName)
            _extraState.update { it.copy(statusMessage = "Folder renamed") }
        }
    }

    fun toggleFolderFavourite(folderId: String) {
        viewModelScope.launch {
            preferences.toggleFolderFavourite(folderId)
        }
    }

    fun trashFolder(folderId: String) {
        viewModelScope.launch {
            preferences.trashFolder(folderId)
            _extraState.update {
                it.copy(
                    selectedFolderId = if (it.selectedFolderId == folderId) null else it.selectedFolderId,
                    statusMessage = "Folder moved to Trash Bin"
                )
            }
        }
    }

    fun restoreFolder(folderId: String) {
        viewModelScope.launch {
            preferences.restoreFolder(folderId)
            _extraState.update { it.copy(statusMessage = "Folder restored from Trash") }
        }
    }

    fun deleteFolderForever(folderId: String) {
        viewModelScope.launch {
            val currentDocs = localRepo.notebooks.first()
            currentDocs.filter { it.folderId == folderId }.forEach { doc ->
                localRepo.saveNotebook(doc.copy(folderId = null))
            }
            preferences.deleteFolderForever(folderId)
            _extraState.update {
                it.copy(
                    selectedFolderId = if (it.selectedFolderId == folderId) null else it.selectedFolderId,
                    statusMessage = "Folder permanently deleted"
                )
            }
        }
    }

    fun reportRewardedAdUnconfigured(offerTitle: String) {
        _extraState.update {
            it.copy(
                statusMessage = "Rewarded Ad Service Not Configured for \"$offerTitle\""
            )
        }
    }

    suspend fun importFileIntoNewNotebook(context: Context, uri: Uri, mimeType: String?): NotebookDocument? {
        val resolvedMime = mimeType ?: context.contentResolver.getType(uri)
        val originalName = DocumentImporter.resolveDisplayName(context, uri)
        val uriLower = uri.toString().lowercase()
        val isPdf = resolvedMime?.contains("pdf", ignoreCase = true) == true || uriLower.endsWith(".pdf")
        return if (isPdf) {
            val res = DocumentImporter.importPdfProgressive(context, uri)
            res.fold(
                onSuccess = { progressive ->
                    val pages = progressive.pageMetas.mapIndexed { idx, meta ->
                        NotebookPage(
                            id = "pg_${UUID.randomUUID().toString().take(8)}",
                            index = idx,
                            template = PaperTemplate.BLANK,
                            backgroundImagePath = meta.targetPath,
                            sourcePdfPath = progressive.localPdfPath,
                            pdfPageIndex = meta.pdfPageIndex,
                            aspectRatioOverride = meta.aspectRatio
                        )
                    }
                    val firstRatio = progressive.pageMetas.firstOrNull()?.aspectRatio
                        ?: PageSizePreset.A4.aspectRatio
                    val now = System.currentTimeMillis()
                    val doc = NotebookDocument(
                        id = "nb_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                        title = originalName ?: "Imported PDF Note",
                        updatedAtMs = now,
                        createdAtMs = now,
                        lastOpenedAtMs = now,
                        subjectTag = "PDF",
                        pageAspectRatio = firstRatio,
                        pages = pages
                    )
                    localRepo.saveNotebook(doc)
                    _extraState.update {
                        it.copy(statusMessage = "Imported ${pages.size} PDF page(s)")
                    }
                    viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                        DocumentImporter.renderRemainingPdfPages(progressive)
                    }
                    doc
                },
                onFailure = { err ->
                    _extraState.update { it.copy(statusMessage = err.localizedMessage ?: "PDF import failed") }
                    null
                }
            )
        } else if (resolvedMime?.startsWith("image/", ignoreCase = true) == true) {
            importImageIntoNewNotebook(context, uri, originalName ?: "Scanned Study Image")
        } else {
            val res = DocumentImporter.importDocText(context, uri, resolvedMime)
            res.fold(
                onSuccess = { extracted ->
                    val now = System.currentTimeMillis()
                    val doc = NotebookDocument(
                        id = "nb_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                        title = originalName ?: "Imported Study Document",
                        updatedAtMs = now,
                        createdAtMs = now,
                        subjectTag = "DOC",
                        pageAspectRatio = PageSizePreset.A4.aspectRatio,
                        pages = listOf(
                            NotebookPage(
                                id = "pg_${UUID.randomUUID().toString().take(8)}",
                                index = 0,
                                template = PaperTemplate.RULED,
                                textBoxes = listOf(
                                    CanvasTextBox(
                                        id = "tb_${UUID.randomUUID().toString().take(8)}",
                                        x = 64f,
                                        y = 120f,
                                        width = 500f,
                                        text = extracted.take(2500),
                                        fontSizeSp = 15f
                                    )
                                )
                            )
                        )
                    )
                    localRepo.saveNotebook(doc)
                    doc
                },
                onFailure = { err ->
                    _extraState.update { it.copy(statusMessage = err.localizedMessage ?: "File import failed") }
                    null
                }
            )
        }
    }

    suspend fun importImageIntoNewNotebook(context: Context, uri: Uri, title: String): NotebookDocument? {
        val res = DocumentImporter.copyImageToInternalStorage(context, uri)
        return res.fold(
            onSuccess = { path ->
                val now = System.currentTimeMillis()
                val doc = NotebookDocument(
                    id = "nb_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                    title = title,
                    updatedAtMs = now,
                    createdAtMs = now,
                    subjectTag = "SCAN",
                    pages = listOf(
                        NotebookPage(
                            id = "pg_${UUID.randomUUID().toString().take(8)}",
                            index = 0,
                            template = PaperTemplate.BLANK,
                            images = listOf(
                                CanvasImageItem(
                                    id = "img_${UUID.randomUUID().toString().take(8)}",
                                    uriString = path,
                                    x = 80f,
                                    y = 140f,
                                    width = 480f,
                                    height = 360f
                                )
                            )
                        )
                    )
                )
                localRepo.saveNotebook(doc)
                doc
            },
            onFailure = { err ->
                _extraState.update { it.copy(statusMessage = err.localizedMessage ?: "Image import failed") }
                null
            }
        )
    }

    fun addBookstoreListing(
        title: String,
        author: String,
        subject: String,
        listingType: String,
        priceLabel: String,
        description: String
    ) {
        if (title.isBlank()) return
        val newItem = BookstoreListing(
            id = "bk_${UUID.randomUUID().toString().take(8)}",
            title = title.trim(),
            author = author.ifBlank { "Community Contributor" },
            subject = subject.ifBlank { "General Study" },
            listingType = listingType,
            priceLabel = if (listingType == "Donate") "Free" else priceLabel.ifBlank { "$9.99" },
            pagesCount = 24,
            description = description.ifBlank { "Study resource uploaded to StyleX Bookstore." },
            sampleTemplate = PaperTemplate.RULED
        )
        _extraState.update {
            it.copy(
                bookstoreItems = listOf(newItem) + it.bookstoreItems,
                statusMessage = "Listing published to Bookstore"
            )
        }
    }

    fun syncAllToCloud() {
        if (Firebase.auth.currentUser == null) {
            _extraState.update { it.copy(statusMessage = "Sign in with Google on Profile to enable cloud backup") }
            return
        }
        viewModelScope.launch {
            _extraState.update { it.copy(isSyncingCloud = true) }
            val docs = uiState.value.notebooks.filterNot { it.isTrashed }
            var failures = 0
            docs.forEach { doc ->
                val res = cloudRepo.syncNotebook(
                    notebookId = doc.id,
                    title = doc.title,
                    templateType = doc.pages.firstOrNull()?.template?.name ?: "BLANK",
                    pageCount = doc.pages.size,
                    contentJson = localRepo.serializeDocument(doc),
                    isShared = doc.isShared
                )
                if (res.isFailure) failures++
            }
            _extraState.update {
                it.copy(
                    isSyncingCloud = false,
                    statusMessage = if (failures == 0) "Backed up ${docs.size} notebook(s) to cloud" else "Sync completed with $failures error(s)"
                )
            }
        }
    }

    fun publishSharedNote(doc: NotebookDocument, accessMode: String) {
        val user = Firebase.auth.currentUser
        if (user == null) {
            _extraState.update { it.copy(statusMessage = "Sign in with Google to publish cloud share permissions") }
            return
        }
        viewModelScope.launch {
            val preview = doc.pages.flatMap { it.textBoxes }.joinToString(" ") { it.text }.ifBlank {
                "${doc.pages.size} handwritten page(s) in ${doc.title}"
            }.take(400)
            val shareId = doc.shareCode ?: "sh_${doc.id}"
            cloudRepo.createOrUpdateSharedNote(
                shareId = shareId,
                ownerName = user.displayName ?: "StyleX Scholar",
                title = doc.title,
                previewText = preview,
                accessMode = accessMode,
                pageCount = doc.pages.size
            ).onSuccess {
                localRepo.saveNotebook(doc.copy(isShared = accessMode != "private", shareCode = shareId))
                _extraState.update { it.copy(statusMessage = "Sharing set to $accessMode") }
            }.onFailure { err ->
                _extraState.update { it.copy(statusMessage = err.localizedMessage ?: "Share update failed") }
            }
        }
    }

    fun revokeSharedNote(shareId: String) {
        viewModelScope.launch {
            cloudRepo.deleteSharedNote(shareId)
                .onSuccess { _extraState.update { it.copy(statusMessage = "Share link revoked") } }
        }
    }

    fun trashNotebooks(ids: Set<String>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            ids.forEach { id ->
                localRepo.getNotebook(id)?.let { doc ->
                    localRepo.saveNotebook(doc.copy(isTrashed = true))
                }
            }
            _extraState.update { it.copy(statusMessage = "Moved ${ids.size} item(s) to Trash Bin") }
        }
    }

    fun restoreNotebooks(ids: Set<String>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            ids.forEach { id ->
                localRepo.getNotebook(id)?.let { doc ->
                    localRepo.saveNotebook(doc.copy(isTrashed = false))
                }
            }
            _extraState.update { it.copy(statusMessage = "Restored ${ids.size} item(s)") }
        }
    }

    fun deleteNotebooksForever(ids: Set<String>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            ids.forEach { id -> localRepo.deleteNotebook(id) }
            _extraState.update { it.copy(statusMessage = "Permanently deleted ${ids.size} item(s)") }
        }
    }

    fun moveNotebooksToFolder(ids: Set<String>, folderId: String?) {
        if (ids.isEmpty()) return
        val folder = uiState.value.folders.firstOrNull { it.id == folderId }
        viewModelScope.launch {
            ids.forEach { id ->
                localRepo.getNotebook(id)?.let { doc ->
                    localRepo.saveNotebook(
                        doc.copy(
                            folderId = folderId,
                            subjectTag = folder?.subject ?: doc.subjectTag
                        )
                    )
                }
            }
            _extraState.update {
                it.copy(
                    statusMessage = if (folder != null) "Moved ${ids.size} note(s) to ${folder.name}"
                    else "Removed ${ids.size} note(s) from folder"
                )
            }
        }
    }

    fun setDefaultInputMode(mode: InputMode) {
        viewModelScope.launch { preferences.setDefaultInputMode(mode) }
    }

    fun setDefaultTemplate(template: PaperTemplate) {
        viewModelScope.launch { preferences.setDefaultTemplate(template) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun setPressureSensitivity(enabled: Boolean) {
        viewModelScope.launch { preferences.setPressureSensitivity(enabled) }
    }

    fun setPalmRejection(enabled: Boolean) {
        viewModelScope.launch { preferences.setPalmRejection(enabled) }
    }

    fun setTwoFingerTapAction(action: GestureAction) {
        viewModelScope.launch { preferences.setTwoFingerTapAction(action) }
    }

    fun setThreeFingerTapAction(action: GestureAction) {
        viewModelScope.launch { preferences.setThreeFingerTapAction(action) }
    }

    fun setDoubleTapAction(action: GestureAction) {
        viewModelScope.launch { preferences.setDoubleTapAction(action) }
    }

    fun setStylusDoubleClickAction(action: StylusButtonAction) {
        viewModelScope.launch { preferences.setStylusDoubleClickAction(action) }
    }

    fun setStylusHoldAction(action: StylusButtonAction) {
        viewModelScope.launch { preferences.setStylusHoldAction(action) }
    }

    fun setStylusPrimaryClickAction(action: StylusButtonAction) {
        viewModelScope.launch { preferences.setStylusPrimaryClickAction(action) }
    }

    fun setStylusSqueezeAction(action: StylusButtonAction) {
        viewModelScope.launch { preferences.setStylusSqueezeAction(action) }
    }

    fun clearStatusMessage() {
        _extraState.update { it.copy(statusMessage = null) }
    }
}

private fun defaultBookstoreListings(): List<BookstoreListing> = listOf(
    BookstoreListing(
        id = "bk_1",
        title = "Linear Algebra Visual Workbook",
        author = "Dr. Elena Vance",
        subject = "Mathematics",
        listingType = "Buy",
        priceLabel = "$14.00",
        pagesCount = 128,
        description = "Annotated vector spaces, eigenvalues, and SVD derivations with practice grids.",
        sampleTemplate = PaperTemplate.GRAPH
    ),
    BookstoreListing(
        id = "bk_2",
        title = "Organic Chemistry Reaction Atlas",
        author = "Prof. Marcus Lin",
        subject = "Chemistry",
        listingType = "Rent",
        priceLabel = "$4.50 / mo",
        pagesCount = 96,
        description = "Mechanism pathways, stereochemistry diagrams, and synthesis flashcards.",
        sampleTemplate = PaperTemplate.DOTTED
    ),
    BookstoreListing(
        id = "bk_3",
        title = "AP Physics C: Mechanics Lab Notes",
        author = "OpenSTEM Collective",
        subject = "Physics",
        listingType = "Donate",
        priceLabel = "Free",
        pagesCount = 64,
        description = "Community-donated rotational dynamics and conservation laws study packet.",
        sampleTemplate = PaperTemplate.MATH
    )
)

private fun defaultClassroomItems(): List<ClassroomItem> = listOf(
    ClassroomItem(
        id = "cls_1",
        courseName = "MATH 302 · Multivariable Calculus",
        instructor = "Dr. A. Kapoor",
        schedule = "Mon / Wed · 10:00 AM",
        activeWhiteboardTitle = "Stokes' Theorem & Surface Integrals",
        lectureRecordingDuration = "48m lecture audio",
        studentsCount = 42
    ),
    ClassroomItem(
        id = "cls_2",
        courseName = "CS 240 · Algorithms & Graph Theory",
        instructor = "Prof. S. Takahashi",
        schedule = "Tue / Thu · 2:00 PM",
        activeWhiteboardTitle = "Shortest Paths & Flow Networks",
        lectureRecordingDuration = "55m lecture audio",
        studentsCount = 64
    )
)

private fun defaultMarketplaceOffers(): List<MarketplaceOfferItem> = listOf(
    MarketplaceOfferItem(
        id = "mp_tool_audio",
        title = "Lecture Audio Sync",
        subtitle = "Record synchronized class audio alongside handwritten ink strokes.",
        category = MarketplaceCategory.PREMIUM_TOOLS,
        accessModel = MarketplaceAccessModel.TEMPORARY_24H,
        isFeatureImplemented = true
    ),
    MarketplaceOfferItem(
        id = "mp_tool_tape",
        title = "Active Recall Study Tape",
        subtitle = "Cover formulas and terms on any page, then tap to reveal during review.",
        category = MarketplaceCategory.PREMIUM_TOOLS,
        accessModel = MarketplaceAccessModel.TEMPORARY_24H,
        isFeatureImplemented = true
    ),
    MarketplaceOfferItem(
        id = "mp_tool_ai",
        title = "AI Study Assistant",
        subtitle = "Summarize notes and generate practice questions via Firebase AI Logic.",
        category = MarketplaceCategory.PREMIUM_TOOLS,
        accessModel = MarketplaceAccessModel.TEMPORARY_24H,
        isFeatureImplemented = true
    ),
    MarketplaceOfferItem(
        id = "mp_tmpl_cornell",
        title = "Cornell Study Pro",
        subtitle = "Structured cue column, main note canvas, and bottom summary band.",
        category = MarketplaceCategory.SPECIAL_TEMPLATES,
        accessModel = MarketplaceAccessModel.PERMANENT_OWNERSHIP,
        isFeatureImplemented = true
    ),
    MarketplaceOfferItem(
        id = "mp_tmpl_music",
        title = "Music Score Manuscript",
        subtitle = "Multi-staff manuscript paper designed for composition and harmony notes.",
        category = MarketplaceCategory.SPECIAL_TEMPLATES,
        accessModel = MarketplaceAccessModel.PERMANENT_OWNERSHIP,
        isFeatureImplemented = true
    ),
    MarketplaceOfferItem(
        id = "mp_tmpl_hex",
        title = "Organic Chemistry Hex Grid",
        subtitle = "Precision hexagonal lattice template for ring mechanisms and synthesis.",
        category = MarketplaceCategory.SPECIAL_TEMPLATES,
        accessModel = MarketplaceAccessModel.PERMANENT_OWNERSHIP,
        isFeatureImplemented = true
    ),
    MarketplaceOfferItem(
        id = "mp_feat_3d",
        title = "3D Molecular & Geometry Embeds",
        subtitle = "Interactive 3D structural models embedded directly in study notebooks.",
        category = MarketplaceCategory.CREATIVE_FEATURES,
        accessModel = MarketplaceAccessModel.COMING_SOON,
        isFeatureImplemented = false
    ),
    MarketplaceOfferItem(
        id = "mp_feat_collab",
        title = "Live Co-Editing Presence",
        subtitle = "Real-time multi-stylus whiteboard cursors for study groups.",
        category = MarketplaceCategory.CREATIVE_FEATURES,
        accessModel = MarketplaceAccessModel.COMING_SOON,
        isFeatureImplemented = false
    )
)
