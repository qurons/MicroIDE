package com.microide.feature.build.local

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ToolchainManifestTest {
    private val json = """
        {"platform":"esp8266","version":"v1","core":"hardware/esp8266","tools":{"gcc":"bin/gcc"},
         "env":{"GCC_EXEC_PREFIX":"${'$'}{ROOT}/lib/gcc/"},"packageSha256":"ABCDEF"}
    """.trimIndent()

    @Test
    fun parsesAndResolvesRoot() {
        val manifest = ToolchainManifest.parse(json)
        assertEquals("/data/tc/lib/gcc/", manifest.resolveEnv("/data/tc")["GCC_EXEC_PREFIX"])
    }

    @Test
    fun packageHashIsEnforcedCaseInsensitively() {
        val manifest = ToolchainManifest.parse(json)
        assertTrue(manifest.acceptsPackage("abcdef"))
        assertFalse(manifest.acceptsPackage("abcdee"))
        assertTrue(manifest.copy(packageSha256 = null).acceptsPackage("anything"))
    }
}
