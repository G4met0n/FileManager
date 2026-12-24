package com.meatproxy.filemanager

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.meatproxy.filemanager.data.model.ClipboardAction
import com.meatproxy.filemanager.data.model.FileCategory
import com.meatproxy.filemanager.data.model.FileItem
import com.meatproxy.filemanager.ui.FileManagerViewModel
import com.meatproxy.filemanager.ui.components.ConfirmActionDialog
import com.meatproxy.filemanager.ui.components.FileDetailsDialog
import com.meatproxy.filemanager.ui.components.FloatingBottomNavigation
import com.meatproxy.filemanager.ui.components.FloatingSelectionOverlay
import com.meatproxy.filemanager.ui.components.LiquidBackdropState
import com.meatproxy.filemanager.ui.components.LocalLiquidBackdrop
import com.meatproxy.filemanager.ui.components.MainTab
import com.meatproxy.filemanager.ui.components.TextInputModalDialog
import com.meatproxy.filemanager.ui.components.liquidBackdropSource
import com.meatproxy.filemanager.ui.motion.FmMotion
import com.meatproxy.filemanager.ui.motion.InteractiveBackContainer
import com.meatproxy.filemanager.ui.motion.LocalNavAnimatedVisibilityScope
import com.meatproxy.filemanager.ui.motion.LocalSharedTransitionScope
import com.meatproxy.filemanager.ui.screens.BrowseScreen
import com.meatproxy.filemanager.ui.screens.CategoryAndCollectionScreen
import com.meatproxy.filemanager.ui.screens.CollectionMode
import com.meatproxy.filemanager.ui.screens.MyPhoneScreen
import com.meatproxy.filemanager.ui.screens.RecentScreen
import com.meatproxy.filemanager.ui.screens.RecentlyDeletedScreen
import com.meatproxy.filemanager.ui.screens.SearchScreen
import com.meatproxy.filemanager.ui.screens.SettingsScreen
import com.meatproxy.filemanager.ui.screens.SourceScreen
import com.meatproxy.filemanager.ui.screens.toCollectionMode
import com.meatproxy.filemanager.ui.theme.FileManagerTheme
import com.meatproxy.filemanager.ui.theme.FmColors
import com.meatproxy.filemanager.ui.theme.LocalHazeState
import com.meatproxy.filemanager.ui.theme.resolveIsDarkTheme
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import kotlinx.coroutines.launch
import java.io.File

private object Routes {
    const val RECENT = "recent"
    const val BROWSE = "browse"
    const val SEARCH = "search"
    const val CATEGORY = "category/{category}"
    const val DOWNLOADS = "downloads"
    const val FAVORITES = "favorites"
    const val MY_PHONE = "my_phone"
    const val SOURCE = "source/{sourceId}/{sourceTitle}"
    const val SETTINGS = "settings"
    const val RECENTLY_DELETED = "recently_deleted"
    const val DISK_USAGE = "disk_usage"
    const val DUPLICATE_FINDER = "duplicate_finder"
    const val HASH_METADATA = "hash_metadata/{path}"
    const val CODE_HEX_VIEWER = "code_hex_viewer/{path}/{line}"
    const val SAF_BROWSER = "saf_browser/{treeUri}/{title}"
    const val GOOGLE_DRIVE = "google_drive/{email}"
    const val SHIZUKU_BROWSER = "shizuku_browser/{path}/{title}"
    const val MOUNT_BROWSER = "mount_browser/{mountId}"
    const val FOLDER_SYNC = "folder_sync/{initialLeftPath}"
    const val GITHUB_HUB = "github_hub"
    const val GITHUB_REPO = "github_repo/{owner}/{repo}/{branch}"
}

class MainActivity : ComponentActivity() {

