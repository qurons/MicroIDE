package com.microide.core.common.i18n

import platform.Foundation.NSLocale
import platform.Foundation.preferredLanguages

actual fun detectSystemLanguageTag(): String? =
    (NSLocale.preferredLanguages.firstOrNull() as? String)
