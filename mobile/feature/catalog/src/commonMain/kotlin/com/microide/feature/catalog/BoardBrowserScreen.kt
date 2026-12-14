package com.microide.feature.catalog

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.microide.core.common.result.AppResult
import kotlinx.coroutines.delay

/**
 * Board browser (MI-042): search the catalog, list boards, open a detail view with package versions and
 * configurable options, and select a validated [BoardConfig] for a project via [onBoardSelected]. Loads
 * through [BoardRepository], so it stays usable offline by falling back to the cached snapshot (source badge
 * shown). When [initialConfig] matches an opened board, its saved selections are pre-loaded.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardBrowserScreen(
    repository: BoardRepository,
    onBack: () -> Unit,
    onBoardSelected: (BoardConfig) -> Unit,
    initialConfig: BoardConfig? = null,
) {
    var query by remember { mutableStateOf("") }
    var outcome by remember { mutableStateOf<CatalogOutcome?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<Board?>(null) }
    var packages by remember { mutableStateOf<List<PackageVersion>>(emptyList()) }
    var config by remember { mutableStateOf<BoardConfig?>(null) }

    LaunchedEffect(query) {
        delay(200) // debounce search
        when (val result = repository.load(query)) {
            is AppResult.Success -> {
                outcome = result.value
                error = null
            }
            is AppResult.Failure -> error = "Catalog unavailable: ${result.error.code}"
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Boards (MI-042)") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                label = { Text("Search boards") },
                modifier = Modifier.fillMaxWidth(),
            )
            outcome?.takeIf { it.source == CatalogSource.CACHE }?.let {
                Text("Offline — showing cached catalog", color = MaterialTheme.colorScheme.tertiary)
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            if (selected == null) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(outcome?.boards ?: emptyList(), key = { it.fqbn }) { board ->
                        Card(onClick = {
                            selected = board
                            config = if (initialConfig != null && initialConfig.fqbn == board.fqbn) {
                                initialConfig
                            } else {
                                BoardConfig.fromBoard(board)
                            }
                            packages = emptyList()
                        }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text(board.name, style = MaterialTheme.typography.titleMedium)
                                Text(board.fqbn, style = MaterialTheme.typography.bodySmall)
                                Text("${board.packageId} ${board.packageVersion}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            } else {
                val board = selected!!
                LaunchedEffect(board) { packages = repository.packages(board.fqbn) }
                Column(Modifier.fillMaxSize()) {
                    TextButton(onClick = { selected = null }) { Text("< All boards") }
                    Text(board.name, style = MaterialTheme.typography.headlineSmall)
                    Text(board.fqbn, style = MaterialTheme.typography.bodyMedium)
                    Text("Package: ${board.packageId} ${board.packageVersion}")
                    Text("Upload: ${board.uploadProtocol}")
                    val currentConfig = config ?: BoardConfig.fromBoard(board)
                    val result = currentConfig.validate(board)
                    if (board.options.isNotEmpty()) {
                        Text("Configure options", style = MaterialTheme.typography.titleSmall)
                        board.options.forEach { opt ->
                            val chosen = currentConfig.valueOf(opt.id)
                            Text(buildString {
                                append(opt.label)
                                if (opt.required) append(" *")
                            }, style = MaterialTheme.typography.bodyMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                opt.values.forEach { value ->
                                    if (value == chosen) {
                                        Button(onClick = { config = currentConfig.select(board, opt.id, value) }) { Text(value) }
                                    } else {
                                        OutlinedButton(onClick = { config = currentConfig.select(board, opt.id, value) }) { Text(value) }
                                    }
                                }
                            }
                        }
                        if (result is BoardConfigResult.Invalid) {
                            result.errors.forEach { Text(it, color = MaterialTheme.colorScheme.error) }
                        }
                    }
                    if (packages.isNotEmpty()) {
                        Text("Versions", style = MaterialTheme.typography.titleSmall)
                        packages.forEach { Text("${it.id} ${it.version}") }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                        Button(
                            onClick = {
                                if (result is BoardConfigResult.Valid) {
                                    onBoardSelected(result.config)
                                }
                            },
                            enabled = result is BoardConfigResult.Valid,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (result is BoardConfigResult.Valid) "Select board" else "Fix options to continue")
                        }
                    }
                }
            }
        }
    }
}
