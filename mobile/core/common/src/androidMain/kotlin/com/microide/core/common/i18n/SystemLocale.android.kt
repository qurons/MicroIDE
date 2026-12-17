package com.microide.core.common.i18n

import java.util.Locale

actual fun detectSystemLanguageTag(): String? = runCatching { Locale.getDefault().toLanguageTag() }.getOrNull()
