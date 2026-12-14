package com.microide.feature.catalog.library

import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult
import com.microide.feature.catalog.CatalogSource
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** MI-132 unit tests: LibraryRepository offline fallback + ProjectLibraryManager install/remove/conflict lockfile handling. */
class LibraryManagerTest {

    @Test
    fun repositoryLoadsFromNetworkAndFallsBackToCacheOffline() = runTest {
        val cache = InMemoryLibraryCache()
        val liveRepo = LibraryRepository(DemoLibraryApi(), cache)

        val live = liveRepo.load()
        assertIs<AppResult.Success<LibraryCatalogOutcome>>(live)
        assertEquals(CatalogSource.NETWORK, live.value.source)
        assertTrue(live.value.libraries.any { it.id == "arduinojson" })

        val offlineApi = object : LibraryApi {
            override suspend fun search(query: String) = throw LibraryApiUnavailableException("offline")
            override suspend fun resolve(dependencies: List<LibraryDependencyRequest>) =
                throw LibraryApiUnavailableException("offline")
        }
        val cached = LibraryRepository(offlineApi, cache).load("bme")
        assertIs<AppResult.Success<LibraryCatalogOutcome>>(cached)
        assertEquals(CatalogSource.CACHE, cached.value.source)
        assertEquals(listOf("adafruit-bme280"), cached.value.libraries.map { it.id })

        // Empty cache offline -> Network failure
        val emptyOffline = LibraryRepository(offlineApi, InMemoryLibraryCache()).load()
        assertIs<AppResult.Failure>(emptyOffline)
        assertIs<AppError.Network>(emptyOffline.error)
    }

    @Test
    fun installResolvesTransitiveLockfileAndRemoveUpdatesIt() = runTest {
        val manager = ProjectLibraryManager(LibraryRepository(DemoLibraryApi()))

        val installed = manager.install("adafruit-bme280", "^2.2.0")
        assertIs<AppResult.Success<DependencyLockfile>>(installed)
        assertEquals(
            listOf("adafruit-bme280", "adafruit-busio", "adafruit-sensor"),
            installed.value.packages.map { it.libraryId },
        )
        assertTrue(manager.state.value.isInstalled("adafruit-bme280"))
        assertNotNull(manager.state.value.lockfile)

        val removed = manager.remove("adafruit-bme280")
        assertIs<AppResult.Success<DependencyLockfile>>(removed)
        assertFalse(manager.state.value.isInstalled("adafruit-bme280"))
        assertNull(manager.state.value.lockfile)
    }

    @Test
    fun conflictPreservesPreviousValidLockfileAndReportsError() = runTest {
        val conflictApi = object : LibraryApi {
            private val demo = DemoLibraryApi()
            override suspend fun search(query: String) = demo.search(query)
            override suspend fun resolve(dependencies: List<LibraryDependencyRequest>): DependencyLockfile {
                if (dependencies.any { it.libraryId == "bad-lib" }) {
                    throw LibraryResolveConflictException("core-math conflict: ^1.0.0 vs ^2.0.0")
                }
                return demo.resolve(dependencies)
            }
        }
        val manager = ProjectLibraryManager(LibraryRepository(conflictApi))
        assertIs<AppResult.Success<DependencyLockfile>>(manager.install("arduinojson", "^7.0.0"))
        val priorLock = manager.state.value.lockfile

        val failed = manager.install("bad-lib", "^1.0.0")
        assertIs<AppResult.Failure>(failed)
        assertIs<AppError.Conflict>(failed.error)
        assertEquals(priorLock, manager.state.value.lockfile)
        assertTrue(manager.state.value.lastError?.contains("core-math conflict") == true)
    }
}
