package com.microide.app.designsystem

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics

/**
 * Shared Design System UI primitives (MI-013 / MI-161): consistent tokens, >=48dp touch targets,
 * screen-reader semantics, and scalable typography.
 */
@Composable
fun MicroIdePrimaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accessibilityLabel: String? = null,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .heightIn(min = MinTouchTarget)
            .let { base ->
                if (accessibilityLabel != null) base.semantics { contentDescription = accessibilityLabel } else base
            },
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun MicroIdeSecondaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accessibilityLabel: String? = null,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .heightIn(min = MinTouchTarget)
            .let { base ->
                if (accessibilityLabel != null) base.semantics { contentDescription = accessibilityLabel } else base
            },
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun MicroIdeTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    errorMessage: String? = null,
    singleLine: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = singleLine,
        isError = errorMessage != null,
        supportingText = errorMessage?.let { msg -> { Text(msg, color = MaterialTheme.colorScheme.error) } },
        modifier = modifier
            .fillMaxWidth()
            .let { base ->
                if (errorMessage != null) base.semantics { error(errorMessage) } else base
            },
    )
}

@Composable
fun MicroIdeCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (onClick != null) {
        Card(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.fillMaxWidth().heightIn(min = MinTouchTarget),
        ) {
            Column(Modifier.padding(MicroIdeTheme.spacing.lg), content = content)
        }
    } else {
        Card(modifier = modifier.fillMaxWidth()) {
            Column(Modifier.padding(MicroIdeTheme.spacing.lg), content = content)
        }
    }
}

@Composable
fun MicroIdeConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    dismissLabel: String = "Cancel",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            MicroIdePrimaryButton(label = confirmLabel, onClick = onConfirm)
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = MinTouchTarget)) {
                Text(dismissLabel)
            }
        },
    )
}
