package com.microide.core.common.i18n

/** Returns the platform's active BCP-47 locale tag (e.g. `"uz-UZ"`, `"en-US"`, `"zh-Hans-CN"`), or null. */
expect fun detectSystemLanguageTag(): String?
