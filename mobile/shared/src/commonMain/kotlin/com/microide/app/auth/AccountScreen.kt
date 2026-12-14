package com.microide.app.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.microide.app.designsystem.MicroIdeCard
import com.microide.app.designsystem.MicroIdePrimaryButton
import com.microide.app.designsystem.MicroIdeSecondaryButton
import com.microide.app.designsystem.MicroIdeTextField
import com.microide.app.designsystem.MicroIdeTheme
import com.microide.app.designsystem.ObsidianIcons
import com.microide.app.designsystem.ObsidianStatusPill
import com.microide.app.designsystem.ThemeMode
import com.microide.core.common.security.AuthTokens
import com.microide.core.common.security.SecureTokenStore

/**
 * Obsidian Studio Account, Security & Appearance screen (MI-103 / MI-150):
 * manages hardware-backed Keystore/Keychain cloud sessions and Dark/Light/System appearance.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(
    tokenStore: SecureTokenStore,
    onBack: () -> Unit,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onSelectThemeMode: (ThemeMode) -> Unit = {},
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
                            Text("Account & Security", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "Keystore cloud session & theme",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(ObsidianIcons.Back, contentDescription = "Back")
                        }
                    },
                )
            },
        ) { padding ->
            AccountContent(
                tokenStore = tokenStore,
                themeMode = themeMode,
                onSelectThemeMode = onSelectThemeMode,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(bottomPadding),
            )
        }
    } else {
        AccountContent(
            tokenStore = tokenStore,
            themeMode = themeMode,
            onSelectThemeMode = onSelectThemeMode,
            modifier = Modifier.fillMaxSize().padding(bottomPadding),
        )
    }
}

@Composable
internal fun AccountContent(
    tokenStore: SecureTokenStore,
    themeMode: ThemeMode,
    onSelectThemeMode: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    var signedIn by remember { mutableStateOf(tokenStore.read() != null) }
    var userId by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val spacing = MicroIdeTheme.spacing

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = spacing.lg, vertical = spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        // Appearance Selector Card (Obsidian Dark / Obsidian Light / System)
        MicroIdeCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Appearance", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Obsidian Studio Dark & Light modes",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ObsidianStatusPill(
                    label = themeMode.name,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    dotColor = MaterialTheme.colorScheme.primary,
                )
            }
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(
                        ThemeMode.DARK to "Dark",
                        ThemeMode.LIGHT to "Light",
                        ThemeMode.SYSTEM to "System",
                    ).forEach { (mode, label) ->
                        val selected = themeMode == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                                .clickable { onSelectThemeMode(mode) }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        // Security Status Card
        MicroIdeCard(highlighted = signedIn) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Surface(
                        color = if (signedIn) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Icon(
                            imageVector = ObsidianIcons.Shield,
                            contentDescription = null,
                            tint = if (signedIn) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(8.dp).size(18.dp),
                        )
                    }
                    Column {
                        Text(
                            if (signedIn) "Cloud Session Active" else "Offline Mode",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            if (signedIn) "AES-256-GCM Keystore encrypted" else "Not signed in to Cloud Build",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                ObsidianStatusPill(
                    label = if (signedIn) "ACTIVE" else "LOCAL",
                    containerColor = if (signedIn) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = if (signedIn) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onTertiaryContainer,
                    dotColor = if (signedIn) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary,
                )
            }
            Text(
                "Authentication tokens are stored exclusively in hardware-backed SecureTokenStore (Android Keystore / Apple Keychain) and are never written to plain preferences.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        if (!signedIn) {
            MicroIdeCard {
                Text("Sign in to MicroIDE Cloud", style = MaterialTheme.typography.titleSmall)
                MicroIdeTextField(
                    value = userId,
                    onValueChange = {
                        userId = it
                        error = null
                    },
                    label = "Developer ID or Email",
                    errorMessage = error,
                )
                MicroIdePrimaryButton(
                    label = "Sign in to Cloud Build & Sync",
                    onClick = {
                        val trimmed = userId.trim()
                        if (trimmed.isEmpty()) {
                            error = "Enter your developer ID or email"
                        } else {
                            tokenStore.save(AuthTokens("session-$trimmed", "refresh-$trimmed"))
                            signedIn = true
                            error = null
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                )
            }
        } else {
            MicroIdeSecondaryButton(
                label = "Sign out & wipe stored tokens",
                onClick = {
                    tokenStore.clear()
                    signedIn = false
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
