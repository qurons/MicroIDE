package com.microide.core.db

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PreferencesTest {

    @Test
    fun roundTripsTypedValues() {
        val prefs = InMemoryPreferences()
        prefs.putString("board", "esp32:esp32:esp32s3")
        prefs.putLong("lastBuild", 123L)
        prefs.putBoolean("darkTheme", true)
        assertEquals("esp32:esp32:esp32s3", prefs.getString("board"))
        assertEquals(123L, prefs.getLong("lastBuild"))
        assertTrue(prefs.getBoolean("lastBuild") == null) // wrong type is null, not a crash
        assertEquals(true, prefs.getBoolean("darkTheme"))
    }

    @Test
    fun missingAndRemoveAndClear() {
        val prefs = InMemoryPreferences(mapOf("k" to "v"))
        assertEquals("v", prefs.getString("k"))
        assertNull(prefs.getString("missing"))
        prefs.remove("k")
        assertNull(prefs.getString("k"))
        prefs.putLong("x", 1L)
        prefs.clear()
        assertNull(prefs.getLong("x"))
    }
}
