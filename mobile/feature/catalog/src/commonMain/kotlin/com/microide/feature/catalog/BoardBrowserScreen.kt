package com.microide.feature.catalog

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.microide.core.common.i18n.AppLanguage
import com.microide.core.common.i18n.AppStrings
import com.microide.core.common.i18n.Strings
import com.microide.core.common.result.AppResult
import kotlinx.coroutines.delay

/**
 * Obsidian Studio Board Manager screen (MI-042):
 * Searches curated boards, shows offline/cached state cleanly, and configures validated [BoardConfig] options.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardBrowserScreen(
    repository: BoardRepository,
    onBack: () -> Unit,
    onBoardSelected: (BoardConfig) -> Unit,
    initialConfig: BoardConfig? = null,
    strings: AppStrings = Strings.of(AppLanguage.UZ),
    showTopBar: Boolean = true,
    bottomPadding: PaddingValues = PaddingValues(0.dp),
) {
    if (showTopBar) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                    title = {
                        Column {
                            Text(strings.boardManagerTitle, style = MaterialTheme.typography.titleLarge)
                            Text(
                                strings.tileBoardsSub,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(CatalogActionIcons.Back, contentDescription = strings.back)
                        }
                    },
                )
            },
        ) { padding ->
            BoardBrowserContent(
                repository = repository,
                initialConfig = initialConfig,
                onBoardSelected = onBoardSelected,
                strings = strings,
                modifier = Modifier.fillMaxSize().padding(padding),
                bottomPadding = bottomPadding,
            )
        }
    } else {
        BoardBrowserContent(
            repository = repository,
            initialConfig = initialConfig,
            onBoardSelected = onBoardSelected,
            strings = strings,
            modifier = Modifier.fillMaxSize(),
            bottomPadding = bottomPadding,
        )
    }
}

@Composable
private fun BoardBrowserContent(
    repository: BoardRepository,
    initialConfig: BoardConfig?,
    onBoardSelected: (BoardConfig) -> Unit,
    strings: AppStrings,
    modifier: Modifier = Modifier,
    bottomPadding: PaddingValues = PaddingValues(0.dp),
) {
    var query by remember { mutableStateOf("") }
    var refreshKey by remember { mutableStateOf(0) }
    var outcome by remember { mutableStateOf<CatalogOutcome?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<Board?>(null) }
    var packages by remember { mutableStateOf<List<PackageVersion>>(emptyList()) }
    var config by remember { mutableStateOf<BoardConfig?>(null) }

    LaunchedEffect(query, refreshKey) {
        delay(180)
        when (val result = repository.load(query)) {
            is AppResult.Success -> {
                outcome = result.value
                error = null
            }
            is AppResult.Failure -> error = result.error.code
        }
    }

    Column(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            placeholder = { Text(strings.searchBoardsHint) },
            modifier = Modifier.fillMaxWidth(),
        )

        outcome?.takeIf { it.source == CatalogSource.CACHE }?.let {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    strings.offlineBoardsBanner,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }

        error?.let { code ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(strings.backendOfflineTitle, style = MaterialTheme.typography.titleSmall)
                        Text(
                            code,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    CatalogIconAction(
                        icon = CatalogActionIcons.Refresh,
                        contentDescription = strings.retry,
                        tint = MaterialTheme.colorScheme.primary,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                        onClick = { refreshKey++ },
                    )
                }
            }
        }

        if (selected == null) {
            LazyColumn(
                contentPadding = PaddingValues(bottom = bottomPadding.calculateBottomPadding() + 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(outcome?.boards ?: emptyList(), key = { it.fqbn }) { board ->
                    val isActive = initialConfig?.fqbn == board.fqbn
                    Surface(
                        onClick = {
                            selected = board
                            config = if (initialConfig != null && initialConfig.fqbn == board.fqbn) {
                                initialConfig
                            } else {
                                BoardConfig.fromBoard(board)
                            }
                            packages = emptyList()
                        },
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(board.name, style = MaterialTheme.typography.titleMedium)
                                if (isActive) {
                                    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = CircleShape) {
                                        Text(
                                            "ACTIVE",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }
                                }
                            }
                            Text(
                                board.fqbn,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                SpecChip("${board.packageId}@${board.packageVersion}")
                                SpecChip(board.uploadProtocol.uppercase())
                            }
                        }
                    }
                }
            }
        } else {
            val board = selected!!
            LaunchedEffect(board) { packages = repository.packages(board.fqbn) }
            val currentConfig = config ?: BoardConfig.fromBoard(board)
            val result = currentConfig.validate(board)

            LazyColumn(
                contentPadding = PaddingValues(bottom = bottomPadding.calculateBottomPadding() + 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    TextButton(onClick = { selected = null }) { Text(strings.allBoardsBack) }
                }
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(board.name, style = MaterialTheme.typography.titleLarge)
                            Text(
                                board.fqbn,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                SpecChip("${board.packageId}@${board.packageVersion}")
                                SpecChip(board.uploadProtocol.uppercase())
                            }
                        }
                    }
                }
                if (board.options.isNotEmpty()) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(strings.boardOptionsTitle, style = MaterialTheme.typography.titleSmall)
                                board.options.forEach { opt ->
                                    val chosen = currentConfig.valueOf(opt.id)
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            if (opt.required) "${opt.label} *" else opt.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            opt.values.forEach { value ->
                                                val active = value == chosen
                                                Surface(
                                                    onClick = { config = currentConfig.select(board, opt.id, value) },
                                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                    shape = CircleShape,
                                                    border = BorderStroke(
                                                        1.dp,
                                                        if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                                    ),
                                                ) {
                                                    Text(
                                                        value,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                if (result is BoardConfigResult.Invalid) {
                                    result.errors.forEach { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                                }
                            }
                        }
                    }
                }
                item {
                    Button(
                        onClick = {
                            if (result is BoardConfigResult.Valid) {
                                onBoardSelected(result.config)
                                selected = null
                            }
                        },
                        enabled = result is BoardConfigResult.Valid,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(strings.applyBoardConfig)
                    }
                }
            }
        }
    }
}

@Composable
private fun SpecChip(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(6.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}
