package com.microide.app

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.microide.app.auth.AccountScreen
import com.microide.app.designsystem.DockDestination
import com.microide.app.designsystem.MicroIdeTheme
import com.microide.app.designsystem.ObsidianFloatingDock
import com.microide.app.designsystem.ObsidianIcons
import com.microide.app.designsystem.ThemeMode
import com.microide.app.di.AppGraph
import com.microide.app.di.LocalAppGraph
import com.microide.app.home.HomeScreen
import com.microide.app.hub.HubScreen
import com.microide.app.navigation.Navigator
import com.microide.app.navigation.Route
import com.microide.app.onboarding.LanguagePickerDialog
import com.microide.app.onboarding.LanguageSelectionScreen
import com.microide.app.onboarding.OnboardingScreen
import com.microide.app.projects.ProjectsScreen
import com.microide.app.update.ForceUpdateOverlay
import com.microide.app.update.OptionalUpdateBanner
import com.microide.core.common.i18n.AppLanguage
import com.microide.core.common.i18n.Strings
import com.microide.core.common.time.EpochClock
import com.microide.feature.build.api.BuildLockedDependency
import com.microide.feature.build.ui.BuildScreen
import com.microide.feature.catalog.BoardBrowserScreen
import com.microide.feature.catalog.library.LibraryManagerScreen
import com.microide.feature.editor.engine.platformEditorEngines
import com.microide.feature.editor.integration.ProjectEditorScreen
import com.microide.feature.editor.lab.EditorLabScreen
import com.microide.feature.files.FileExplorerScreen
import com.microide.feature.files.FileNode
import com.microide.feature.files.FilePath
import com.microide.feature.files.FileResult
import com.microide.feature.project.ProjectTemplates
import com.microide.feature.sync.SyncState
import com.microide.feature.sync.update.UpdateRequirement
import com.microide.feature.usb.lab.UsbLabScreen
import com.microide.feature.usb.monitor.SerialMonitorScreen

/**
 * Root composable shared by Android and iOS (MI-012).
 * Renders the Obsidian Studio shell with persistent Dark/Light theme, live UZ/RU/EN localization,
 * User Profile, live backend Auth/Build/Sync wiring, and a floating bottom dock.
 */
