package com.microide.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.microide.app.auth.AccountScreen
import com.microide.app.designsystem.MicroIdeTheme
import com.microide.app.di.AppGraph
import com.microide.app.di.LocalAppGraph
import com.microide.app.home.HomeScreen
import com.microide.app.navigation.Navigator
import com.microide.app.navigation.Route
import com.microide.app.projects.ProjectsScreen
import com.microide.feature.build.api.BuildLockedDependency
import com.microide.feature.build.ui.BuildScreen
import com.microide.feature.catalog.BoardBrowserScreen
import com.microide.feature.catalog.library.LibraryManagerScreen
import com.microide.feature.editor.engine.platformEditorEngines
import com.microide.feature.editor.integration.ProjectEditorScreen
import com.microide.feature.editor.lab.EditorLabScreen
import com.microide.feature.files.FileExplorerScreen
import com.microide.feature.usb.lab.UsbLabScreen
import com.microide.feature.usb.monitor.SerialMonitorScreen

/**
 * Root composable shared by Android and iOS (MI-012). Wires the [AppGraph] (DI) and a [Navigator]
 * (typed back stack) and renders the current route. Android passes an [AppGraph] built from the
 * Application; iOS uses the default graph.
 */
@Composable
fun App(graph: AppGraph = remember { AppGraph() }) {
    val navigator = remember { Navigator() }
    val dark = isSystemInDarkTheme()
    MicroIdeTheme(darkTheme = dark) {
        CompositionLocalProvider(LocalAppGraph provides graph) {
            NavHost(navigator, graph, dark)
        }
    }
}

@Composable
private fun NavHost(navigator: Navigator, graph: AppGraph, dark: Boolean) {
    val stack by navigator.stack.collectAsState()
    when (val current = stack.last()) {
        Route.Home -> HomeScreen(
            onFeatureClick = { id -> routeForId(id)?.let(navigator::navigate) },
        )
        Route.Projects -> ProjectsScreen(
            repository = graph.projectRepository,
            fileStore = graph.fileStore,
            onOpenProject = { navigator.navigate(Route.Files) },
            onBack = { navigator.back() },
        )
        Route.EditorLab -> EditorLabScreen(onBack = { navigator.back() }, darkTheme = dark)
        is Route.ProjectEditor -> {
            val engine = remember { platformEditorEngines().first() }
            ProjectEditorScreen(
                engine = engine,
                store = graph.fileStore,
                path = current.path,
                darkTheme = dark,
                onBack = { navigator.back() },
            )
        }
        Route.UsbLab -> UsbLabScreen(onBack = { navigator.back() })
        Route.SerialMonitor -> SerialMonitorScreen(monitor = graph.serialMonitor, onBack = { navigator.back() })
        Route.Build -> {
            val deps by graph.libraryManager.state.collectAsState()
            val locked = deps.lockfile?.packages.orEmpty()
                .map { BuildLockedDependency(it.libraryId, it.version, it.sha256) }
            BuildScreen(
                workflow = graph.buildWorkflow,
                onBack = { navigator.back() },
                lockedDependencies = locked,
            )
        }
        Route.Files -> FileExplorerScreen(
            store = graph.fileStore,
            onBack = { navigator.back() },
            onOpenInEditor = { path -> navigator.navigate(Route.ProjectEditor(path)) },
        )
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
            )
        }
        Route.Libraries -> LibraryManagerScreen(
            repository = graph.libraryRepository,
            manager = graph.libraryManager,
            onBack = { navigator.back() },
        )
        Route.Account -> AccountScreen(
            tokenStore = graph.tokenStore,
            onBack = { navigator.back() },
        )
    }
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