    private val viewModel: FileManagerViewModel by viewModels()
    private val pendingOAuthUri = kotlinx.coroutines.flow.MutableStateFlow<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingOAuthIntent(intent)
        enableEdgeToEdge()
        setContent {
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val visualStyle by viewModel.visualStyle.collectAsStateWithLifecycle()
            val performanceMode by viewModel.performanceMode.collectAsStateWithLifecycle()
            val isDark = resolveIsDarkTheme(themeMode)

            LaunchedEffect(isDark) {
                if (isDark) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    )
                } else {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        ),
                        navigationBarStyle = SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    )
                }
            }

            val oauthRedirectUri by pendingOAuthUri.collectAsStateWithLifecycle()
            FileManagerTheme(
                themeMode = themeMode,
                visualStyle = visualStyle,
                performanceMode = performanceMode
            ) {
                FileManagerRoot(
                    viewModel = viewModel,
                    pendingOAuthRedirectUri = oauthRedirectUri,
                    onConsumeOAuthRedirect = { pendingOAuthUri.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingOAuthIntent(intent)
    }

    private fun handleIncomingOAuthIntent(intent: Intent?) {
        val data = intent?.data
        if (com.meatproxy.filemanager.data.drive.GoogleDriveAuthManager.isOAuthRedirectUri(data)) {
            pendingOAuthUri.value = data
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onAppResumed()
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun FileManagerRoot(
    viewModel: FileManagerViewModel,
    pendingOAuthRedirectUri: Uri?,
    onConsumeOAuthRedirect: () -> Unit
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    // Only collect root-level selection state here; each destination collects its own slices!
    val selectedPaths by viewModel.selectedPaths.collectAsStateWithLifecycle()
    val favoritePaths by viewModel.favoritePaths.collectAsStateWithLifecycle()

    val selectedItems = remember(selectedPaths) {
        val repo = (context.applicationContext as FileManagerApp).storageRepository
        selectedPaths.mapNotNull { p ->
            val f = File(p)
            if (f.exists()) repo.toFileItem(f) else null
        }
    }
    val allSelectedAreFavorites = remember(selectedPaths, favoritePaths) {
        selectedPaths.isNotEmpty() && selectedPaths.all { it in favoritePaths }
    }

    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var convertItem by remember { mutableStateOf<FileItem?>(null) }
    var batchRenameFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var createArchiveFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var extractArchiveFile by remember { mutableStateOf<File?>(null) }
    var detailsItem by remember { mutableStateOf<FileItem?>(null) }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.onAppResumed()
    }

    val requestStorageAccess: () -> Unit = remember(context) {
        {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
                runCatching { context.startActivity(intent) }.onFailure {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                }
            } else {
                mediaPermissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.READ_EXTERNAL_STORAGE,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE
                    )
                )
            }
        }
    }

    var pendingSafProvider by remember { mutableStateOf<com.meatproxy.filemanager.data.ExternalSourceItem?>(null) }

    val openSafTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        val provider = pendingSafProvider
        pendingSafProvider = null
        if (treeUri != null) {
            val title = provider?.displayName
                ?: com.meatproxy.filemanager.data.SafRepository.extractReadableTreeName(treeUri)
            viewModel.onSafTreeConnected(
                treeUri = treeUri,
                fallbackLabel = title,
                packageName = provider?.packageName.orEmpty()
            )
            navController.navigate("saf_browser/${Uri.encode(treeUri.toString())}/${Uri.encode(title)}")
        }
    }

    val openExternalDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { docUri ->
        if (docUri != null) {
            val ok = com.meatproxy.filemanager.data.SafRepository.openDocument(context, docUri, null)
            if (!ok) {
                viewModel.notifyMessage("No app found to open the selected file")
            }
        }
    }

    var showConnectDriveSheet by remember { mutableStateOf(false) }

    LaunchedEffect(pendingOAuthRedirectUri) {
        val uri = pendingOAuthRedirectUri ?: return@LaunchedEffect
        onConsumeOAuthRedirect()
        viewModel.handleGoogleDriveRedirect(uri) { email ->
            navController.navigate("google_drive/${Uri.encode(email)}")
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Routes.RECENT

    val activeMainTab = remember(currentRoute) {
        if (currentRoute == Routes.RECENT) MainTab.RECENT else MainTab.BROWSE
    }

    var showAddMountSheet by remember { mutableStateOf(false) }

    val showBottomBar = selectedPaths.isEmpty() && currentRoute !in setOf(
        Routes.SEARCH,
        Routes.SETTINGS,
        Routes.RECENTLY_DELETED,
        Routes.DISK_USAGE,
        Routes.DUPLICATE_FINDER,
        Routes.HASH_METADATA,
        Routes.CODE_HEX_VIEWER,
        Routes.SAF_BROWSER,
        Routes.GOOGLE_DRIVE,
        Routes.SHIZUKU_BROWSER,
        Routes.MOUNT_BROWSER,
        Routes.FOLDER_SYNC,
        Routes.GITHUB_HUB,
        Routes.GITHUB_REPO
    )

    val navigateToSettings = remember(navController) {
        {
            viewModel.clearSelection()
            navController.navigate(Routes.SETTINGS)
        }
    }
    val navigateToRecentlyDeleted = remember(navController) {
        {
            viewModel.clearSelection()
            viewModel.loadTrash()
            navController.navigate(Routes.RECENTLY_DELETED)
        }
    }

    val reducedMotion = FmMotion.isReducedMotion
    val useRootBlur = com.meatproxy.filemanager.ui.theme.FmMaterial.current.useBackdropBlur
    val liquidBackdropState = remember { LiquidBackdropState() }
    val tabSlideSpec = remember {
        androidx.compose.animation.core.spring<androidx.compose.ui.unit.IntOffset>(
            dampingRatio = 0.92f,
            stiffness = 560f,
            visibilityThreshold = androidx.compose.ui.unit.IntOffset(1, 1)
        )
    }

    val popOffsetSpec = remember {
        androidx.compose.animation.core.spring<androidx.compose.ui.unit.IntOffset>(
            dampingRatio = 0.96f,
            stiffness = 260f,
            visibilityThreshold = androidx.compose.ui.unit.IntOffset(1, 1)
        )
    }
    val popScaleSpec = remember {
        androidx.compose.animation.core.spring<Float>(
            dampingRatio = 0.96f,
            stiffness = 260f
        )
    }

    @Suppress("EXPERIMENTAL_API_USAGE")
    SharedTransitionLayout {
        CompositionLocalProvider(
            LocalSharedTransitionScope provides this
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(FmColors.Background)
            ) {
                NavHost(
                    navController = navController,
                    startDestination = Routes.RECENT,
                    modifier = Modifier
                        .fillMaxSize()
                        .liquidBackdropSource(state = liquidBackdropState, enabled = useRootBlur),
                    enterTransition = {
                        if (reducedMotion) {
                            fadeIn(FmMotion.fadeSpec(90, true))
                        } else {
                            slideInHorizontally(
                                initialOffsetX = { it },
                                animationSpec = FmMotion.Springs.ScreenPushOffset
                            ) + fadeIn(FmMotion.fadeSpec(160, false))
                        }
                    },
                    exitTransition = {
                        if (reducedMotion) {
                            fadeOut(FmMotion.fadeSpec(90, true))
                        } else {
                            slideOutHorizontally(
                                targetOffsetX = { -(it * 0.14f).toInt() },
                                animationSpec = FmMotion.Springs.ScreenPushOffset
                            ) + scaleOut(
                                targetScale = 0.965f,
                                animationSpec = FmMotion.Springs.ScreenPush
                            ) + fadeOut(FmMotion.fadeSpec(180, false))
                        }
                    },
                    popEnterTransition = {
                        if (reducedMotion) {
                            fadeIn(FmMotion.fadeSpec(90, true))
                        } else {
                            slideInHorizontally(
                                initialOffsetX = { -(it * 0.14f).toInt() },
                                animationSpec = popOffsetSpec
                            ) + scaleIn(
                                initialScale = 0.965f,
                                animationSpec = popScaleSpec
                            ) + fadeIn(FmMotion.fadeSpec(220, false))
                        }
                    },
                    popExitTransition = {
                        if (reducedMotion) {
                            fadeOut(FmMotion.fadeSpec(90, true))
                        } else {
                            slideOutHorizontally(
                                targetOffsetX = { it },
                                animationSpec = popOffsetSpec
                            ) + fadeOut(FmMotion.fadeSpec(220, false))
                        }
                    }
                ) {
                    composable(
                        route = Routes.RECENT,
                        enterTransition = {
                            if (reducedMotion) {
                                fadeIn(FmMotion.fadeSpec(90, true))
                            } else if (initialState.destination.route == Routes.BROWSE) {
                                slideInHorizontally(
                                    initialOffsetX = { -it },
                                    animationSpec = tabSlideSpec
                                ) + fadeIn(FmMotion.fadeSpec(120, false))
                            } else {
                                fadeIn(FmMotion.fadeSpec(140, false))
                            }
                        },
                        exitTransition = {
                            if (reducedMotion) {
                                fadeOut(FmMotion.fadeSpec(90, true))
                            } else if (targetState.destination.route == Routes.BROWSE) {
                                slideOutHorizontally(
                                    targetOffsetX = { -it },
                                    animationSpec = tabSlideSpec
                                ) + fadeOut(FmMotion.fadeSpec(120, false))
                            } else {
                                slideOutHorizontally(
                                    targetOffsetX = { -(it * 0.20f).toInt() },
                                    animationSpec = FmMotion.Springs.ScreenPushOffset
                                ) + scaleOut(
                                    targetScale = 0.95f,
                                    animationSpec = FmMotion.Springs.ScreenPush
                                ) + fadeOut(FmMotion.fadeSpec(180, false))
                            }
                        },
                        popEnterTransition = {
                            if (reducedMotion) {
                                fadeIn(FmMotion.fadeSpec(90, true))
                            } else if (initialState.destination.route == Routes.BROWSE) {
                                slideInHorizontally(
                                    initialOffsetX = { -it },
                                    animationSpec = tabSlideSpec
                                ) + fadeIn(FmMotion.fadeSpec(120, false))
                            } else {
                                slideInHorizontally(
                                    initialOffsetX = { -(it * 0.14f).toInt() },
                                    animationSpec = popOffsetSpec
                                ) + scaleIn(
                                    initialScale = 0.965f,
                                    animationSpec = popScaleSpec
                                ) + fadeIn(FmMotion.fadeSpec(220, false))
                            }
                        },
                        popExitTransition = {
                            if (reducedMotion) {
                                fadeOut(FmMotion.fadeSpec(90, true))
                            } else if (targetState.destination.route == Routes.BROWSE) {
                                slideOutHorizontally(
                                    targetOffsetX = { -it },
                                    animationSpec = tabSlideSpec
                                ) + fadeOut(FmMotion.fadeSpec(120, false))
                            } else {
                                slideOutHorizontally(
                                    targetOffsetX = { it },
                                    animationSpec = FmMotion.Springs.ScreenPushOffset
                                ) + fadeOut(FmMotion.fadeSpec(160, false))
                            }
                        }
                    ) {
                        CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
                            val recentGroups by viewModel.recentGroups.collectAsStateWithLifecycle()
                            val recentViewMode by viewModel.recentViewMode.collectAsStateWithLifecycle()
                            val recentGroupBy by viewModel.recentGroupBy.collectAsStateWithLifecycle()
                            val isRecentLoading by viewModel.isRecentLoading.collectAsStateWithLifecycle()
                            val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
                            val hasPermission by viewModel.hasPermission.collectAsStateWithLifecycle()

                            RecentScreen(
                                groups = recentGroups,
                                viewMode = recentViewMode,
                                groupBy = recentGroupBy,
                                isLoading = isRecentLoading,
                                isRefreshing = isRefreshing,
                                hasPermission = hasPermission,
                                selectedPaths = selectedPaths,
                                onRequestPermission = requestStorageAccess,
                                onRefresh = { viewModel.pullRefreshRecent() },
                                onSelectViewMode = { viewModel.setRecentViewMode(it) },
                                onSelectGroupBy = { viewModel.setRecentGroupBy(it) },
                                onOpenFile = { viewModel.openFile(it) },
                                onToggleSelect = { viewModel.toggleSelection(it) },
                                onSelectPaths = { viewModel.selectPaths(it) },
                                onDeselectPaths = { viewModel.deselectPaths(it) },
                                onReplaceSelection = { viewModel.replaceSelection(it) },
                                onClearSelection = { viewModel.clearSelection() },
                                onOpenFolder = { folderPath ->
                                    viewModel.loadFolder(folderPath)
                                    navController.navigate(Routes.MY_PHONE)
                                },
                                onOpenRecentlyDeleted = navigateToRecentlyDeleted,
                                onOpenSettings = navigateToSettings
                            )
                        }
                    }

                    composable(
                        route = Routes.BROWSE,
                        enterTransition = {
                            if (reducedMotion) {
                                fadeIn(FmMotion.fadeSpec(90, true))
                            } else if (initialState.destination.route == Routes.RECENT) {
                                slideInHorizontally(
                                    initialOffsetX = { it },
                                    animationSpec = tabSlideSpec
                                ) + fadeIn(FmMotion.fadeSpec(120, false))
                            } else {
                                fadeIn(FmMotion.fadeSpec(140, false))
                            }
                        },
                        exitTransition = {
                            if (reducedMotion) {
                                fadeOut(FmMotion.fadeSpec(90, true))
                            } else if (targetState.destination.route == Routes.RECENT) {
                                slideOutHorizontally(
                                    targetOffsetX = { it },
                                    animationSpec = tabSlideSpec
                                ) + fadeOut(FmMotion.fadeSpec(120, false))
                            } else {
                                slideOutHorizontally(
                                    targetOffsetX = { -(it * 0.20f).toInt() },
                                    animationSpec = FmMotion.Springs.ScreenPushOffset
                                ) + scaleOut(
                                    targetScale = 0.95f,
                                    animationSpec = FmMotion.Springs.ScreenPush
                                ) + fadeOut(FmMotion.fadeSpec(180, false))
                            }
                        },
                        popEnterTransition = {
                            if (reducedMotion) {
                                fadeIn(FmMotion.fadeSpec(90, true))
                            } else if (initialState.destination.route == Routes.RECENT) {
                                slideInHorizontally(
                                    initialOffsetX = { it },
                                    animationSpec = tabSlideSpec
                                ) + fadeIn(FmMotion.fadeSpec(120, false))
                            } else {
                                slideInHorizontally(
                                    initialOffsetX = { -(it * 0.14f).toInt() },
                                    animationSpec = popOffsetSpec
                                ) + scaleIn(
                                    initialScale = 0.965f,
                                    animationSpec = popScaleSpec
                                ) + fadeIn(FmMotion.fadeSpec(220, false))
                            }
                        },
                        popExitTransition = {
                            if (reducedMotion) {
                                fadeOut(FmMotion.fadeSpec(90, true))
                            } else if (targetState.destination.route == Routes.RECENT) {
                                slideOutHorizontally(
                                    targetOffsetX = { it },
                                    animationSpec = tabSlideSpec
                                ) + fadeOut(FmMotion.fadeSpec(120, false))
                            } else {
                                slideOutHorizontally(
                                    targetOffsetX = { it },
                                    animationSpec = FmMotion.Springs.ScreenPushOffset
                                ) + fadeOut(FmMotion.fadeSpec(160, false))
                            }
                        }
                    ) {
                        CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
                val sources by viewModel.sources.collectAsStateWithLifecycle()
                val externalSources by viewModel.externalSources.collectAsStateWithLifecycle()
                val googleDriveAccounts by viewModel.googleDriveAccounts.collectAsStateWithLifecycle()
                val savedMounts by viewModel.savedMounts.collectAsStateWithLifecycle()
                val shizukuStatus by viewModel.shizukuStatus.collectAsStateWithLifecycle()
                val shizukuUid by viewModel.shizukuUid.collectAsStateWithLifecycle()
                val shizukuAppDirs by viewModel.shizukuAppDirs.collectAsStateWithLifecycle()
                BrowseScreen(
                    sources = sources,
                    externalSources = externalSources,
                    googleDriveAccounts = googleDriveAccounts,
                    savedMounts = savedMounts,
                    shizukuStatus = shizukuStatus,
                    shizukuUid = shizukuUid,
                    shizukuAppDirs = shizukuAppDirs,
                    onOpenCategory = { category ->
                        viewModel.loadCategory(category)
                        navController.navigate("category/${category.name}")
                    },
                    onOpenDownloads = {
                        viewModel.loadDownloads()
                        navController.navigate(Routes.DOWNLOADS)
                    },
                    onOpenFavorites = {
                        viewModel.loadFavorites()
                        navController.navigate(Routes.FAVORITES)
                    },
                    onOpenMyPhone = {
                        viewModel.loadFolder(viewModel.rootStoragePath)
                        navController.navigate(Routes.MY_PHONE)
                    },
                    onOpenDiskUsage = {
                        navController.navigate(Routes.DISK_USAGE)
                    },
                    onOpenDuplicateFinder = {
                        navController.navigate(Routes.DUPLICATE_FINDER)
                    },
                    onOpenFolderSync = {
                        navController.navigate("folder_sync/${Uri.encode("")}")
                    },
                    onOpenSource = { source ->
                        viewModel.loadSource(source.id)
                        navController.navigate("source/${source.id}/${Uri.encode(source.displayName)}")
                    },
                    onOpenExternalSource = { ext ->
                        when {
                            ext.connectedTreeUri != null -> {
                                navController.navigate(
                                    "saf_browser/${Uri.encode(ext.connectedTreeUri)}/${Uri.encode(ext.displayName)}"
                                )
                            }
                            ext.isGoogleDrive -> {
                                openExternalDocumentLauncher.launch(arrayOf("*/*"))
                            }
                            else -> {
                                pendingSafProvider = ext
                                val hint = com.meatproxy.filemanager.data.SafRepository.buildInitialUriHint(ext.authority)
                                openSafTreeLauncher.launch(hint)
                            }
                        }
                    },
                    onAddExternalFolder = {
                        pendingSafProvider = null
                        openSafTreeLauncher.launch(null)
                    },
                    onOpenGoogleDriveAccount = { account ->
                        navController.navigate("google_drive/${Uri.encode(account.email)}")
                    },
                    onAddGoogleDriveAccount = {
                        showConnectDriveSheet = true
                    },
                    onOpenMount = { mount ->
                        navController.navigate("mount_browser/${Uri.encode(mount.id)}")
                    },
                    onAddMount = { showAddMountSheet = true },
                    onOpenGitHub = { navController.navigate(Routes.GITHUB_HUB) },
                    onRequestShizuku = { viewModel.requestShizukuPermission() },
                    onOpenShizukuDir = { dir ->
                        navController.navigate(
                            "shizuku_browser/${Uri.encode(dir.path)}/${Uri.encode(dir.title)}"
                        )
                    },
                    onOpenRecentlyDeleted = navigateToRecentlyDeleted,
                    onOpenSettings = navigateToSettings
                )
                        }
            }

            composable(
                route = Routes.SEARCH,
                enterTransition = {
                    if (reducedMotion) {
                        fadeIn(FmMotion.fadeSpec(90, true))
                    } else {
                        scaleIn(
                            initialScale = 0.94f,
                            animationSpec = FmMotion.Springs.ContainerMorph
                        ) + fadeIn(FmMotion.fadeSpec(160, false))
                    }
                },
                exitTransition = {
                    if (reducedMotion) {
                        fadeOut(FmMotion.fadeSpec(90, true))
                    } else {
                        scaleOut(
                            targetScale = 0.95f,
                            animationSpec = FmMotion.Springs.SnappyControl
                        ) + fadeOut(FmMotion.fadeSpec(140, false))
                    }
                },
                popEnterTransition = { fadeIn(FmMotion.fadeSpec(150, reducedMotion)) },
                popExitTransition = {
                    if (reducedMotion) {
                        fadeOut(FmMotion.fadeSpec(90, true))
                    } else {
                        scaleOut(
                            targetScale = 0.94f,
                            animationSpec = FmMotion.Springs.SnappyControl
                        ) + fadeOut(FmMotion.fadeSpec(140, false))
                    }
                }
            ) {
                CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
                    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
                    val searchCategory by viewModel.searchCategory.collectAsStateWithLifecycle()
                    val searchSource by viewModel.searchSource.collectAsStateWithLifecycle()
                    val searchFoldersOnly by viewModel.searchFoldersOnly.collectAsStateWithLifecycle()
                    val searchInsideFiles by viewModel.searchInsideFiles.collectAsStateWithLifecycle()
                    val searchUseRegex by viewModel.searchUseRegex.collectAsStateWithLifecycle()
                    val searchRegexError by viewModel.searchRegexError.collectAsStateWithLifecycle()
                    val sources by viewModel.sources.collectAsStateWithLifecycle()
                    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
                    val contentSearchResults by viewModel.contentSearchResults.collectAsStateWithLifecycle()
                    val isSearching by viewModel.isSearching.collectAsStateWithLifecycle()

                    SearchScreen(
                        query = searchQuery,
                        selectedCategory = searchCategory,
                        selectedSource = searchSource,
                        foldersOnly = searchFoldersOnly,
                        insideFiles = searchInsideFiles,
                        useRegex = searchUseRegex,
                        regexError = searchRegexError,
                        sources = sources,
                        results = searchResults,
                        contentResults = contentSearchResults,
                        isSearching = isSearching,
                        selectedPaths = selectedPaths,
                        onQueryChange = { viewModel.updateSearchQuery(it) },
                        onToggleInsideFiles = { viewModel.setSearchInsideFiles(it) },
                        onToggleRegex = { viewModel.setSearchUseRegex(it) },
                        onSelectCategory = { viewModel.selectSearchCategory(it) },
                        onSelectFoldersOnly = { viewModel.selectSearchFoldersOnly() },
                        onSelectSource = { viewModel.selectSearchSource(it) },
                        onClearFilter = { viewModel.clearSearch() },
                        onOpenFile = { item ->
                            if (item.isDirectory) {
                                viewModel.loadFolder(item.path)
                                navController.navigate(Routes.MY_PHONE)
                            } else {
                                viewModel.openFile(item)
                            }
                        },
                        onOpenContentMatch = { match ->
                            if (match.isPdf) {
                                val item = (context.applicationContext as FileManagerApp)
                                    .storageRepository.toFileItem(File(match.filePath))
                                viewModel.openFile(item)
                            } else {
                                navController.navigate("code_hex_viewer/${Uri.encode(match.filePath)}/${match.lineNumber}")
                            }
                        },
                        onToggleSelect = { viewModel.toggleSelection(it) },
                        onBack = {
                            viewModel.clearSearch()
                            navController.popBackStack()
                        }
                    )
                }
            }

            composable(
                route = Routes.CATEGORY,
                arguments = listOf(navArgument("category") { type = NavType.StringType })
            ) { entry ->
                CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
                val categoryName = entry.arguments?.getString("category") ?: FileCategory.DOCS.name
                val category = runCatching { FileCategory.valueOf(categoryName) }.getOrDefault(FileCategory.DOCS)
                val categoryFiles by viewModel.categoryFiles.collectAsStateWithLifecycle()
                val isCategoryLoading by viewModel.isCategoryLoading.collectAsStateWithLifecycle()
                val sortConfig by viewModel.sortConfig.collectAsStateWithLifecycle()
                val docFilter by viewModel.docFilter.collectAsStateWithLifecycle()
                val musicFilter by viewModel.musicFilter.collectAsStateWithLifecycle()
                val archiveFilter by viewModel.archiveFilter.collectAsStateWithLifecycle()

                CategoryAndCollectionScreen(
                    mode = category.toCollectionMode(),
                    files = categoryFiles,
                    isLoading = isCategoryLoading,
                    sortConfig = sortConfig,
                    docFilter = docFilter,
                    musicFilter = musicFilter,
                    archiveFilter = archiveFilter,
                    selectedPaths = selectedPaths,
                    onSelectDocFilter = { viewModel.setDocFilter(it) },
                    onSelectMusicFilter = { viewModel.setMusicFilter(it) },
                    onSelectArchiveFilter = { viewModel.setArchiveFilter(it) },
                    onSelectViewMode = { viewModel.setCategoryViewMode(it) },
                    onSelectSortBy = { viewModel.setCategorySortBy(it) },
                    onSelectSortOrder = { viewModel.setCategorySortOrder(it) },
                    onOpenFile = { viewModel.openFile(it) },
                    onToggleSelect = { viewModel.toggleSelection(it) },
                    onSelectPaths = { viewModel.selectPaths(it) },
                    onDeselectPaths = { viewModel.deselectPaths(it) },
                    onReplaceSelection = { viewModel.replaceSelection(it) },
                    onClearSelection = { viewModel.clearSelection() },
                    onBack = { navController.popBackStack() },
                    onOpenRecentlyDeleted = navigateToRecentlyDeleted,
                    onOpenSettings = navigateToSettings
                )
                }
            }

            composable(route = Routes.DOWNLOADS) {
                CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
                val categoryFiles by viewModel.categoryFiles.collectAsStateWithLifecycle()
                val isCategoryLoading by viewModel.isCategoryLoading.collectAsStateWithLifecycle()
                val sortConfig by viewModel.sortConfig.collectAsStateWithLifecycle()
                val docFilter by viewModel.docFilter.collectAsStateWithLifecycle()
                val musicFilter by viewModel.musicFilter.collectAsStateWithLifecycle()
                val archiveFilter by viewModel.archiveFilter.collectAsStateWithLifecycle()

                CategoryAndCollectionScreen(
                    mode = CollectionMode.DOWNLOADS,
                    files = categoryFiles,
                    isLoading = isCategoryLoading,
                    sortConfig = sortConfig,
                    docFilter = docFilter,
                    musicFilter = musicFilter,
                    archiveFilter = archiveFilter,
                    selectedPaths = selectedPaths,
                    onSelectDocFilter = {},
                    onSelectMusicFilter = {},
                    onSelectArchiveFilter = {},
                    onSelectViewMode = { viewModel.setCategoryViewMode(it) },
                    onSelectSortBy = { viewModel.setCategorySortBy(it) },
                    onSelectSortOrder = { viewModel.setCategorySortOrder(it) },
                    onOpenFile = { viewModel.openFile(it) },
                    onToggleSelect = { viewModel.toggleSelection(it) },
                    onSelectPaths = { viewModel.selectPaths(it) },
                    onDeselectPaths = { viewModel.deselectPaths(it) },
                    onReplaceSelection = { viewModel.replaceSelection(it) },
                    onClearSelection = { viewModel.clearSelection() },
                    onBack = { navController.popBackStack() },
                    onOpenRecentlyDeleted = navigateToRecentlyDeleted,
                    onOpenSettings = navigateToSettings
                )
                }
            }

            composable(route = Routes.FAVORITES) {
                CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
                val categoryFiles by viewModel.categoryFiles.collectAsStateWithLifecycle()
                val isCategoryLoading by viewModel.isCategoryLoading.collectAsStateWithLifecycle()
                val sortConfig by viewModel.sortConfig.collectAsStateWithLifecycle()
                val docFilter by viewModel.docFilter.collectAsStateWithLifecycle()
                val musicFilter by viewModel.musicFilter.collectAsStateWithLifecycle()
                val archiveFilter by viewModel.archiveFilter.collectAsStateWithLifecycle()

                CategoryAndCollectionScreen(
                    mode = CollectionMode.FAVORITES,
                    files = categoryFiles,
                    isLoading = isCategoryLoading,
                    sortConfig = sortConfig,
                    docFilter = docFilter,
                    musicFilter = musicFilter,
                    archiveFilter = archiveFilter,
                    selectedPaths = selectedPaths,
                    onSelectDocFilter = {},
                    onSelectMusicFilter = {},
                    onSelectArchiveFilter = {},
                    onSelectViewMode = { viewModel.setCategoryViewMode(it) },
                    onSelectSortBy = { viewModel.setCategorySortBy(it) },
                    onSelectSortOrder = { viewModel.setCategorySortOrder(it) },
                    onOpenFile = { viewModel.openFile(it) },
                    onToggleSelect = { viewModel.toggleSelection(it) },
                    onSelectPaths = { viewModel.selectPaths(it) },
                    onDeselectPaths = { viewModel.deselectPaths(it) },
                    onReplaceSelection = { viewModel.replaceSelection(it) },
                    onClearSelection = { viewModel.clearSelection() },
                    onBack = { navController.popBackStack() },
                    onOpenRecentlyDeleted = navigateToRecentlyDeleted,
                    onOpenSettings = navigateToSettings
                )
                }
            }

            composable(route = Routes.MY_PHONE) {
                CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
                val currentFolderPath by viewModel.currentFolderPath.collectAsStateWithLifecycle()
                val folderItems by viewModel.folderItems.collectAsStateWithLifecycle()
                val isFolderLoading by viewModel.isFolderLoading.collectAsStateWithLifecycle()
                val sortConfig by viewModel.sortConfig.collectAsStateWithLifecycle()
                val clipboard by viewModel.clipboard.collectAsStateWithLifecycle()

                MyPhoneScreen(
                    rootPath = viewModel.rootStoragePath,
                    currentPath = currentFolderPath,
                    items = folderItems,
                    isLoading = isFolderLoading,
                    sortConfig = sortConfig,
                    selectedPaths = selectedPaths,
                    clipboard = clipboard,
                    onSelectSortBy = { viewModel.setCategorySortBy(it) },
                    onSelectSortOrder = { viewModel.setCategorySortOrder(it) },
                    onNavigateToFolder = { viewModel.loadFolder(it) },
                    onNavigateUp = { viewModel.navigateUpFolder() },
                    onOpenFile = { viewModel.openFile(it) },
                    onToggleSelect = { viewModel.toggleSelection(it) },
                    onSelectPaths = { viewModel.selectPaths(it) },
                    onReplaceSelection = { viewModel.replaceSelection(it) },
                    onClearSelection = { viewModel.clearSelection() },
                    onCreateFolder = { viewModel.createFolder(it) },
                    onPasteClipboard = { viewModel.pasteClipboardHere() },
                    onCancelClipboard = { viewModel.cancelClipboard() },
                    onExit = { navController.popBackStack() },
                    onOpenRecentlyDeleted = navigateToRecentlyDeleted,
                    onOpenSettings = navigateToSettings
                )
                }
            }

            composable(
                route = Routes.SOURCE,
                arguments = listOf(
                    navArgument("sourceId") { type = NavType.StringType },
                    navArgument("sourceTitle") { type = NavType.StringType }
                )
            ) { entry ->
                CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
                val title = Uri.decode(entry.arguments?.getString("sourceTitle") ?: "Source")
                val categoryFiles by viewModel.categoryFiles.collectAsStateWithLifecycle()
                val isCategoryLoading by viewModel.isCategoryLoading.collectAsStateWithLifecycle()

                SourceScreen(
                    sourceTitle = title,
                    files = categoryFiles,
                    isLoading = isCategoryLoading,
                    selectedPaths = selectedPaths,
                    onOpenFile = { viewModel.openFile(it) },
                    onToggleSelect = { viewModel.toggleSelection(it) },
                    onSelectPaths = { viewModel.selectPaths(it) },
                    onDeselectPaths = { viewModel.deselectPaths(it) },
                    onReplaceSelection = { viewModel.replaceSelection(it) },
                    onClearSelection = { viewModel.clearSelection() },
                    onBack = { navController.popBackStack() },
                    onOpenRecentlyDeleted = navigateToRecentlyDeleted,
                    onOpenSettings = navigateToSettings
                )
                }
            }

            composable(route = Routes.SETTINGS) {
                val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
                val visualStyle by viewModel.visualStyle.collectAsStateWithLifecycle()
                val performanceMode by viewModel.performanceMode.collectAsStateWithLifecycle()
                val displaySettings by viewModel.displaySettings.collectAsStateWithLifecycle()
                val savedMounts by viewModel.savedMounts.collectAsStateWithLifecycle()
                val googleDriveAccounts by viewModel.googleDriveAccounts.collectAsStateWithLifecycle()
                val shizukuStatus by viewModel.shizukuStatus.collectAsStateWithLifecycle()
                val shizukuUid by viewModel.shizukuUid.collectAsStateWithLifecycle()
                SettingsScreen(
                    themeMode = themeMode,
                    visualStyle = visualStyle,
                    performanceMode = performanceMode,
                    settings = displaySettings,
                    connectedMountsCount = savedMounts.size + googleDriveAccounts.size,
                    shizukuStatus = shizukuStatus,
                    shizukuUid = shizukuUid,
                    onThemeModeChange = { viewModel.setThemeMode(it) },
                    onVisualStyleChange = { viewModel.setVisualStyle(it) },
                    onPerformanceModeChange = { viewModel.setPerformanceMode(it) },
                    onHideSystemAndAppFilesChange = { viewModel.setHideSystemAndAppFiles(it) },
                    onHideAlbumsAndScreenshotsChange = { viewModel.setHideAlbumsAndScreenshots(it) },
                    onShowHiddenFilesChange = { viewModel.setShowHiddenFiles(it) },
                    onAddMount = { showAddMountSheet = true },
                    onAddAppFolder = {
                        pendingSafProvider = null
                        openSafTreeLauncher.launch(null)
                    },
                    onRequestShizuku = { viewModel.requestShizukuPermission() },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(route = Routes.RECENTLY_DELETED) {
                val deletedItems by viewModel.deletedItems.collectAsStateWithLifecycle()
                val isTrashLoading by viewModel.isTrashLoading.collectAsStateWithLifecycle()
                RecentlyDeletedScreen(
                    items = deletedItems,
                    isLoading = isTrashLoading,
                    onRestore = { viewModel.restoreDeletedItems(it) },
                    onDeletePermanently = { viewModel.permanentlyDeleteItems(it) },
                    onEmptyAll = { viewModel.emptyTrash() },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(route = Routes.DISK_USAGE) {
                com.meatproxy.filemanager.ui.screens.DiskUsageScreen(
                    rootPath = viewModel.rootStoragePath,
                    onOpenFolderInBrowser = { path ->
                        viewModel.loadFolder(path)
                        navController.navigate(Routes.MY_PHONE)
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(route = Routes.DUPLICATE_FINDER) {
                com.meatproxy.filemanager.ui.screens.DuplicateFinderScreen(
                    rootPath = viewModel.rootStoragePath,
                    onDeletePathsToTrash = { paths, onDone ->
                        viewModel.deletePathsToTrash(paths, onDone)
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = Routes.HASH_METADATA,
                arguments = listOf(navArgument("path") { type = NavType.StringType })
            ) { entry ->
                val decodedPath = Uri.decode(entry.arguments?.getString("path") ?: "")
                com.meatproxy.filemanager.ui.screens.HashAndMetadataScreen(
                    filePath = decodedPath,
                    onNotify = { viewModel.notifyMessage(it) },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = Routes.CODE_HEX_VIEWER,
                arguments = listOf(
                    navArgument("path") { type = NavType.StringType },
                    navArgument("line") { type = NavType.IntType }
                )
            ) { entry ->
                val decodedPath = Uri.decode(entry.arguments?.getString("path") ?: "")
                val initialLine = entry.arguments?.getInt("line") ?: 0
                com.meatproxy.filemanager.ui.screens.CodeHexViewerScreen(
                    filePath = decodedPath,
                    initialLine = initialLine,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = Routes.SAF_BROWSER,
                arguments = listOf(
                    navArgument("treeUri") { type = NavType.StringType },
                    navArgument("title") { type = NavType.StringType }
                )
            ) { entry ->
                val treeUri = Uri.decode(entry.arguments?.getString("treeUri") ?: "")
                val title = Uri.decode(entry.arguments?.getString("title") ?: "Folder")
                com.meatproxy.filemanager.ui.screens.SafBrowserScreen(
                    treeUriString = treeUri,
                    rootTitle = title,
                    onDisconnectTree = { viewModel.disconnectSafTree(it) },
                    onNotify = { viewModel.notifyMessage(it) },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = Routes.GOOGLE_DRIVE,
                arguments = listOf(navArgument("email") { type = NavType.StringType })
            ) { entry ->
                val email = Uri.decode(entry.arguments?.getString("email") ?: "")
                com.meatproxy.filemanager.ui.screens.GoogleDriveBrowserScreen(
                    accountEmail = email,
                    onDisconnectAccount = { viewModel.disconnectGoogleDrive(it) },
                    onNotify = { viewModel.notifyMessage(it) },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = Routes.SHIZUKU_BROWSER,
                arguments = listOf(
                    navArgument("path") { type = NavType.StringType },
                    navArgument("title") { type = NavType.StringType }
                )
            ) { entry ->
                val path = Uri.decode(entry.arguments?.getString("path") ?: "/storage/emulated/0/Android/data")
                val title = Uri.decode(entry.arguments?.getString("title") ?: "Shizuku")
                com.meatproxy.filemanager.ui.screens.ShizukuBrowserScreen(
                    rootPath = path,
                    rootTitle = title,
                    onNotify = { viewModel.notifyMessage(it) },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = Routes.MOUNT_BROWSER,
                arguments = listOf(navArgument("mountId") { type = NavType.StringType })
            ) { entry ->
                val mountId = Uri.decode(entry.arguments?.getString("mountId") ?: "")
                val savedMounts by viewModel.savedMounts.collectAsStateWithLifecycle()
                val cfg = savedMounts.firstOrNull { it.id == mountId }
                if (cfg != null) {
                    com.meatproxy.filemanager.ui.screens.UnifiedMountBrowserScreen(
                        config = cfg,
                        onSyncFolder = { _, _ ->
                            navController.navigate("folder_sync/${Uri.encode("")}")
                        },
                        onDeleteMount = { viewModel.removeMount(it) },
                        onNotify = { viewModel.notifyMessage(it) },
                        onBack = { navController.popBackStack() }
                    )
                }
            }

            composable(
                route = Routes.FOLDER_SYNC,
                arguments = listOf(navArgument("initialLeftPath") { type = NavType.StringType })
            ) { entry ->
                val initialLeft = Uri.decode(entry.arguments?.getString("initialLeftPath") ?: "")
                val savedMounts by viewModel.savedMounts.collectAsStateWithLifecycle()
                com.meatproxy.filemanager.ui.screens.FolderSyncScreen(
                    rootStoragePath = viewModel.rootStoragePath,
                    initialLeftPath = initialLeft.ifBlank { null },
                    savedMounts = savedMounts,
                    onNotify = { viewModel.notifyMessage(it) },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(route = Routes.GITHUB_HUB) {
                com.meatproxy.filemanager.ui.screens.GitHubScreen(
                    onOpenRepo = { owner, repo, branch ->
                        navController.navigate(
                            "github_repo/${Uri.encode(owner)}/${Uri.encode(repo)}/${Uri.encode(branch)}"
                        )
                    },
                    onNotify = { viewModel.notifyMessage(it) },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = Routes.GITHUB_REPO,
                arguments = listOf(
                    navArgument("owner") { type = NavType.StringType },
                    navArgument("repo") { type = NavType.StringType },
                    navArgument("branch") { type = NavType.StringType }
                )
            ) { entry ->
                val owner = Uri.decode(entry.arguments?.getString("owner") ?: "")
                val repo = Uri.decode(entry.arguments?.getString("repo") ?: "")
                val branch = Uri.decode(entry.arguments?.getString("branch") ?: "main")
                com.meatproxy.filemanager.ui.screens.GitHubRepoBrowserScreen(
                    owner = owner,
                    repo = repo,
                    defaultBranch = branch,
                    onOpenCodeViewer = { localPath ->
                        navController.navigate("code_hex_viewer/${Uri.encode(localPath)}/0")
                    },
                    onNotify = { viewModel.notifyMessage(it) },
                    onBack = { navController.popBackStack() }
                )
            }
        }

        val showSelectionOverlay = selectedPaths.isNotEmpty() && currentRoute != Routes.RECENTLY_DELETED
        // Only direct siblings of NavHost receive liquidBackdropState so backdrop sampling
        // is guaranteed never to be recursive.
        CompositionLocalProvider(
            com.meatproxy.filemanager.ui.components.LocalLiquidBackdrop provides if (useRootBlur) liquidBackdropState else null
        ) {
            FloatingBottomNavigation(
                visible = showBottomBar,
                selectedTab = activeMainTab,
                onSelectTab = { tab ->
                    val target = if (tab == MainTab.RECENT) Routes.RECENT else Routes.BROWSE
                    if (currentRoute != target) {
                        navController.navigate(target) {
                            popUpTo(Routes.RECENT) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                },
                onSearchClick = {
                    viewModel.clearSearch()
                    navController.navigate(Routes.SEARCH)
                },
                modifier = Modifier.align(Alignment.BottomCenter)
            )

            FloatingSelectionOverlay(
                visible = showSelectionOverlay,
                selectedItems = selectedItems,
                allFavorites = allSelectedAreFavorites,
                onShare = { viewModel.shareSelectedFiles() },
                onCopy = { viewModel.startClipboard(ClipboardAction.COPY) },
                onCopyToClipboard = { viewModel.copySelectedToClipboard() },
                onMove = { viewModel.startClipboard(ClipboardAction.MOVE) },
                onDelete = { showDeleteConfirmDialog = true },
                onToggleFavorite = { viewModel.toggleSelectedFavorites() },
                onRename = { showRenameDialog = true },
                onBatchRename = {
                    val files = selectedItems.map { File(it.path) }
                    viewModel.clearSelection()
                    batchRenameFiles = files
                },
                onConvertCompress = { single ->
                    viewModel.clearSelection()
                    convertItem = single
                },
                onExtractArchive = { single ->
                    viewModel.clearSelection()
                    extractArchiveFile = File(single.path)
                },
                onCreateArchive = {
                    val files = selectedItems.map { File(it.path) }
                    viewModel.clearSelection()
                    createArchiveFiles = files
                },
                onHashMetadata = { single ->
                    viewModel.clearSelection()
                    navController.navigate("hash_metadata/${Uri.encode(single.path)}")
                },
                onCodeHexViewer = { single ->
                    viewModel.clearSelection()
                    navController.navigate("code_hex_viewer/${Uri.encode(single.path)}/0")
                },
                onCompareSyncFolder = { folder ->
                    viewModel.clearSelection()
                    navController.navigate("folder_sync/${Uri.encode(folder.path)}")
                },
                onDetails = { single ->
                    detailsItem = single
                },
                onClearSelection = { viewModel.clearSelection() },
                modifier = Modifier.fillMaxSize()
            )
        }

        if (showAddMountSheet) {
            com.meatproxy.filemanager.ui.screens.AddMountSheet(
                onDismiss = { showAddMountSheet = false },
                onAddGoogleDrive = {
                    showAddMountSheet = false
                    showConnectDriveSheet = true
                },
                onMountSaved = { cfg ->
                    showAddMountSheet = false
                    viewModel.saveMount(cfg)
                    navController.navigate("mount_browser/${Uri.encode(cfg.id)}")
                }
            )
        }

        if (showConnectDriveSheet) {
            val driveAccounts by viewModel.googleDriveAccounts.collectAsStateWithLifecycle()
            com.meatproxy.filemanager.ui.screens.ConnectGoogleDriveSheet(
                connectedAccounts = driveAccounts,
                onStartSignIn = { clientId ->
                    val launched = com.meatproxy.filemanager.data.drive.GoogleDriveAuthManager
                        .startSignIn(context, clientId)
                    if (!launched) {
                        viewModel.notifyMessage("Could not launch Chrome Custom Tab for Google sign-in")
                    }
                },
                onDisconnectAccount = { email -> viewModel.disconnectGoogleDrive(email) },
                onNotify = { viewModel.notifyMessage(it) },
                onDismiss = { showConnectDriveSheet = false }
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (showBottomBar || showSelectionOverlay) 96.dp else 20.dp)
        )
            }
        }
    }

    if (showRenameDialog && selectedPaths.size == 1) {
        val currentName = File(selectedPaths.first()).name
        TextInputModalDialog(
            title = "Rename",
            initialText = currentName,
            confirmLabel = "OK",
            onDismiss = { showRenameDialog = false },
            onConfirm = { newName ->
                showRenameDialog = false
                viewModel.renameSelected(newName)
            }
        )
    }

    if (showDeleteConfirmDialog) {
        ConfirmActionDialog(
            title = "Move to Recently deleted?",
            message = "${selectedPaths.size} item(s) will be kept in Recently deleted items for 30 days.",
            confirmLabel = "Delete",
            destructive = true,
            onDismiss = { showDeleteConfirmDialog = false },
            onConfirm = {
                showDeleteConfirmDialog = false
                viewModel.deleteSelectedToTrash()
            }
        )
    }

    convertItem?.let { item ->
        com.meatproxy.filemanager.ui.screens.ConvertCompressSheet(
            item = item,
            onDismiss = { convertItem = null },
            onCompleted = { _ ->
                viewModel.refreshAfterFileMutation()
            },
            onOpenOutputFile = { outFile ->
                val outItem = (context.applicationContext as FileManagerApp)
                    .storageRepository.toFileItem(outFile)
                viewModel.openFile(outItem)
            }
        )
    }

    if (batchRenameFiles.isNotEmpty()) {
        com.meatproxy.filemanager.ui.screens.BatchRenameSheet(
            files = batchRenameFiles,
            onDismiss = { batchRenameFiles = emptyList() },
            onRenamed = { count ->
                batchRenameFiles = emptyList()
                viewModel.refreshAfterFileMutation()
                viewModel.notifyMessage("Renamed $count file(s)")
            }
        )
    }

    if (createArchiveFiles.isNotEmpty()) {
        val outDir = createArchiveFiles.first().parentFile ?: File(viewModel.rootStoragePath)
        com.meatproxy.filemanager.ui.screens.CreateArchiveSheet(
            sources = createArchiveFiles,
            outputDir = outDir,
            onDismiss = { createArchiveFiles = emptyList() },
            onCreated = { outFile ->
                createArchiveFiles = emptyList()
                viewModel.refreshAfterFileMutation()
                viewModel.notifyMessage("Created ${outFile.name}")
            }
        )
    }

    extractArchiveFile?.let { archive ->
        com.meatproxy.filemanager.ui.screens.ExtractArchiveSheet(
            archiveFile = archive,
            onDismiss = { extractArchiveFile = null },
            onExtracted = { destDir ->
                extractArchiveFile = null
                viewModel.refreshAfterFileMutation()
                viewModel.notifyMessage("Extracted to ${destDir.name}/")
            }
        )
    }

    detailsItem?.let { item ->
        FileDetailsDialog(
            item = item,
            onDismiss = { detailsItem = null }
        )
    }
}
