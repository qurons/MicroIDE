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
import androidx.compose.runtime.rememberCoroutineScope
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
import com.microide.core.common.result.AppResult
import com.microide.core.common.security.AuthTokens
import com.microide.core.common.security.SecureTokenStore
import kotlinx.coroutines.launch

/**
 * Obsidian Studio Account, Security & Appearance screen (MI-103 / MI-150):
 * Authenticates via live backend `/api/v1/auth/token`, persists JWT tokens in hardware-backed
 * [SecureTokenStore] (Android Keystore / Apple Keychain), and persists Obsidian Dark/Light theme mode.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(
    tokenStore: SecureTokenStore,
    onBack: () -> Unit,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onSelectThemeMode: (ThemeMode) -> Unit = {},
    onSignIn: suspend (String) -> AppResult<AuthTokens> = { id ->
        val tokens = AuthTokens("demo-local-$id", "demo-refresh-$id")
        tokenStore.save(tokens)
        AppResult.Success(tokens)
    },
    onSignInOfflineDemo: (String) -> Unit = { id ->
        tokenStore.save(AuthTokens("demo-local-$id", "demo-refresh-$id"))
    },
    onSignOut: suspend () -> Unit = { tokenStore.clear() },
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
                onSignIn = onSignIn,
                onSignInOfflineDemo = onSignInOfflineDemo,
                onSignOut = onSignOut,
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
            onSignIn = onSignIn,
            onSignInOfflineDemo = onSignInOfflineDemo,
            onSignOut = onSignOut,
            modifier = Modifier.fillMaxSize().padding(bottomPadding),
        )
    }
}

@Composable
internal fun AccountContent(
    tokenStore: SecureTokenStore,
    themeMode: ThemeMode,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSignIn: suspend (String) -> AppResult<AuthTokens>,
    onSignInOfflineDemo: (String) -> Unit,
    onSignOut: suspend () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var signedIn by remember { mutableStateOf(tokenStore.read() != null) }
    var isDemoSession by remember { mutableStateOf(tokenStore.read()?.accessToken?.startsWith("demo-local-") == true) }
    var userId by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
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
                        "Persisted across restarts · Obsidian Studio",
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
                            when {
                                !signedIn -> "Offline Mode"
                                isDemoSession -> "Local Demo Session"
                                else -> "Cloud Session Active"
                            },
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            when {
                                !signedIn -> "Not signed in to Cloud Build"
                                isDemoSession -> "Keystore encrypted · offline demo mode"
                                else -> "Live JWT · AES-256-GCM Keystore encrypted"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                ObsidianStatusPill(
                    label = when {
                        !signedIn -> "LOCAL"
                        isDemoSession -> "DEMO"
                        else -> "CLOUD"
                    },
                    containerColor = if (signedIn && !isDemoSession) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = if (signedIn && !isDemoSession) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onTertiaryContainer,
                    dotColor = if (signedIn && !isDemoSession) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary,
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
                    label = if (busy) "Signing in…" else "Sign in to Cloud Build & Sync",
                    enabled = !busy,
                    onClick = {
                        val trimmed = userId.trim()
                        if (trimmed.isEmpty()) {
                            error = "Enter your developer ID or email"
                        } else {
                            busy = true
                            error = null
                            scope.launch {
                                when (val result = onSignIn(trimmed)) {
                                    is AppResult.Success -> {
                                        signedIn = true
                                        isDemoSession = false
                                    }
                                    is AppResult.Failure -> {
                                        error = "Sign-in failed (${result.error.code})"
                                    }
                                }
                                busy = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                )
                if (error != null) {
                    MicroIdeSecondaryButton(
                        label = "Continue with local demo session",
                        onClick = {
                            val trimmed = userId.trim().ifEmpty { "developer" }
                            onSignInOfflineDemo(trimmed)
                            signedIn = true
                            isDemoSession = true
                            error = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        } else {
            MicroIdeSecondaryButton(
                label = if (busy) "Signing out…" else "Sign out & wipe stored tokens",
                enabled = !busy,
                onClick = {
                    busy = true
                    scope.launch {
                        onSignOut()
                        signedIn = false
                        isDemoSession = false
                        busy = false
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
