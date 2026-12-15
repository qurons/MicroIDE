package com.microide.core.common.i18n

/**
 * Supported application UI languages for MicroIDE (Uzbek, Russian, English).
 */
enum class AppLanguage(
    val code: String,
    val nativeName: String,
    val shortLabel: String,
) {
    UZ("uz", "O'zbekcha", "UZ"),
    RU("ru", "Русский", "RU"),
    EN("en", "English", "EN");

    companion object {
        fun fromCode(raw: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: UZ
    }
}
