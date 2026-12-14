package com.microide.core.common.security

import com.microide.core.common.logging.LogRedactor
import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult
import com.microide.core.common.result.StorageKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** MI-150 mobile security baseline tests: token redaction/store, HTTPS enforcement, ZIP path traversal & zip-bomb guards. */
class MobileSecurityTest {

    @Test
    fun authTokensToStringNeverExposesSecrets() {
        val tokens = AuthTokens("secret-access-jwt", "secret-refresh-jwt")
        val rendered = tokens.toString()
        assertFalse(rendered.contains("secret-access-jwt"))
        assertFalse(rendered.contains("secret-refresh-jwt"))
        assertTrue(rendered.contains("REDACTED"))
    }

    @Test
    fun inMemorySecureTokenStoreLifecycle() {
        val store: SecureTokenStore = InMemorySecureTokenStore()
        assertNull(store.read())
        val pair = AuthTokens("acc-1", "ref-1")
        store.save(pair)
        assertEquals(pair, store.read())
        store.clear()
        assertNull(store.read())
    }

    @Test
    fun logRedactorMasksSensitiveFields() {
        val redacted = LogRedactor.Default.redact(
            mapOf(
                "access_token" to "jwt-123",
                "authorization" to "Bearer abc",
                "source_code" to "void setup(){}",
                "boardFqbn" to "esp32:esp32:esp32s3",
            ),
        )
        assertEquals(LogRedactor.REDACTED, redacted["access_token"])
        assertEquals(LogRedactor.REDACTED, redacted["authorization"])
        assertEquals(LogRedactor.REDACTED, redacted["source_code"])
        assertEquals("esp32:esp32:esp32s3", redacted["boardFqbn"])
    }

    @Test
    fun urlSecurityEnforcesHttpsExceptOptionalLoopback() {
        assertIs<AppResult.Success<String>>(UrlSecurity.validateBaseUrl("https://api.microide.dev/api/v1/"))
        assertEquals(
            "https://api.microide.dev/api/v1",
            (UrlSecurity.validateBaseUrl("https://api.microide.dev/api/v1/") as AppResult.Success).value,
        )

        // Production rejects all cleartext HTTP, including localhost
        assertIs<AppResult.Failure>(UrlSecurity.validateBaseUrl("http://api.microide.dev/api/v1"))
        assertIs<AppResult.Failure>(UrlSecurity.validateBaseUrl("http://10.0.2.2:8080/api/v1", allowLocalhostCleartext = false))

        // Debug allows cleartext ONLY for loopback hosts, never remote hosts
        assertIs<AppResult.Success<String>>(UrlSecurity.validateBaseUrl("http://10.0.2.2:8080/api/v1", allowLocalhostCleartext = true))
        assertIs<AppResult.Success<String>>(UrlSecurity.validateBaseUrl("http://localhost:8080/api/v1", allowLocalhostCleartext = true))
        assertIs<AppResult.Failure>(UrlSecurity.validateBaseUrl("http://example.com/api/v1", allowLocalhostCleartext = true))
        // Credentials embedded in URL authority rejected
        assertIs<AppResult.Failure>(UrlSecurity.validateBaseUrl("https://user:pass@api.microide.dev/api/v1"))
    }

    @Test
    fun zipValidatorAcceptsCleanProjectArchive() {
        val entries = listOf(
            ZipEntryMeta("manifest.json", 120),
            ZipEntryMeta("src/main.ino", 512),
            ZipEntryMeta("include/pins.h", 256),
        )
        val result = ZipEntryValidator.validate(entries)
        assertIs<AppResult.Success<List<ValidatedZipEntry>>>(result)
        assertEquals(listOf("manifest.json", "src/main.ino", "include/pins.h"), result.value.map { it.normalizedPath })
    }

    @Test
    fun zipValidatorBlocksPathTraversalAbsoluteWindowsDriveAndSymlinks() {
        val maliciousNames = listOf(
            "../escape.txt",
            "src/../../escape.txt",
            "..\\windows\\evil.txt",
            "/etc/passwd",
            "\\Windows\\System32\\cmd.exe",
            "C:\\evil.txt",
            "C:/evil.txt",
            "src/./hidden.ino",
            "null\u0000byte.ino",
        )
        for (name in maliciousNames) {
            val res = ZipEntryValidator.validate(listOf(ZipEntryMeta(name, 10)))
            assertIs<AppResult.Failure>(res, "expected rejection for $name")
            val err = assertIs<AppError.Storage>(res.error, "expected Storage error for $name")
            assertEquals(StorageKind.PATH_OUTSIDE_ROOT, err.kind)
        }

        val symlinkRes = ZipEntryValidator.validate(listOf(ZipEntryMeta("link.ino", 10, isSymlink = true)))
        assertIs<AppResult.Failure>(symlinkRes)
        assertIs<AppError.Storage>(symlinkRes.error)
    }

    @Test
    fun zipValidatorEnforcesEntryCountSizeAndZipBombLimits() {
        val limits = ZipLimits(maxEntries = 2, maxEntryBytes = 100, maxTotalBytes = 150, maxCompressionRatio = 10.0)

        // Too many entries
        val tooMany = ZipEntryValidator.validate(
            listOf(ZipEntryMeta("a", 10), ZipEntryMeta("b", 10), ZipEntryMeta("c", 10)),
            limits,
        )
        assertIs<AppResult.Failure>(tooMany)
        assertEquals("validation.too_many_entries", tooMany.error.code)

        // Entry too large
        val tooBig = ZipEntryValidator.validate(listOf(ZipEntryMeta("big.bin", 101)), limits)
        assertIs<AppResult.Failure>(tooBig)
        assertEquals("validation.entry_too_large", tooBig.error.code)

        // Total archive too large
        val totalBig = ZipEntryValidator.validate(
            listOf(ZipEntryMeta("a.ino", 90), ZipEntryMeta("b.ino", 90)),
            limits,
        )
        assertIs<AppResult.Failure>(totalBig)
        assertEquals("validation.archive_too_large", totalBig.error.code)

        // Zip bomb (20 KB uncompressed from 10 bytes compressed -> ratio 2048 > 100)
        val zipBomb = ZipEntryValidator.validate(
            listOf(ZipEntryMeta("bomb.txt", uncompressedBytes = 20_480, compressedBytes = 10)),
        )
        assertIs<AppResult.Failure>(zipBomb)
        assertEquals("validation.suspicious_compression_ratio", zipBomb.error.code)
    }
}
