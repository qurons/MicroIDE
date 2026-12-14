package com.microide.feature.catalog.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.microide.core.common.result.AppResult
import com.microide.feature.catalog.CatalogSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Mobile Library Manager UI (MI-132): search curated libraries, view version/license/source and untrusted
 * warnings, install/remove project dependencies, and inspect the resolved dependency lockfile sent with
 * cloud builds.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryManagerScreen(
    repository: LibraryRepository,
    manager: ProjectLibraryManager,
    onBack: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var outcome by remember { mutableStateOf<LibraryCatalogOutcome?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    val depsState by manager.state.collectAsState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(query) {
        delay(200)
        when (val result = repository.load(query)) {
            is AppResult.Success -> {
                outcome = result.value
                loadError = null
            }
            is AppResult.Failure -> loadError = "Library catalog unavailable: ${result.error.code}"
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Libraries (MI-132)") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                label = { Text("Search libraries") },
                modifier = Modifier.fillMaxWidth(),
            )
            outcome?.takeIf { it.source == CatalogSource.CACHE }?.let {
                Text("Offline — showing cached libraries", color = MaterialTheme.colorScheme.tertiary)
            }
            loadError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            depsState.lastError?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            depsState.lockfile?.let { lock ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "Project lockfile (${lock.packages.size} locked packages)",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            lock.packages.joinToString { "${it.libraryId}@${it.version}" },
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text("Lock SHA: ${lock.contentSha256.take(16)}", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(outcome?.libraries ?: emptyList(), key = { it.id }) { lib ->
                    val installed = depsState.isInstalled(lib.id)
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${lib.name} (${lib.latestVersion})", style = MaterialTheme.typography.titleMedium)
                            Text(lib.summary, style = MaterialTheme.typography.bodySmall)
                            Text(
                                "${lib.license} · ${lib.sourceName}",
                                style = MaterialTheme.typography.labelSmall,
                            )
                            if (lib.untrusted) {
                                Text("Untrusted third-party source", color = MaterialTheme.colorScheme.error)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (installed) {
                                    OutlinedButton(onClick = { scope.launch { manager.remove(lib.id) } }) {
                                        Text("Remove")
                                    }
                                } else {
                                    Button(onClick = { scope.launch { manager.install(lib.id, "^${lib.latestVersion}") } }) {
                                        Text("Install")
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
