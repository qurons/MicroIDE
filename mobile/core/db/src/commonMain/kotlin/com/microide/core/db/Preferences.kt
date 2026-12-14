package com.microide.core.db

/**
 * Platform-independent key/value preferences abstraction (MI-014). Relational project data lives in
 * SQLDelight; lightweight settings (last board, theme, build defaults) go here. The production impl is a
 * file-backed / platform store wired in MI-021; [InMemoryPreferences] is the test/preview implementation,
 * proving the contract is platform-neutral.
 */
interface Preferences {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun getLong(key: String): Long?
    fun putLong(key: String, value: Long)
    fun getBoolean(key: String): Boolean?
    fun putBoolean(key: String, value: Boolean)
    fun remove(key: String)
    fun clear()
}

class InMemoryPreferences(initial: Map<String, Any> = emptyMap()) : Preferences {
    private val store = HashMap<String, Any>(initial)

    override fun getString(key: String): String? = store[key] as? String
    override fun putString(key: String, value: String) { store[key] = value }
    override fun getLong(key: String): Long? = (store[key] as? Number)?.toLong()
    override fun putLong(key: String, value: Long) { store[key] = value }
    override fun getBoolean(key: String): Boolean? = store[key] as? Boolean
    override fun putBoolean(key: String, value: Boolean) { store[key] = value }
    override fun remove(key: String) { store.remove(key) }
    override fun clear() { store.clear() }
}
