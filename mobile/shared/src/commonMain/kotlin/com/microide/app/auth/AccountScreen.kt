package com.microide.app.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.microide.app.designsystem.MicroIdeCard
import com.microide.app.designsystem.MicroIdePrimaryButton
import com.microide.app.designsystem.MicroIdeSecondaryButton
import com.microide.app.designsystem.MicroIdeTextField
import com.microide.app.designsystem.MicroIdeTheme
import com.microide.core.common.security.AuthTokens
import com.microide.core.common.security.SecureTokenStore

/**
 * Account & Session screen (MI-103 / MI-150): manages authenticated cloud sessions backed by
 * [SecureTokenStore] (Android Keystore AES-256-GCM / iOS Keychain). Raw tokens are never displayed on
 * screen or written to plain preferences.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(
    tokenStore: SecureTokenStore,
    onBack: () -> Unit,
) {
    var signedIn by remember { mutableStateOf(tokenStore.read() != null) }
    var userId by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Account & Security") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } },
            )
        },
    ) { padding ->
        val spacing = MicroIdeTheme.spacing
        Column(
            Modifier.fillMaxSize().padding(padding).padding(spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            MicroIdeCard {
                Text(
                    if (signedIn) "Session active (Keystore/Keychain encrypted)" else "Working offline (not signed in)",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    "Tokens are stored exclusively in hardware-backed SecureTokenStore — never in plain preferences.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (!signedIn) {
                MicroIdeTextField(
                    value = userId,
                    onValueChange = {
                        userId = it
                        error = null
                    },
                    label = "Developer ID / Email",
                    errorMessage = error,
                )
                MicroIdePrimaryButton(
                    label = "Sign in to Cloud Build & Sync",
                    onClick = {
                        val trimmed = userId.trim()
                        if (trimmed.isEmpty()) {
                            error = "Enter your developer ID"
                        } else {
                            // Stores an encrypted local session token (production OIDC code exchange plugs in here).
                            tokenStore.save(AuthTokens("session-$trimmed", "refresh-$trimmed"))
                            signedIn = true
                            error = null
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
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
}
