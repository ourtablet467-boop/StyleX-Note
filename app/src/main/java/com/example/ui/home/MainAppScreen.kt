package com.example.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.local.LocalWorkspaceRepository
import com.example.data.local.StyleXDatabase
import com.example.data.local.WorkspacePreferences
import com.example.data.remote.AiAssistantRepository
import com.example.data.remote.CloudRepository
import com.example.data.remote.authStateFlow
import com.example.ui.annotation.AnnotationViewModel
import com.example.ui.annotation.AnnotationWorkspaceScreen
import com.example.ui.theme.*
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

@Composable
fun StyleXRootApp() {
    val context = LocalContext.current
    val appContext = context.applicationContext

    val db = remember { StyleXDatabase.getInstance(appContext) }
    val localRepo = remember { LocalWorkspaceRepository(db.notebookDao(), db.clipboardDao()) }
    val preferences = remember { WorkspacePreferences(appContext) }
    val cloudRepo = remember { CloudRepository(appContext) }
    val aiRepo = remember { AiAssistantRepository() }
    val audioManager = remember { com.example.util.AudioRecorderManager(appContext) }
    val appSettings by preferences.settingsFlow.collectAsStateWithLifecycle(
        initialValue = com.example.data.local.WorkspaceSettingsState()
    )

    val currentUser by Firebase.auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    var activeNotebookId by remember { mutableStateOf<String?>(null) }

    StyleXTheme(themeMode = appSettings.themeMode) {
        if (activeNotebookId != null) {
        // Dedicated Immersive Annotation Workspace (5-tab main navigation is NOT shown here)
        val nbId = activeNotebookId!!
        val annotationVm: AnnotationViewModel = viewModel(
            key = "annotation_$nbId",
            factory = object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AnnotationViewModel(
                        notebookId = nbId,
                        localRepo = localRepo,
                        preferences = preferences,
                        cloudRepo = cloudRepo,
                        aiRepo = aiRepo,
                        audioManager = audioManager
                    ) as T
                }
            }
        )
        AnnotationWorkspaceScreen(
            viewModel = annotationVm,
            onExitWorkspace = { activeNotebookId = null }
        )
    } else {
        val homeVm: HomeViewModel = viewModel(
            key = "home_${currentUser?.uid ?: "offline"}",
            factory = object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return HomeViewModel(localRepo, preferences, cloudRepo) as T
                }
            }
        )

        LaunchedEffect(currentUser?.uid) {
            if (currentUser != null) {
                homeVm.startCloudObserversIfSignedIn()
            }
        }

        MainFiveTabShell(
            homeViewModel = homeVm,
            currentUser = currentUser,
            onOpenNotebook = { id -> activeNotebookId = id }
        )
        }
    }
}