@Composable
fun App(
    graph: AppGraph = remember { AppGraph() },
    onDarkThemeChanged: (Boolean) -> Unit = {},
    onRequestAppUpdate: (String) -> Unit = {},
) {
    val navigator = graph.navigator
    val systemDark = isSystemInDarkTheme()
    val language by graph.language.collectAsState()
    var showLanguagePicker by remember(graph) { mutableStateOf(!graph.isLanguageSelected()) }
    var showOnboarding by remember(graph) { mutableStateOf(!graph.isOnboardingCompleted()) }
    var updateRequirement by remember(graph) { mutableStateOf<UpdateRequirement>(UpdateRequirement.UpToDate) }
    var optionalUpdateDismissed by remember(graph) { mutableStateOf(false) }

    // Check server-side minimum/latest Android version policy on startup (fails open when offline).
    LaunchedEffect(graph) {
        graph.updateChecker?.let { checker ->
            updateRequirement = checker.check(graph.appVersionCode)
        }
    }

    // Keep Home, USB Devices, Serial Monitor, and Build/Flash synced to one live USB device stream.
    LaunchedEffect(graph, graph.usbDeviceSource) {
        graph.usbDeviceSource?.devices?.collect { list ->
            graph.updateAttachedUsbDevices(list)
        }
    }
    var themeMode by remember(graph) { mutableStateOf(graph.readThemeMode()) }
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    LaunchedEffect(dark, showLanguagePicker, showOnboarding) {
        onDarkThemeChanged(if (showLanguagePicker || showOnboarding) true else dark)
    }

    fun updateTheme(next: ThemeMode) {
        themeMode = next
        graph.saveThemeMode(next)
    }

    val launchStage = when {
        showLanguagePicker -> 0
        showOnboarding -> 1
        else -> 2
    }

    MicroIdeTheme(darkTheme = dark) {
        CompositionLocalProvider(
            LocalAppGraph provides graph,
            LocalLayoutDirection provides if (language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
        ) {
            Box(Modifier.fillMaxSize()) {
                val forced = updateRequirement as? UpdateRequirement.ForceUpdateRequired
                if (forced != null) {
                    ForceUpdateOverlay(
                        requirement = forced,
                        language = language,
                        onUpdateClick = onRequestAppUpdate,
                    )
                } else {
                    Crossfade(
                        targetState = launchStage,
                        animationSpec = tween(durationMillis = 320),
                        label = "launchStage",
                    ) { stage ->
                        when (stage) {
                            0 -> LanguageSelectionScreen(
                                selected = language,
                                onSelect = { graph.saveLanguage(it) },
                        onContinue = {
                            graph.saveLanguage(language)
                            graph.markLanguageSelected()
                            showLanguagePicker = false
                        },
                    )
                            1 -> OnboardingScreen(
                                onFinished = {
                                    graph.markOnboardingCompleted()
                                    showOnboarding = false
                                },
                            )
                            else -> ObsidianShell(
                                navigator = navigator,
                                graph = graph,
                                dark = dark,
                                themeMode = themeMode,
                                onSelectThemeMode = ::updateTheme,
                                onToggleTheme = { updateTheme(if (dark) ThemeMode.LIGHT else ThemeMode.DARK) },
                            )
                        }
                    }
                    val optional = updateRequirement as? UpdateRequirement.OptionalUpdate
                    if (optional != null && !optionalUpdateDismissed && launchStage == 2) {
                        OptionalUpdateBanner(
                            requirement = optional,
                            language = language,
                            onUpdateClick = onRequestAppUpdate,
                            onDismiss = { optionalUpdateDismissed = true },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ObsidianShell(
    navigator: Navigator,
    graph: AppGraph,
    dark: Boolean,
    themeMode: ThemeMode,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onToggleTheme: () -> Unit,
) {
    val stack by navigator.stack.collectAsState()
    val scope = rememberCoroutineScope()
    val sessionActive by graph.sessionActive.collectAsState()
    val language by graph.language.collectAsState()
    val userProfile by graph.userProfile.collectAsState()
    val strings = remember(language) { Strings.of(language) }
    val current = stack.last()
    val activeDockId = dockIdFor(current)

    val dockDestinations = remember(strings) {
        listOf(
            DockDestination("home", strings.dockHome, ObsidianIcons.Home),
            DockDestination("code", strings.dockCode, ObsidianIcons.Code),
            DockDestination("build", strings.dockBuild, ObsidianIcons.Bolt),
            DockDestination("serial", strings.dockSerial, ObsidianIcons.Terminal),
            DockDestination("hub", strings.dockHub, ObsidianIcons.User),
        )
    }

    fun openCodeRoute(asTabSwitch: Boolean = false) {
        val lastPath = graph.editorSession.activePath.value
        val defaultSketch = FilePath.of("src/main.ino")
        val target = when {
            graph.fileStore.read(lastPath) is FileResult.Ok -> Route.ProjectEditor(lastPath)
            graph.fileStore.read(defaultSketch) is FileResult.Ok -> Route.ProjectEditor(defaultSketch)
            else -> Route.Files
        }
        if (asTabSwitch) {
            navigator.switchTab(target)
        } else {
            navigator.navigate(target)
        }
    }

    var showShellLanguageDialog by remember { mutableStateOf(false) }

    fun openLanguageDialog() {
        showShellLanguageDialog = true
    }

    fun countWorkspaceFiles(): Int {
        val tree = (graph.fileStore.tree() as? FileResult.Ok)?.value.orEmpty()
        fun walk(nodes: List<FileNode>): Int = nodes.sumOf { if (it.isDirectory) walk(it.children) else 1 }
        return walk(tree)
    }

    val density = LocalDensity.current
    val imeVisible = WindowInsets.ime.getBottom(density) > 0

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (!imeVisible) {
                ObsidianFloatingDock(
                    destinations = dockDestinations,
                    activeId = activeDockId,
                    onSelect = { id ->
                        when (id) {
                            "home" -> navigator.popToRoot()
                            "code" -> openCodeRoute(asTabSwitch = true)
                            "build" -> navigator.switchTab(Route.Build)
                            "serial" -> navigator.switchTab(Route.SerialMonitor)
                            "hub" -> navigator.switchTab(Route.Hub(2))
                        }
                    },
                )
            }
        },
    ) { shellPadding ->
        val dockInset = if (imeVisible) {
            PaddingValues(bottom = 12.dp)
        } else {
            PaddingValues(bottom = shellPadding.calculateBottomPadding() + 8.dp)
        }
        Box(Modifier.fillMaxSize().imePadding()) {
            when (current) {
                Route.Home -> {
                    val draft by graph.activeProjectDraft.collectAsState()
                    val attachedUsb by graph.attachedUsbDevices.collectAsState()
                    val recents = remember(stack) { graph.projectRepository.listRecent() }
                    HomeScreen(
                        activeBoardFqbn = draft.boardFqbn ?: "esp32:esp32:esp32s3",
                        connectedUsbDevice = attachedUsb.firstOrNull { it.hasPermission } ?: attachedUsb.firstOrNull(),
                        recentProjects = recents,
                        userProfile = userProfile,
                        language = language,
                        strings = strings,
                        isDarkTheme = dark,
                        onToggleTheme = onToggleTheme,
                        onCycleLanguage = ::openLanguageDialog,
                        onOpenProfile = { navigator.navigate(Route.Hub(2)) },
                        onFeatureClick = { id ->
                            when (id) {
                                "code_direct" -> openCodeRoute()
                                "boards" -> navigator.navigate(Route.Hub(0))
                                "libraries" -> navigator.navigate(Route.Hub(1))
                                "account" -> navigator.navigate(Route.Hub(2))
                                else -> routeForId(id)?.let(navigator::navigate)
                            }
                        },
                        onTemplateClick = { tpl ->
                            val now = EpochClock.System.nowMillis()
                            val id = "tpl-${tpl.id}-$now"
                            ProjectTemplates.instantiate(
                                graph.projectRepository,
                                graph.fileStore,
                                tpl,
                                id,
                                tpl.title,
                                tpl.defaultBoardFqbn,
                                now,
                            )
                            graph.editorSession.clearAllBuffers()
                            graph.editorSession.setActivePath(FilePath.of("src/main.ino"))
                            openCodeRoute()
                        },
                        onOpenRecentProject = { openCodeRoute() },
                        bottomPadding = dockInset,
                    )
                }
                Route.Projects -> ProjectsScreen(
                    repository = graph.projectRepository,
                    fileStore = graph.fileStore,
                    onOpenProject = { openCodeRoute() },
                    onBack = { navigator.back() },
                    strings = strings,
                    onSyncProjects = {
                        val token = graph.tokenStore.read()?.accessToken
                        if (token == null) {
                            SyncState.Offline(strings.cloudSignInHeading)
                        } else {
                            graph.projectSyncEngine(token).sync()
                        }
                    },
                    bottomPadding = dockInset,
                )
                Route.EditorLab -> EditorLabScreen(onBack = { navigator.back() }, darkTheme = dark)
                is Route.ProjectEditor -> {
                    val engine = remember { platformEditorEngines().first() }
                    val draft by graph.activeProjectDraft.collectAsState()
                    ProjectEditorScreen(
                        engine = engine,
                        store = graph.fileStore,
                        path = current.path,
                        darkTheme = dark,
                        boardLabel = (draft.boardFqbn ?: "esp32:esp32:esp32s3").substringAfterLast(':').uppercase(),
                        strings = strings,
                        onOpenFiles = { navigator.navigate(Route.Files) },
                        onOpenFile = { nextPath ->
                            graph.editorSession.setActivePath(nextPath)
                            navigator.replace(Route.ProjectEditor(nextPath))
                        },
                        onRunBuild = { navigator.switchTab(Route.Build) },
                        onBack = { navigator.back() },
                        session = graph.editorSession,
                        bottomPadding = dockInset,
                    )
                }
                Route.UsbLab -> UsbLabScreen(
                    onBack = { navigator.back() },
                    strings = strings,
                    sourceOverride = graph.usbDeviceSource,
                    onConnectSerial = { dev ->
                        graph.connectUsbDevice(dev.name, dev.displayLabel())
                        navigator.navigate(Route.SerialMonitor)
                    },
                    bottomPadding = dockInset,
                )
                Route.SerialMonitor -> {
                    val activeMonitor by graph.activeSerialMonitor.collectAsState()
                    val selectedUsb by graph.selectedUsbDevice.collectAsState()
                    SerialMonitorScreen(
                        monitor = activeMonitor,
                        onBack = { navigator.back() },
                        transportLabel = selectedUsb?.label ?: strings.demoLoopback,
                        strings = strings,
                        onOpenDevices = { navigator.navigate(Route.UsbLab) },
                        session = graph.serialSession,
                        connectionScope = graph.workspaceScope,
                        bottomPadding = dockInset,
                    )
                }
                Route.Build -> {
                    val deps by graph.libraryManager.state.collectAsState()
                    val draft by graph.activeProjectDraft.collectAsState()
                    val selectedUsb by graph.selectedUsbDevice.collectAsState()
                    val attachedUsb by graph.attachedUsbDevices.collectAsState()
                    val unsavedSources by graph.editorSession.unsavedBuffers.collectAsState()
                    val locked = deps.lockfile?.packages.orEmpty()
                        .map { BuildLockedDependency(it.libraryId, it.version, it.sha256) }
                    LaunchedEffect(sessionActive) { graph.activeBuildWorkflow() }
                    val activeWorkflow by graph.activeBuildWorkflowFlow.collectAsState()
                    val isRealCloudSession = sessionActive &&
                        graph.tokenStore.read()?.accessToken?.startsWith("demo-local-") != true
                    BuildScreen(
                        workflow = activeWorkflow,
                        onBack = { navigator.back() },
                        lockedDependencies = locked,
                        selectedBoardId = draft.boardFqbn ?: "esp32:esp32:esp32s3",
                        onSelectBoardId = { fqbn ->
                            graph.applyBoardConfig(com.microide.feature.catalog.BoardConfig(fqbn = fqbn))
                        },
                        selectedDeviceLabel = selectedUsb?.label,
                        connectedUsbDevice = attachedUsb.firstOrNull { it.hasPermission } ?: attachedUsb.firstOrNull(),
                        offlineOrchestrator = graph.offlineOrchestrator,
                        fileStore = graph.fileStore,
                        unsavedSources = unsavedSources,
                        session = graph.buildSession,
                        actionScope = graph.workspaceScope,
                        workflowProvider = { graph.activeBuildWorkflow() },
                        isCloudSignedIn = isRealCloudSession,
                        onOpenProfile = { navigator.switchTab(Route.Hub(2)) },
                        onRefreshAuth = { graph.refreshSessionIfPossible() },
                        strings = strings,
                        onFlashFirmware = { artifact, onStage ->
                            graph.flashFirmwareToSelectedDevice(artifact, onStage)
                        },
                        bottomPadding = dockInset,
                    )
                }
                Route.Files -> FileExplorerScreen(
                    store = graph.fileStore,
                    onBack = { navigator.back() },
                    strings = strings,
                    onOpenInEditor = { path ->
                        graph.editorSession.setActivePath(path)
                        navigator.navigate(Route.ProjectEditor(path))
                    },
                    bottomPadding = dockInset,
                )
                is Route.Hub -> {
                    val draft by graph.activeProjectDraft.collectAsState()
                    val boardShort = (draft.boardFqbn ?: "esp32:esp32:esp32s3").substringAfterLast(':').uppercase()
                    HubScreen(
                        boardRepository = graph.boardRepository,
                        initialBoardConfig = draft.boardConfig,
                        onBoardSelected = { config -> graph.applyBoardConfig(config) },
                        libraryRepository = graph.libraryRepository,
                        libraryManager = graph.libraryManager,
                        tokenStore = graph.tokenStore,
                        userProfile = userProfile,
                        onSaveProfile = { updated ->
                            graph.saveUserProfile(updated)
                            scope.launch { graph.syncProfileToCloud(updated) }
                        },
                        projectCount = graph.projectRepository.listRecent().size,
                        fileCount = countWorkspaceFiles(),
                        activeBoardShort = boardShort,
                        language = language,
                        onSelectLanguage = { graph.saveLanguage(it) },
                        strings = strings,
                        themeMode = themeMode,
                        onSelectThemeMode = onSelectThemeMode,
                        onSignIn = { id, pw -> graph.signInWithPassword(id, pw) },
                        onSignUp = { email, pw, name, handle -> graph.signUp(email, pw, name, handle) },
                        onSignInOfflineDemo = { id -> graph.signInOfflineDemo(id) },
                        onSignOut = { graph.signOut() },
                        onDeleteAccount = { graph.deleteCloudAccount() },
                        initialTab = current.initialTab,
                        bottomPadding = dockInset,
                    )
                }
                Route.Boards -> {
                    val draft by graph.activeProjectDraft.collectAsState()
                    BoardBrowserScreen(
                        repository = graph.boardRepository,
                        initialConfig = draft.boardConfig,
                        onBack = { navigator.back() },
                        strings = strings,
                        onBoardSelected = { config ->
                            graph.applyBoardConfig(config)
                            navigator.back()
                        },
                        bottomPadding = dockInset,
                    )
                }
                Route.Libraries -> LibraryManagerScreen(
                    repository = graph.libraryRepository,
                    manager = graph.libraryManager,
                    onBack = { navigator.back() },
                    strings = strings,
                    bottomPadding = dockInset,
                )
                Route.Account -> {
                    val draft by graph.activeProjectDraft.collectAsState()
                    val boardShort = (draft.boardFqbn ?: "esp32:esp32:esp32s3").substringAfterLast(':').uppercase()
                    AccountScreen(
                        tokenStore = graph.tokenStore,
                        onBack = { navigator.back() },
                        userProfile = userProfile,
                        onSaveProfile = { updated ->
                            graph.saveUserProfile(updated)
                            scope.launch { graph.syncProfileToCloud(updated) }
                        },
                        projectCount = graph.projectRepository.listRecent().size,
                        fileCount = countWorkspaceFiles(),
                        activeBoardShort = boardShort,
                        language = language,
                        onSelectLanguage = { graph.saveLanguage(it) },
                        strings = strings,
                        themeMode = themeMode,
                        onSelectThemeMode = onSelectThemeMode,
                        onSignIn = { id, pw -> graph.signInWithPassword(id, pw) },
                        onSignUp = { email, pw, name, handle -> graph.signUp(email, pw, name, handle) },
                        onSignInOfflineDemo = { id -> graph.signInOfflineDemo(id) },
                        onSignOut = { graph.signOut() },
                        onDeleteAccount = { graph.deleteCloudAccount() },
                        bottomPadding = dockInset,
                    )
                }
            }
        }
    }

    if (showShellLanguageDialog) {
        LanguagePickerDialog(
            current = language,
            strings = strings,
            onSelect = { graph.saveLanguage(it) },
            onDismiss = { showShellLanguageDialog = false },
        )
    }
}

private fun dockIdFor(route: Route): String = when (route) {
    Route.Home, Route.Projects -> "home"
    Route.EditorLab, is Route.ProjectEditor, Route.Files -> "code"
    Route.Build -> "build"
    Route.SerialMonitor, Route.UsbLab -> "serial"
    is Route.Hub, Route.Boards, Route.Libraries, Route.Account -> "hub"
}

private fun routeForId(id: String): Route? = when (id) {
    "projects" -> Route.Projects
    "editor" -> Route.EditorLab
    "devices" -> Route.UsbLab
    "serial" -> Route.SerialMonitor
    "build" -> Route.Build
    "files" -> Route.Files
    "boards" -> Route.Boards
    "libraries" -> Route.Libraries
    "account" -> Route.Account
    else -> null
}
