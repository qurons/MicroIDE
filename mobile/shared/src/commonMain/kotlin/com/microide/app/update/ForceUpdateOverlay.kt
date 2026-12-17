package com.microide.app.update

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.microide.core.common.i18n.AppLanguage
import com.microide.feature.sync.update.UpdateRequirement

/**
 * Full-screen, non-dismissible Force Update screen shown when `currentVersionCode < minAndroidVersionCode`.
 * Google Play compliant: triggers Google Play In-App Updates (`IMMEDIATE`) or opens the official Play listing
 * (`https://play.google.com/store/apps/details?id=uz.mosin.microide`) — never sideloads external APKs.
 */
@Composable
fun ForceUpdateOverlay(
    requirement: UpdateRequirement.ForceUpdateRequired,
    language: AppLanguage,
    onUpdateClick: (String) -> Unit,
) {
    val copy = updateCopyFor(language)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "↑",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    text = copy.forceTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = copy.forceBody,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "v${requirement.currentVersionCode} → min v${requirement.minVersionCode}",
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary,
                )
                Button(
                    onClick = { onUpdateClick(requirement.playStoreUrl) },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) {
                    Text(
                        text = copy.updateButton,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

/** Dismissible top banner when a newer non-mandatory version is available on Google Play. */
@Composable
fun OptionalUpdateBanner(
    requirement: UpdateRequirement.OptionalUpdate,
    language: AppLanguage,
    onUpdateClick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val copy = updateCopyFor(language)
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = copy.optionalBanner,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            TextButton(onClick = onDismiss) {
                Text(copy.laterButton, style = MaterialTheme.typography.labelSmall)
            }
            Button(
                onClick = { onUpdateClick(requirement.playStoreUrl) },
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(copy.shortUpdateButton, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

private data class UpdateCopy(
    val forceTitle: String,
    val forceBody: String,
    val updateButton: String,
    val optionalBanner: String,
    val shortUpdateButton: String,
    val laterButton: String,
)

private fun updateCopyFor(language: AppLanguage): UpdateCopy = when (language) {
    AppLanguage.UZ -> UpdateCopy(
        forceTitle = "Yangilanish talab etiladi",
        forceBody = "MicroIDE ning yangi versiyasi chiqdi. Cloud Build va USB yuklash barqaror ishlashi uchun ilovani Google Play orqali yangilang.",
        updateButton = "Google Play orqali yangilash",
        optionalBanner = "MicroIDE ning yangi versiyasi mavjud.",
        shortUpdateButton = "Yangilash",
        laterButton = "Keyinroq",
    )
    AppLanguage.RU -> UpdateCopy(
        forceTitle = "Требуется обновление",
        forceBody = "Вышла новая версия MicroIDE. Пожалуйста, обновите приложение через Google Play для стабильной работы Cloud Build и USB.",
        updateButton = "Обновить в Google Play",
        optionalBanner = "Доступна новая версия MicroIDE.",
        shortUpdateButton = "Обновить",
        laterButton = "Позже",
    )
    else -> UpdateCopy(
        forceTitle = "Update required",
        forceBody = "A new version of MicroIDE is available. Please update via Google Play to continue using Cloud Build and USB flashing safely.",
        updateButton = "Update on Google Play",
        optionalBanner = "A newer version of MicroIDE is available.",
        shortUpdateButton = "Update",
        laterButton = "Later",
    )
}
