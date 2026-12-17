package com.microide.app.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.microide.app.designsystem.MicroIdeCard
import com.microide.app.designsystem.MicroIdeConfirmDialog
import com.microide.app.designsystem.MicroIdePrimaryButton
import com.microide.app.designsystem.MicroIdeSecondaryButton
import com.microide.app.designsystem.MicroIdeTextField
import com.microide.app.designsystem.MicroIdeTheme
import com.microide.app.designsystem.ObsidianIconAction
import com.microide.app.designsystem.ObsidianIcons
import com.microide.app.designsystem.ObsidianStatusPill
import com.microide.app.designsystem.ThemeMode
import com.microide.app.onboarding.LanguagePickerDialog
import com.microide.core.common.i18n.AppLanguage
import com.microide.core.common.i18n.AppStrings
import com.microide.core.common.i18n.Strings
import com.microide.core.common.profile.UserProfile
import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult
import com.microide.core.common.result.NetworkKind
import com.microide.core.common.security.AuthTokens
import com.microide.core.common.security.SecureTokenStore
import kotlinx.coroutines.launch

/** Curated Obsidian Studio avatar accent colors (readable with white initials). */
val AvatarPalette = listOf(
    Color(0xFF0284C7), // Cyan Blue
    Color(0xFF059669), // Emerald
    Color(0xFFD97706), // Amber
    Color(0xFF7C3AED), // Violet
    Color(0xFFE11D48), // Rose
)

