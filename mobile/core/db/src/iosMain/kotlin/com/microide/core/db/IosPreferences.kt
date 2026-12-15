package com.microide.core.db

import platform.Foundation.NSUserDefaults

/**
 * Apple NSUserDefaults-backed [Preferences] implementation (MI-014 / MI-162).
 * Used strictly for non-sensitive settings (theme mode, last board); tokens live in IosKeychainTokenStore.
 */
class IosPreferences(private val defaults: NSUserDefaults = NSUserDefaults.standardUserDefaults) : Preferences {
    private val prefix = "microide."

    override fun getString(key: String): String? = defaults.stringForKey(prefix + key)

    override fun putString(key: String, value: String) {
        defaults.setObject(value, forKey = prefix + key)
    }

    override fun getLong(key: String): Long? =
        if (defaults.objectForKey(prefix + key) != null) defaults.integerForKey(prefix + key) else null

    override fun putLong(key: String, value: Long) {
        defaults.setInteger(value, forKey = prefix + key)
    }

    override fun getBoolean(key: String): Boolean? =
        if (defaults.objectForKey(prefix + key) != null) defaults.boolForKey(prefix + key) else null

    override fun putBoolean(key: String, value: Boolean) {
        defaults.setBool(value, forKey = prefix + key)
    }

    override fun remove(key: String) {
        defaults.removeObjectForKey(prefix + key)
    }

    override fun clear() {
        val dict = defaults.dictionaryRepresentation()
        dict.keys.forEach { k ->
            val name = k?.toString() ?: return@forEach
            if (name.startsWith(prefix)) defaults.removeObjectForKey(name)
        }
    }
}
