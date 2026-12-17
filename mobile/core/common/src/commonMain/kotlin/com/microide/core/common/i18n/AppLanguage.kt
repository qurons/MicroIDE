package com.microide.core.common.i18n

/**
 * Supported application UI languages for MicroIDE:
 * - Core + Phase 1 (Global Launch): EN, ZH_HANS, ES, PT_BR, DE, HI (+ UZ)
 * - Phase 2 (Asian & Regional): FR, JA, RU, ID, KO, TR
 * - Phase 3 (Long-tail Global): IT, PL, VI, TH, AR (RTL), NL, UK, BN
 *
 * English (`EN`) is the mandatory fallback language when a device locale is unsupported.
 */
enum class AppLanguage(
    val code: String,
    val nativeName: String,
    val englishName: String,
    val shortLabel: String,
    val isRtl: Boolean = false,
) {
    UZ("uz", "O'zbekcha", "Uzbek", "UZ"),
    EN("en", "English", "English", "EN"),
    RU("ru", "Русский", "Russian", "RU"),
    ZH_HANS("zh-Hans", "简体中文", "Chinese (Simplified)", "中文"),
    ES("es", "Español", "Spanish", "ES"),
    PT_BR("pt-BR", "Português (Brasil)", "Portuguese (Brazil)", "PT"),
    DE("de", "Deutsch", "German", "DE"),
    HI("hi", "हिन्दी", "Hindi", "HI"),
    FR("fr", "Français", "French", "FR"),
    JA("ja", "日本語", "Japanese", "JA"),
    ID("id", "Bahasa Indonesia", "Indonesian", "ID"),
    KO("ko", "한국어", "Korean", "KO"),
    TR("tr", "Türkçe", "Turkish", "TR"),
    IT("it", "Italiano", "Italian", "IT"),
    PL("pl", "Polski", "Polish", "PL"),
    VI("vi", "Tiếng Việt", "Vietnamese", "VI"),
    TH("th", "ไทย", "Thai", "TH"),
    AR("ar", "العربية", "Arabic", "AR", isRtl = true),
    NL("nl", "Nederlands", "Dutch", "NL"),
    UK("uk", "Українська", "Ukrainian", "UK"),
    BN("bn", "বাংলা", "Bengali", "BN");

    companion object {
        /**
         * Resolves a stored preference or BCP-47 system locale tag (e.g. `"zh-CN"`, `"pt_BR"`, `"uz-Latn-UZ"`).
         * Falls back to [EN] when [raw] is null or unsupported.
         */
        fun fromCode(raw: String?): AppLanguage {
            if (raw.isNullOrBlank()) return EN
            val normalized = raw.trim().replace('_', '-')
            entries.firstOrNull {
                it.code.equals(normalized, ignoreCase = true) ||
                    it.name.equals(normalized, ignoreCase = true)
            }?.let { return it }

            val primary = normalized.substringBefore('-').lowercase()
            return when (primary) {
                "zh" -> ZH_HANS
                "pt" -> PT_BR
                "in" -> ID // legacy Android locale code for Indonesian
                else -> entries.firstOrNull { it.code.substringBefore('-').equals(primary, ignoreCase = true) } ?: EN
            }
        }

        /** Detects the current device locale and maps it to a supported [AppLanguage], falling back to [EN]. */
        fun systemDefault(): AppLanguage = fromCode(detectSystemLanguageTag())
    }
}