/**
 * Obsidian Studio User Profile, Language (`UZ` / `RU` / `EN`), Appearance (`Dark` / `Light` / `System`),
 * and Hardware-Backed Cloud Session screen (MI-103 / MI-150).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(
    tokenStore: SecureTokenStore,
    onBack: () -> Unit,
    userProfile: UserProfile = UserProfile(),
    onSaveProfile: (UserProfile) -> Unit = {},
    projectCount: Int = 1,
    fileCount: Int = 3,
    activeBoardShort: String = "ESP32S3",
    language: AppLanguage = AppLanguage.UZ,
    onSelectLanguage: (AppLanguage) -> Unit = {},
    strings: AppStrings = Strings.of(language),
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onSelectThemeMode: (ThemeMode) -> Unit = {},
    onSignIn: suspend (String, String) -> AppResult<AuthTokens> = { id, _ ->
        val tokens = AuthTokens("demo-local-$id", "demo-refresh-$id")
        tokenStore.save(tokens)
        AppResult.Success(tokens)
    },
    onSignUp: suspend (email: String, password: String, displayName: String, username: String) -> AppResult<AuthTokens> = { email, _, _, _ ->
        val tokens = AuthTokens("demo-local-$email", "demo-refresh-$email")
        tokenStore.save(tokens)
        AppResult.Success(tokens)
    },
    onSignInOfflineDemo: (String) -> Unit = { id ->
        tokenStore.save(AuthTokens("demo-local-$id", "demo-refresh-$id"))
    },
    onSignOut: suspend () -> Unit = { tokenStore.clear() },
    onDeleteAccount: suspend () -> AppResult<Unit> = {
        tokenStore.clear()
        AppResult.Success(Unit)
    },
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
                            Text(strings.profileTitle, style = MaterialTheme.typography.titleLarge)
                            Text(
                                strings.profileSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(ObsidianIcons.Back, contentDescription = strings.back)
                        }
                    },
                )
            },
        ) { padding ->
            AccountContent(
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
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(bottomPadding),
            )
        }
    } else {
        AccountContent(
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

@Composable
internal fun AccountContent(
    tokenStore: SecureTokenStore,
    userProfile: UserProfile,
    onSaveProfile: (UserProfile) -> Unit,
    projectCount: Int,
    fileCount: Int,
    activeBoardShort: String,
    language: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    strings: AppStrings,
    themeMode: ThemeMode,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSignIn: suspend (String, String) -> AppResult<AuthTokens>,
    onSignUp: suspend (email: String, password: String, displayName: String, username: String) -> AppResult<AuthTokens>,
    onSignInOfflineDemo: (String) -> Unit,
    onSignOut: suspend () -> Unit,
    onDeleteAccount: suspend () -> AppResult<Unit>,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var signedIn by remember { mutableStateOf(tokenStore.read() != null) }
    var isDemoSession by remember { mutableStateOf(tokenStore.read()?.accessToken?.startsWith("demo-local-") == true) }
    var confirmDeleteAccount by remember { mutableStateOf(false) }
    var isSignUpMode by remember { mutableStateOf(false) }
    var userId by remember(userProfile.email) { mutableStateOf(userProfile.email) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var regName by remember(userProfile.displayName) {
        mutableStateOf(if (userProfile.displayName == "Embedded Developer") "" else userProfile.displayName)
    }
    var regHandle by remember(userProfile.username) {
        mutableStateOf(if (userProfile.username == "microide_dev") "" else userProfile.username)
    }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var errorIsPassword by remember { mutableStateOf(false) }
    var errorIsIdentity by remember { mutableStateOf(false) }

    // Inline profile editing state
    var editingProfile by remember { mutableStateOf(false) }
    var editName by remember(userProfile) { mutableStateOf(userProfile.displayName) }
    var editHandle by remember(userProfile) { mutableStateOf(userProfile.username) }
    var editEmail by remember(userProfile) { mutableStateOf(userProfile.email) }
    var editRole by remember(userProfile) { mutableStateOf(userProfile.role) }
    var editOrg by remember(userProfile) { mutableStateOf(userProfile.organization) }
    var editColor by remember(userProfile) { mutableStateOf(userProfile.avatarColorIndex) }

    val spacing = MicroIdeTheme.spacing
    val avatarColor = AvatarPalette[userProfile.avatarColorIndex.coerceIn(AvatarPalette.indices)]

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = spacing.lg, vertical = spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        // 1. User Profile Hero Card
        MicroIdeCard(highlighted = true) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(avatarColor),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = userProfile.initials(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(userProfile.displayName, style = MaterialTheme.typography.titleMedium)
                        Text(
                            userProfile.formattedHandle(),
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            "${userProfile.role} · ${userProfile.organization}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (userProfile.email.isNotBlank()) {
                            Text(
                                userProfile.email,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                ObsidianIconAction(
                    icon = if (editingProfile) ObsidianIcons.Close else ObsidianIcons.Edit,
                    contentDescription = if (editingProfile) strings.cancel else strings.editProfile,
                    onClick = { editingProfile = !editingProfile },
                    tint = if (editingProfile) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                    containerColor = if (editingProfile) {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    borderColor = if (editingProfile) {
                        MaterialTheme.colorScheme.outlineVariant
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                    },
                )
            }

            // Workspace Quick Stats Row
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ProfileStatPill(value = "$projectCount", label = strings.statProjects, modifier = Modifier.weight(1f))
                ProfileStatPill(value = "$fileCount", label = strings.statFiles, modifier = Modifier.weight(1f))
                ProfileStatPill(value = activeBoardShort, label = strings.statBoard, modifier = Modifier.weight(1f))
            }

            // Inline Profile Editor
            if (editingProfile) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        strings.avatarColorLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AvatarPalette.forEachIndexed { idx, color ->
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .border(
                                        width = if (editColor == idx) 3.dp else 1.dp,
                                        color = if (editColor == idx) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                        shape = CircleShape,
                                    )
                                    .clickable { editColor = idx },
                            )
                        }
                    }
                    MicroIdeTextField(value = editName, onValueChange = { editName = it }, label = strings.displayNameLabel)
                    MicroIdeTextField(value = editHandle, onValueChange = { editHandle = it }, label = strings.usernameLabel)
                    MicroIdeTextField(value = editEmail, onValueChange = { editEmail = it }, label = strings.emailLabel)
                    MicroIdeTextField(value = editRole, onValueChange = { editRole = it }, label = strings.roleLabel)
                    MicroIdeTextField(value = editOrg, onValueChange = { editOrg = it }, label = strings.organizationLabel)
                    MicroIdePrimaryButton(
                        label = strings.saveProfile,
                        onClick = {
                            onSaveProfile(
                                UserProfile(
                                    displayName = editName,
                                    username = editHandle,
                                    email = editEmail,
                                    role = editRole,
                                    organization = editOrg,
                                    avatarColorIndex = editColor,
                                ),
                            )
                            editingProfile = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // 2. Language Selector Card (21 Global Languages)
        var showLanguagePicker by remember { mutableStateOf(false) }
        MicroIdeCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    strings.languageTitle,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                ObsidianStatusPill(
                    label = language.shortLabel,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    dotColor = MaterialTheme.colorScheme.primary,
                )
            }
            Surface(
                onClick = { showLanguagePicker = true },
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = language.nativeName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${language.englishName} · ${AppLanguage.entries.size}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = strings.changeLanguageBtn,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        if (showLanguagePicker) {
            LanguagePickerDialog(
                current = language,
                strings = strings,
                onSelect = onSelectLanguage,
                onDismiss = { showLanguagePicker = false },
            )
        }

        // 3. Appearance Selector Card (Dark / Light / System)
        MicroIdeCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    strings.appearanceTitle,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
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
                        ThemeMode.DARK to strings.themeDark,
                        ThemeMode.LIGHT to strings.themeLight,
                        ThemeMode.SYSTEM to strings.themeSystem,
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

        // 4. Cloud Account & Hardware Security Card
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
                                !signedIn -> strings.offlineMode
                                isDemoSession -> strings.localDemoSession
                                else -> strings.cloudSessionActive
                            },
                            style = MaterialTheme.typography.titleMedium,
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
                strings.keystoreNotice,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        if (!signedIn) {
            MicroIdeCard {
                Text(strings.cloudSignInHeading, style = MaterialTheme.typography.titleSmall)

                // Sign In / Sign Up segmented toggle
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf(false to strings.authTabSignIn, true to strings.authTabSignUp).forEach { (signUp, label) ->
                            val selected = isSignUpMode == signUp
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                                    .clickable {
                                        isSignUpMode = signUp
                                        error = null
                                        errorIsPassword = false
                                        errorIsIdentity = false
                                    }
                                    .padding(vertical = 8.dp),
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

                if (isSignUpMode) {
                    MicroIdeTextField(
                        value = regName,
                        onValueChange = { regName = it; error = null; errorIsIdentity = false },
                        label = strings.displayNameLabel,
                    )
                    OutlinedTextField(
                        value = regHandle,
                        onValueChange = { regHandle = it; error = null; errorIsIdentity = false },
                        label = { Text(strings.usernameLabel) },
                        singleLine = true,
                        isError = errorIsIdentity,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                OutlinedTextField(
                    value = userId,
                    onValueChange = {
                        userId = it
                        error = null
                        errorIsIdentity = false
                    },
                    label = { Text(if (isSignUpMode) strings.emailLabel else strings.devIdHint) },
                    singleLine = true,
                    isError = errorIsIdentity,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Next,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        error = null
                        errorIsPassword = false
                    },
                    label = { Text(strings.passwordLabel) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) ObsidianIcons.EyeOff else ObsidianIcons.Eye,
                                contentDescription = strings.passwordLabel,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    isError = errorIsPassword,
                    modifier = Modifier.fillMaxWidth(),
                )

                error?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }

                MicroIdePrimaryButton(
                    label = when {
                        busy && isSignUpMode -> strings.creatingAccountBtn
                        busy -> strings.signingInBtn
                        isSignUpMode -> strings.createAccountBtn
                        else -> strings.signInCloudBtn
                    },
                    enabled = !busy,
                    onClick = {
                        val trimmedId = userId.trim()
                        if (trimmedId.isEmpty()) {
                            error = if (isSignUpMode) strings.emailLabel else strings.devIdHint
                            errorIsIdentity = true
                            errorIsPassword = false
                        } else if (password.length < 8) {
                            error = strings.passwordMinError
                            errorIsPassword = true
                            errorIsIdentity = false
                        } else {
                            busy = true
                            error = null
                            errorIsPassword = false
                            errorIsIdentity = false
                            scope.launch {
                                val resolvedName = regName.trim().ifEmpty {
                                    trimmedId.substringBefore('@').replaceFirstChar { it.uppercase() }
                                }
                                val resolvedHandle = regHandle.trim().removePrefix("@").ifEmpty {
                                    trimmedId.substringBefore('@')
                                        .lowercase()
                                        .replace(Regex("[^a-z0-9_]"), "_")
                                        .trim('_')
                                        .ifEmpty { "maker" }
                                }
                                val result = if (isSignUpMode) {
                                    onSignUp(trimmedId, password, resolvedName, resolvedHandle)
                                } else {
                                    onSignIn(trimmedId, password)
                                }
                                when (result) {
                                    is AppResult.Success -> {
                                        signedIn = true
                                        isDemoSession = false
                                        password = ""
                                    }
                                    is AppResult.Failure -> {
                                        val net = result.error as? AppError.Network
                                        errorIsIdentity = net?.httpStatus == 409
                                        errorIsPassword = net?.kind == NetworkKind.UNAUTHORIZED
                                        error = when {
                                            net?.kind == NetworkKind.UNAUTHORIZED -> strings.invalidCredentialsError
                                            net?.httpStatus == 409 -> strings.accountConflictError
                                            net != null && !net.detail.isNullOrBlank() && net.kind != NetworkKind.OFFLINE -> net.detail
                                            net?.kind == NetworkKind.OFFLINE -> strings.serverOfflineError
                                            else -> net?.detail ?: result.error.code
                                        }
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
                        label = strings.demoFallbackBtn,
                        onClick = {
                            val trimmed = userId.trim().ifEmpty { userProfile.username }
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
                label = strings.signOutBtn,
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
            Surface(
                onClick = { if (!busy) confirmDeleteAccount = true },
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = ObsidianIcons.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp).padding(end = 0.dp),
                    )
                    Text(
                        text = "  ${strings.deleteAccountBtn}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (confirmDeleteAccount) {
        MicroIdeConfirmDialog(
            title = strings.deleteAccountTitle,
            message = strings.deleteAccountMsg,
            confirmLabel = strings.delete,
            dismissLabel = strings.cancel,
            destructive = true,
            onConfirm = {
                confirmDeleteAccount = false
                busy = true
                scope.launch {
                    when (val res = onDeleteAccount()) {
                        is AppResult.Success -> {
                            signedIn = false
                            isDemoSession = false
                            userId = ""
                            password = ""
                            regName = ""
                            regHandle = ""
                            error = null
                            errorIsPassword = false
                            errorIsIdentity = false
                        }
                        is AppResult.Failure -> error = res.error.code
                    }
                    busy = false
                }
            },
            onDismiss = { confirmDeleteAccount = false },
        )
    }
}

@Composable
private fun ProfileStatPill(value: String, label: String, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
