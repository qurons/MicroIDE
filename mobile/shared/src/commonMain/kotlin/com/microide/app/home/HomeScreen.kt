package com.microide.app.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.microide.app.designsystem.MicroIdeTheme
import com.microide.app.designsystem.MinTouchTarget
import com.microide.app.designsystem.ResponsiveBreakpoints

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    features: List<WorkspaceFeature> = Workspace.features,
    onFeatureClick: (String) -> Unit = {},
) {
    Scaffold(
        topBar = { TopAppBar(title = { Text("MicroIDE", modifier = Modifier.semantics { heading() }) }) },
    ) { padding ->
        val spacing = MicroIdeTheme.spacing
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val columns = ResponsiveBreakpoints.gridColumns(maxWidth.value.toInt())
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                contentPadding = PaddingValues(
                    start = spacing.lg,
                    end = spacing.lg,
                    top = padding.calculateTopPadding() + spacing.sm,
                    bottom = padding.calculateBottomPadding() + spacing.lg,
                ),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                item(span = { GridItemSpan(columns) }) {
                    Text(
                        "Mobile embedded development environment",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = spacing.sm),
                    )
                }
                items(features, key = { it.id }) { feature ->
                    FeatureCard(feature, onClick = { onFeatureClick(feature.id) })
                }
            }
        }
    }
}

@Composable
private fun FeatureCard(feature: WorkspaceFeature, onClick: () -> Unit) {
    val statusText = feature.status.label()
    Card(
        onClick = onClick,
        enabled = feature.status != FeatureStatus.PLANNED,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MinTouchTarget)
            .semantics { contentDescription = "${feature.title}, $statusText. ${feature.description}" },
    ) {
        Row(
            modifier = Modifier.padding(MicroIdeTheme.spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(feature.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    feature.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AssistChip(onClick = {}, enabled = false, label = { Text(statusText) })
        }
    }
}

private fun FeatureStatus.label(): String = when (this) {
    FeatureStatus.AVAILABLE -> "Ready"
    FeatureStatus.IN_DEVELOPMENT -> "In progress"
    FeatureStatus.PLANNED -> "Planned"
}
