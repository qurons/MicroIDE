package com.microide.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
import com.microide.app.projects.ProjectsScreen
import com.microide.core.common.time.EpochClock
import com.microide.feature.build.api.BuildLockedDependency
import com.microide.feature.build.ui.BuildScreen
import com.microide.feature.catalog.BoardBrowserScreen
import com.microide.feature.catalog.library.LibraryManagerScreen
import com.microide.feature.editor.engine.platformEditorEngines
import com.microide.feature.editor.integration.ProjectEditorScreen
import com.microide.feature.editor.lab.EditorLabScreen
import com.microide.feature.files.FileExplorerScreen
import com.microide.feature.files.FilePath
import com.microide.feature.files.FileResult
import com.microide.feature.project.ProjectTemplates
import com.microide.feature.sync.SyncState
import com.microide.feature.usb.lab.UsbLabScreen
import com.microide.feature.usb.monitor.SerialMonitorScreen

/**
 * Root composable shared by Android and iOS (MI-012).
 * Renders the Obsidian Studio shell with persistent Dark/Light theme switching,
 * live backend Auth/Build/Sync wiring, and a floating bottom dock.
 */
@Composable
fun App(
    graph: AppGraph = remember { AppGraph() },
    onDarkThemeChanged: (Boolean) -> Unit = {},
) {
    val navigator = remember { Navigator() }
    val systemDark = isSystemInDarkTheme()
    var themeMode by remember(graph) { mutableStateOf(graph.readThemeMode()) }
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    LaunchedEffect(dark) { onDarkThemeChanged(dark) }

    fun updateTheme(next: ThemeMode) {
        themeMode = next
        graph.saveThemeMode(next)
    }

    MicroIdeTheme(darkTheme = dark) {
        CompositionLocalProvider(LocalAppGraph provides graph) {
            ObsidianShell(
                navigator = navigator,
                graph = graph,
                dark = dark,
                themeMode = themeMode,
                onSelectThemeMode = ::updateTheme,
                onToggleTheme = { updateTheme(if (dark) ThemeMode.LIGHT else ThemeMode.DARK) },
            )
        }
    }
}

private val DOCK_DESTINATIONS = listOf(
    DockDestination("home", "Home", ObsidianIcons.Home),
    DockDestination("code", "Code", ObsidianIcons.Code),
    DockDestination("build", "Build", ObsidianIcons.Bolt),
    DockDestination("serial", "Serial", ObsidianIcons.Terminal),
    DockDestination("hub", "Hub", ObsidianIcons.Chip),
)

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
    val sessionActive by graph.sessionActive.collectAsState()
    val current = stack.last()
    val activeDockId = dockIdFor(current)

    fun openCodeRoute() {
        val defaultSketch = FilePath.of("src/main.ino")
        val target = if (graph.fileStore.read(defaultSketch) is FileResult.Ok) {
            Route.ProjectEditor(defaultSketch)
        } else {
            Route.Files
        }
        navigator.navigate(target)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            ObsidianFloatingDock(
                destinations = DOCK_DESTINATIONS,
                activeId = activeDockId,
                onSelect = { id ->
                    when (id) {
                        "home" -> navigator.popToRoot()
                        "code" -> openCodeRoute()
                        "build" -> navigator.navigate(Route.Build)
                        "serial" -> navigator.navigate(Route.SerialMonitor)
                        "hub" -> navigator.navigate(Route.Hub(0))
                    }
                },
            )
        },
    ) { shellPadding ->
        val dockInset = PaddingValues(bottom = shellPadding.calculateBottomPadding() + 8.dp)
        Box(Modifier.fillMaxSize()) {
            when (current) {
                Route.Home -> {
                    val draft by graph.activeProjectDraft.collectAsState()
                    val recents = remember(stack) { graph.projectRepository.listRecent() }
                    HomeScreen(
                        activeBoardFqbn = draft.boardFqbn ?: "esp32:esp32:esp32s3",
                        recentProjects = recents,
                        isDarkTheme = dark,
                        onToggleTheme = onToggleTheme,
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
                    onSyncProjects = {
                        val token = graph.tokenStore.read()?.accessToken
                        if (token == null) {
                            SyncState.Offline("Sign in under Hub → Account first")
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
                        onOpenFiles = { navigator.navigate(Route.Files) },
                        onOpenFile = { nextPath -> navigator.replace(Route.ProjectEditor(nextPath)) },
                        onRunBuild = { navigator.navigate(Route.Build) },
                        onBack = { navigator.back() },
                        bottomPadding = dockInset,
                    )
                }
                Route.UsbLab -> UsbLabScreen(
                    onBack = { navigator.back() },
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
                        transportLabel = selectedUsb?.label ?: "Demo Loopback",
                        onOpenDevices = { navigator.navigate(Route.UsbLab) },
                        bottomPadding = dockInset,
                    )
                }
                Route.Build -> {
                    val deps by graph.libraryManager.state.collectAsState()
                    val selectedUsb by graph.selectedUsbDevice.collectAsState()
                    val locked = deps.lockfile?.packages.orEmpty()
                        .map { BuildLockedDependency(it.libraryId, it.version, it.sha256) }
                    val activeWorkflow = remember(sessionActive) { graph.activeBuildWorkflow() }
                    BuildScreen(
                        workflow = activeWorkflow,
                        onBack = { navigator.back() },
                        lockedDependencies = locked,
                        selectedDeviceLabel = selectedUsb?.label,
                        onFlashFirmware = { artifact, onStage ->
                            graph.flashFirmwareToSelectedDevice(artifact, onStage)
                        },
                        bottomPadding = dockInset,
                    )
                }
                Route.Files -> FileExplorerScreen(
                    store = graph.fileStore,
                    onBack = { navigator.back() },
                    onOpenInEditor = { path -> navigator.navigate(Route.ProjectEditor(path)) },
                    bottomPadding = dockInset,
                )
                is Route.Hub -> {
                    val draft by graph.activeProjectDraft.collectAsState()
                    HubScreen(
                        boardRepository = graph.boardRepository,
                        initialBoardConfig = draft.boardConfig,
                        onBoardSelected = { config -> graph.applyBoardConfig(config) },
                        libraryRepository = graph.libraryRepository,
                        libraryManager = graph.libraryManager,
                        tokenStore = graph.tokenStore,
                        themeMode = themeMode,
                        onSelectThemeMode = onSelectThemeMode,
                        onSignIn = { id -> graph.signIn(id) },
                        onSignInOfflineDemo = { id -> graph.signInOfflineDemo(id) },
                        onSignOut = { graph.signOut() },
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
                    bottomPadding = dockInset,
                )
                Route.Account -> AccountScreen(
                    tokenStore = graph.tokenStore,
                    onBack = { navigator.back() },
                    themeMode = themeMode,
                    onSelectThemeMode = onSelectThemeMode,
                    onSignIn = { id -> graph.signIn(id) },
                    onSignInOfflineDemo = { id -> graph.signInOfflineDemo(id) },
                    onSignOut = { graph.signOut() },
                    bottomPadding = dockInset,
                )
            }
        }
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
