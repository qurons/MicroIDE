package com.microide.core.common.profile

/**
 * Local developer profile displayed in MicroIDE's Home avatar & Profile hub.
 * Stored as non-sensitive metadata in platform Preferences (auth secrets remain strictly in SecureTokenStore).
 */
data class UserProfile(
    val displayName: String = "Embedded Developer",
    val username: String = "microide_dev",
    val email: String = "",
    val role: String = "Hardware & Firmware Engineer",
    val organization: String = "MicroIDE Lab",
    val avatarColorIndex: Int = 0,
) {
    fun initials(): String {
        val parts = displayName.trim().split(' ').filter { it.isNotBlank() }
        return when {
            parts.size >= 2 -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
            parts.size == 1 && parts[0].length >= 2 -> parts[0].take(2).uppercase()
            parts.size == 1 -> parts[0].uppercase()
            else -> "MI"
        }
    }

    fun formattedHandle(): String {
        val clean = username.trim().removePrefix("@")
        return if (clean.isEmpty()) "@microide" else "@$clean"
    }
}