@Composable
fun MainFiveTabShell(
    homeViewModel: HomeViewModel,
    currentUser: com.google.firebase.auth.FirebaseUser?,
    onOpenNotebook: (String) -> Unit
) {
    val state by homeViewModel.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    var activeTab by remember { mutableStateOf(MainDestination.HOME) }
    var isMarketplaceOpen by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showHelpDialog by remember { mutableStateOf(false) }

    val handleBackNavigation = drawerState.isOpen ||
        isMarketplaceOpen ||
        activeTab != MainDestination.HOME ||
        state.selectedFolderId != null ||
        state.selectedDrawerSection != HomeDrawerSection.HOME

    BackHandler(enabled = handleBackNavigation) {
        when {
            drawerState.isOpen -> scope.launch { drawerState.close() }
            isMarketplaceOpen -> isMarketplaceOpen = false
            activeTab == MainDestination.HOME && state.selectedFolderId != null -> {
                homeViewModel.setDrawerSection(HomeDrawerSection.FOLDERS, null)
            }
            activeTab == MainDestination.HOME && state.selectedDrawerSection != HomeDrawerSection.HOME -> {
                homeViewModel.setDrawerSection(HomeDrawerSection.HOME, null)
            }
            activeTab != MainDestination.HOME -> {
                activeTab = MainDestination.HOME
            }
        }
    }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            homeViewModel.clearStatusMessage()
        }
    }

    val navItems = remember {
        listOf(
            NavDestMeta(MainDestination.HOME, R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home),
            NavDestMeta(MainDestination.BOOKSTORE, R.string.nav_bookstore, Icons.Rounded.MenuBook, Icons.Outlined.MenuBook),
            NavDestMeta(MainDestination.CLASSROOM, R.string.nav_classroom, Icons.Rounded.School, Icons.Outlined.School),
            NavDestMeta(MainDestination.SHARE, R.string.nav_share, Icons.Rounded.Share, Icons.Outlined.Share),
            NavDestMeta(MainDestination.PROFILE, R.string.nav_profile, Icons.Rounded.Person, Icons.Outlined.Person)
        )
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = true,
        drawerContent = {
            StyleXDrawerContent(
                state = state,
                activeTab = activeTab,
                isMarketplaceOpen = isMarketplaceOpen,
                onSelectHomeSection = { section ->
                    isMarketplaceOpen = false
                    homeViewModel.setDrawerSection(section, null)
                    activeTab = MainDestination.HOME
                    scope.launch { drawerState.close() }
                },
                onSelectTab = { dest ->
                    isMarketplaceOpen = false
                    activeTab = dest
                    scope.launch { drawerState.close() }
                },
                onOpenMarketplace = {
                    isMarketplaceOpen = true
                    scope.launch { drawerState.close() }
                },
                onOpenSettings = {
                    scope.launch { drawerState.close() }
                    showSettingsDialog = true
                },
                onOpenHelp = {
                    scope.launch { drawerState.close() }
                    showHelpDialog = true
                }
            )
        }
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            // Keep bottom bar in portrait on both phones and tablets; switch to left rail only in landscape
            val useRail = maxWidth > maxHeight

            if (useRail) {
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    contentWindowInsets = WindowInsets.safeDrawing
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        NavigationRail(
                            containerColor = MidnightNavy,
                            contentColor = Color.White,
                            modifier = Modifier.testTag("main_navigation_rail")
                        ) {
                            Spacer(Modifier.height(12.dp))
                            navItems.forEach { item ->
                                val selected = !isMarketplaceOpen && activeTab == item.dest
                                val labelText = stringResource(item.labelRes)
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        isMarketplaceOpen = false
                                        activeTab = item.dest
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.activeIcon else item.inactiveIcon,
                                            contentDescription = labelText
                                        )
                                    },
                                    label = { Text(labelText, fontSize = 10.sp, fontWeight = FontWeight.SemiBold) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = Color.White,
                                        selectedTextColor = SoftViolet,
                                        indicatorColor = ElectricViolet,
                                        unselectedIconColor = Color.White.copy(alpha = 0.65f),
                                        unselectedTextColor = Color.White.copy(alpha = 0.65f)
                                    ),
                                    modifier = Modifier.testTag("nav_tab_${item.dest.name.lowercase()}")
                                )
                            }
                        }
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            ActiveTabBody(
                                activeTab = activeTab,
                                isMarketplaceOpen = isMarketplaceOpen,
                                state = state,
                                currentUser = currentUser,
                                homeViewModel = homeViewModel,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onOpenBookstore = {
                                    isMarketplaceOpen = false
                                    activeTab = MainDestination.BOOKSTORE
                                },
                                onOpenShareTab = {
                                    isMarketplaceOpen = false
                                    activeTab = MainDestination.SHARE
                                },
                                onOpenNotebook = onOpenNotebook,
                                onCreateAndOpen = { title, tmpl, infinite ->
                                    scope.launch {
                                        val created = homeViewModel.createNotebook(
                                            title = title,
                                            template = tmpl,
                                            isInfiniteCanvas = infinite
                                        )
                                        onOpenNotebook(created.id)
                                    }
                                },
                                onCreateBookNotebookAndOpen = { title, tmpl ->
                                    scope.launch {
                                        val created = homeViewModel.createBookNotebookFromStore(title, tmpl)
                                        onOpenNotebook(created.id)
                                    }
                                }
                            )
                        }
                    }
                }
            } else {
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    contentWindowInsets = WindowInsets.safeDrawing,
                    bottomBar = {
                        NavigationBar(
                            containerColor = MidnightNavy,
                            contentColor = Color.White,
                            windowInsets = WindowInsets.navigationBars,
                            modifier = Modifier.testTag("main_navigation_bar")
                        ) {
                            navItems.forEach { item ->
                                val selected = !isMarketplaceOpen && activeTab == item.dest
                                val labelText = stringResource(item.labelRes)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        isMarketplaceOpen = false
                                        activeTab = item.dest
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.activeIcon else item.inactiveIcon,
                                            contentDescription = labelText
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = labelText,
                                            fontSize = 10.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = Color.White,
                                        selectedTextColor = SoftViolet,
                                        indicatorColor = ElectricViolet,
                                        unselectedIconColor = Color.White.copy(alpha = 0.65f),
                                        unselectedTextColor = Color.White.copy(alpha = 0.65f)
                                    ),
                                    modifier = Modifier.testTag("nav_tab_${item.dest.name.lowercase()}")
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        ActiveTabBody(
                            activeTab = activeTab,
                            isMarketplaceOpen = isMarketplaceOpen,
                            state = state,
                            currentUser = currentUser,
                            homeViewModel = homeViewModel,
                            onOpenDrawer = { scope.launch { drawerState.open() } },
                            onOpenBookstore = {
                                isMarketplaceOpen = false
                                activeTab = MainDestination.BOOKSTORE
                            },
                            onOpenShareTab = {
                                isMarketplaceOpen = false
                                activeTab = MainDestination.SHARE
                            },
                            onOpenNotebook = onOpenNotebook,
                            onCreateAndOpen = { title, tmpl, infinite ->
                                scope.launch {
                                    val created = homeViewModel.createNotebook(
                                        title = title,
                                        template = tmpl,
                                        isInfiniteCanvas = infinite
                                    )
                                    onOpenNotebook(created.id)
                                }
                            },
                            onCreateBookNotebookAndOpen = { title, tmpl ->
                                scope.launch {
                                    val created = homeViewModel.createBookNotebookFromStore(title, tmpl)
                                    onOpenNotebook(created.id)
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    if (showSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            containerColor = MidnightNavyElevated,
            titleContentColor = Color.White,
            title = { Text("StyleX Settings", fontWeight = FontWeight.Bold) },
            text = {
                com.example.ui.common.StyleXSettingsBody(
                    settings = state.settings,
                    onSelectTheme = { homeViewModel.setThemeMode(it) },
                    onSelectDefaultInputMode = { homeViewModel.setDefaultInputMode(it) },
                    onSelectDefaultTemplate = { homeViewModel.setDefaultTemplate(it) },
                    onSetPressureSensitivity = { homeViewModel.setPressureSensitivity(it) },
                    onSetPalmRejection = { homeViewModel.setPalmRejection(it) },
                    onSetTwoFingerTap = { homeViewModel.setTwoFingerTapAction(it) },
                    onSetThreeFingerTap = { homeViewModel.setThreeFingerTapAction(it) },
                    onSetDoubleTap = { homeViewModel.setDoubleTapAction(it) },
                    onSetStylusDoubleClick = { homeViewModel.setStylusDoubleClickAction(it) },
                    onSetStylusHold = { homeViewModel.setStylusHoldAction(it) },
                    onSetStylusPrimary = { homeViewModel.setStylusPrimaryClickAction(it) },
                    onSetStylusSqueeze = { homeViewModel.setStylusSqueezeAction(it) }
                )
            },
            confirmButton = {
                Button(
                    onClick = { showSettingsDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                ) { Text("Done") }
            }
        )
    }

    if (showHelpDialog) {
        AlertDialog(
            onDismissRequest = { showHelpDialog = false },
            title = { Text("StyleX Help & Guide") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("• Two-finger pinch zooms smoothly; drag pans across standard or infinite pages.")
                    Text("• Bottom-left box appears when scrolling: tap P1/N or 100% to jump with keyboard, Lock to freeze zoom, or Pointer for fullscreen presentation.")
                    Text("• Stylus mode protects against accidental palm ink while scrolling with a single finger.")
                }
            },
            confirmButton = {
                Button(onClick = { showHelpDialog = false }) { Text("Got it") }
            }
        )
    }
}

@Composable
private fun StyleXDrawerContent(
    state: MainHomeUiState,
    activeTab: MainDestination,
    isMarketplaceOpen: Boolean,
    onSelectHomeSection: (HomeDrawerSection) -> Unit,
    onSelectTab: (MainDestination) -> Unit,
    onOpenMarketplace: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHelp: () -> Unit
) {
    ModalDrawerSheet(
        modifier = Modifier
            .width(292.dp)
            .testTag("home_navigation_drawer"),
        drawerContainerColor = MidnightNavy,
        drawerContentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Header with official StyleX logo
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.stylex_official_logo),
                    contentDescription = "StyleX Note logo",
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "StyleX ",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                        Text(
                            text = "NOTE",
                            color = ElectricVioletBright,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp
                        )
                    }
                    Text(
                        text = "Tablet Studio",
                        color = Color.White.copy(alpha = 0.62f),
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            DrawerNavRow(
                label = "Home",
                icon = Icons.Rounded.Home,
                selected = !isMarketplaceOpen && activeTab == MainDestination.HOME && state.selectedDrawerSection == HomeDrawerSection.HOME,
                tag = "drawer_item_home",
                onClick = { onSelectHomeSection(HomeDrawerSection.HOME) }
            )
            DrawerNavRow(
                label = "All Notes",
                icon = Icons.Rounded.Description,
                selected = !isMarketplaceOpen && activeTab == MainDestination.HOME && state.selectedDrawerSection == HomeDrawerSection.ALL_NOTES,
                tag = "drawer_item_all_notes",
                onClick = { onSelectHomeSection(HomeDrawerSection.ALL_NOTES) }
            )
            DrawerNavRow(
                label = "Recent",
                icon = Icons.Rounded.Schedule,
                selected = !isMarketplaceOpen && activeTab == MainDestination.HOME && state.selectedDrawerSection == HomeDrawerSection.RECENT,
                tag = "drawer_item_recent",
                onClick = { onSelectHomeSection(HomeDrawerSection.RECENT) }
            )
            DrawerNavRow(
                label = "Favourites",
                icon = Icons.Rounded.StarOutline,
                selected = !isMarketplaceOpen && activeTab == MainDestination.HOME && state.selectedDrawerSection == HomeDrawerSection.FAVOURITES,
                tag = "drawer_item_favourites",
                onClick = { onSelectHomeSection(HomeDrawerSection.FAVOURITES) }
            )
            DrawerNavRow(
                label = "Folders",
                icon = Icons.Rounded.FolderOpen,
                selected = !isMarketplaceOpen && activeTab == MainDestination.HOME && state.selectedDrawerSection == HomeDrawerSection.FOLDERS,
                tag = "drawer_item_folders",
                onClick = { onSelectHomeSection(HomeDrawerSection.FOLDERS) }
            )
            DrawerNavRow(
                label = "Notebooks",
                icon = Icons.Rounded.AutoStories,
                selected = !isMarketplaceOpen && activeTab == MainDestination.HOME && state.selectedDrawerSection == HomeDrawerSection.NOTEBOOKS,
                tag = "drawer_item_notebook",
                onClick = { onSelectHomeSection(HomeDrawerSection.NOTEBOOKS) }
            )
            DrawerNavRow(
                label = "Classroom",
                icon = Icons.Rounded.School,
                selected = !isMarketplaceOpen && activeTab == MainDestination.CLASSROOM,
                tag = "drawer_item_classroom",
                onClick = { onSelectTab(MainDestination.CLASSROOM) }
            )
            DrawerNavRow(
                label = "Bookstore",
                icon = Icons.Rounded.MenuBook,
                selected = !isMarketplaceOpen && activeTab == MainDestination.BOOKSTORE,
                tag = "drawer_item_bookstore",
                onClick = { onSelectTab(MainDestination.BOOKSTORE) }
            )
            DrawerNavRow(
                label = "Marketplace",
                icon = Icons.Rounded.Storefront,
                selected = isMarketplaceOpen,
                tag = "drawer_item_marketplace",
                onClick = onOpenMarketplace
            )
            DrawerNavRow(
                label = "Trash Bin",
                icon = Icons.Rounded.DeleteOutline,
                selected = !isMarketplaceOpen && activeTab == MainDestination.HOME && state.selectedDrawerSection == HomeDrawerSection.TRASH,
                tag = "drawer_item_trash",
                onClick = { onSelectHomeSection(HomeDrawerSection.TRASH) }
            )
            DrawerNavRow(
                label = "Profile",
                icon = Icons.Rounded.PersonOutline,
                selected = !isMarketplaceOpen && activeTab == MainDestination.PROFILE,
                tag = "drawer_item_profile",
                onClick = { onSelectTab(MainDestination.PROFILE) }
            )

            Spacer(Modifier.weight(1f, fill = true))
            HorizontalDivider(color = IndigoBorder, modifier = Modifier.padding(vertical = 8.dp))

            DrawerNavRow(
                label = "Settings",
                icon = Icons.Rounded.Settings,
                selected = false,
                tag = "drawer_item_settings",
                onClick = onOpenSettings
            )
            DrawerNavRow(
                label = "Help & Guide",
                icon = Icons.Rounded.HelpOutline,
                selected = false,
                tag = "drawer_item_help",
                onClick = onOpenHelp
            )
        }
    }
}

@Composable
private fun DrawerNavRow(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 46.dp)
            .clip(RoundedCornerShape(12.dp))
            .testTag(tag)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) Color.White else Color.Transparent
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) ElectricViolet else Color.White.copy(alpha = 0.72f),
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(14.dp))
            Text(
                text = label,
                color = if (selected) ElectricViolet else Color.White.copy(alpha = 0.88f),
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun ActiveTabBody(
    activeTab: MainDestination,
    isMarketplaceOpen: Boolean,
    state: MainHomeUiState,
    currentUser: com.google.firebase.auth.FirebaseUser?,
    homeViewModel: HomeViewModel,
    onOpenDrawer: () -> Unit,
    onOpenBookstore: () -> Unit,
    onOpenShareTab: () -> Unit,
    onOpenNotebook: (String) -> Unit,
    onCreateAndOpen: (String, com.example.data.model.PaperTemplate, Boolean) -> Unit,
    onCreateBookNotebookAndOpen: (String, com.example.data.model.PaperTemplate) -> Unit
) {
    if (isMarketplaceOpen) {
        MarketplaceTabContent(
            state = state,
            onOpenDrawer = onOpenDrawer,
            onReportAdUnconfigured = { homeViewModel.reportRewardedAdUnconfigured(it) }
        )
        return
    }
    when (activeTab) {
        MainDestination.HOME -> HomeTabContent(
            state = state,
            homeViewModel = homeViewModel,
            onOpenDrawer = onOpenDrawer,
            onOpenBookstore = onOpenBookstore,
            onOpenShareTab = onOpenShareTab,
            onOpenNotebook = onOpenNotebook,
            onCreateNotebook = onCreateAndOpen
        )
        MainDestination.BOOKSTORE -> BookstoreTabContent(
            state = state,
            onOpenDrawer = onOpenDrawer,
            onCreateNotebookFromSample = { t, tmpl -> onCreateBookNotebookAndOpen(t, tmpl) },
            onAddListing = { t, a, s, ty, p, d -> homeViewModel.addBookstoreListing(t, a, s, ty, p, d) }
        )
        MainDestination.CLASSROOM -> ClassroomTabContent(
            state = state,
            onOpenDrawer = onOpenDrawer,
            onOpenWhiteboard = { t, tmpl -> onCreateAndOpen(t, tmpl, false) }
        )
        MainDestination.SHARE -> ShareTabContent(
            state = state,
            currentUser = currentUser,
            onOpenDrawer = onOpenDrawer,
            onPublishShare = { doc, mode -> homeViewModel.publishSharedNote(doc, mode) },
            onRevokeShare = { homeViewModel.revokeSharedNote(it) }
        )
        MainDestination.PROFILE -> ProfileTabContent(
            state = state,
            currentUser = currentUser,
            onOpenDrawer = onOpenDrawer,
            onAuthSuccess = { homeViewModel.startCloudObserversIfSignedIn() },
            onSyncCloudNow = { homeViewModel.syncAllToCloud() },
            onDefaultInputModeChange = { homeViewModel.setDefaultInputMode(it) },
            onDefaultTemplateChange = { homeViewModel.setDefaultTemplate(it) }
        )
    }
}

private data class NavDestMeta(
    val dest: MainDestination,
    val labelRes: Int,
    val activeIcon: ImageVector,
    val inactiveIcon: ImageVector
)
