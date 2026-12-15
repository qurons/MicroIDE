package com.microide.app.hub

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.microide.app.auth.AccountContent
import com.microide.app.designsystem.ThemeMode
import com.microide.core.common.i18n.AppLanguage
import com.microide.core.common.i18n.AppStrings
import com.microide.core.common.i18n.Strings
import com.microide.core.common.profile.UserProfile
import com.microide.core.common.result.AppResult
import com.microide.core.common.security.AuthTokens
import com.microide.core.common.security.SecureTokenStore
import com.microide.feature.catalog.BoardBrowserScreen
import com.microide.feature.catalog.BoardConfig
import com.microide.feature.catalog.BoardRepository
import com.microide.feature.catalog.library.LibraryManagerScreen
import com.microide.feature.catalog.library.LibraryRepository
import com.microide.feature.catalog.library.ProjectLibraryManager

/**
 * Obsidian Studio unified Hub & Profile screen combining Boards, Libraries, and User Profile / Language / Security.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HubScreen(
    boardRepository: BoardRepository,
    initialBoardConfig: BoardConfig?,
    onBoardSelected: (BoardConfig) -> Unit,
    libraryRepository: LibraryRepository,
    libraryManager: ProjectLibraryManager,
    tokenStore: SecureTokenStore,
    userProfile: UserProfile,
    onSaveProfile: (UserProfile) -> Unit,
    projectCount: Int,
    fileCount: Int,
    activeBoardShort: String,
    language: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    strings: AppStrings = Strings.of(language),
    themeMode: ThemeMode,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSignIn: suspend (String, String) -> AppResult<AuthTokens>,
    onSignUp: suspend (email: String, password: String, displayName: String, username: String) -> AppResult<AuthTokens>,
    onSignInOfflineDemo: (String) -> Unit,
    onSignOut: suspend () -> Unit,
    onDeleteAccount: suspend () -> AppResult<Unit> = { AppResult.Success(Unit) },
    initialTab: Int = 2,
    bottomPadding: PaddingValues = PaddingValues(0.dp),
) {
    var selectedTab by remember(initialTab) { mutableStateOf(initialTab.coerceIn(0, 2)) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = {
                    Column {
                        Text(strings.studioHubTitle, style = MaterialTheme.typography.titleLarge)
                        Text(
                            strings.studioHubSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(strings.tabBoards, strings.tabLibraries, strings.tabProfile).forEachIndexed { idx, label ->
                        val active = idx == selectedTab
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent)
                                .clickable { selectedTab = idx }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (selectedTab) {
                    0 -> BoardBrowserScreen(
                        repository = boardRepository,
                        initialConfig = initialBoardConfig,
                        onBack = {},
                        onBoardSelected = onBoardSelected,
                        strings = strings,
                        showTopBar = false,
                        bottomPadding = bottomPadding,
                    )
                    1 -> LibraryManagerScreen(
                        repository = libraryRepository,
                        manager = libraryManager,
                        onBack = {},
                        strings = strings,
                        showTopBar = false,
                        bottomPadding = bottomPadding,
                    )
                    else -> AccountContent(
                        tokenStore = tokenStore,
                        userProfile = userProfile,
                        onSaveProfile = onSaveProfile,
                        projectCount = projectCount,
                        fileCount = fileCount,
                        activeBoardShort = activeBoardShort,
                        language = language,
                        onSelectLanguage = onSelectLanguage,
                        strings = strings,
                        themeMode = themeMode,
                        onSelectThemeMode = onSelectThemeMode,
                        onSignIn = onSignIn,
                        onSignUp = onSignUp,
                        onSignInOfflineDemo = onSignInOfflineDemo,
                        onSignOut = onSignOut,
                        onDeleteAccount = onDeleteAccount,
                        modifier = Modifier.fillMaxSize().padding(bottomPadding),
                    )
                }
            }
        }
    }
}
