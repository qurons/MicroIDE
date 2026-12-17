package com.microide.app.di

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.microide.core.common.logging.NoOpLogger
import com.microide.core.common.result.AppResult
import com.microide.core.db.MicroIdeDatabase
import com.microide.feature.build.workflow.BuildWorkflowState
import com.microide.feature.catalog.BoardApi
import com.microide.feature.catalog.BoardConfig
import com.microide.feature.catalog.CatalogOutcome
import com.microide.feature.catalog.CatalogSource
import com.microide.feature.catalog.CatalogUnavailableException
import com.microide.feature.catalog.DemoBoardApi
import com.microide.feature.catalog.InMemoryBoardCache
import com.microide.feature.catalog.ProjectDraft
import com.microide.feature.sync.ProjectSnapshot
import com.microide.feature.sync.SyncState
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame

/** MI-042f/fw: the app graph injects a platform SQLDelight cache + the board transport (Demo vs Ktor). */
class AppGraphWiringTest {

    @Test
    fun boardRepositoryPersistsToSqlDelightWhenDatabaseInjected() = runTest {
        val driver = JdbcSqliteDriver("jdbc:sqlite:")
        val db = MicroIdeDatabase(driver)
        MicroIdeDatabase.Schema.create(driver)

        val graph = AppGraph(logger = NoOpLogger, database = db, boardApiOverride = DemoBoardApi())
        val outcome = graph.boardRepository.load()
        assertIs<AppResult.Success<CatalogOutcome>>(outcome)
        assertEquals(CatalogSource.NETWORK, outcome.value.source)
        // The snapshot was written through the injected SQLDelight cache, not an in-memory one.
        assertEquals(DemoBoardApi.defaultBoards().size.toLong(), db.boardQueries.count().executeAsOne())
        driver.close()
    }

    @Test
    fun boardRepositoryFallsBackToCacheOffline() = runTest {
        val driver = JdbcSqliteDriver("jdbc:sqlite:")
        val db = MicroIdeDatabase(driver)
        MicroIdeDatabase.Schema.create(driver)
        AppGraph(logger = NoOpLogger, database = db, boardApiOverride = DemoBoardApi()).boardRepository.load()

        val offlineApi = object : BoardApi {
            override suspend fun list(query: String, page: Int, size: Int) = throw CatalogUnavailableException("offline")
            override suspend fun detail(fqbn: String) = throw CatalogUnavailableException("offline")
            override suspend fun packages(fqbn: String) = throw CatalogUnavailableException("offline")
        }
        val outcome = AppGraph(logger = NoOpLogger, database = db, boardApiOverride = offlineApi).boardRepository.load()
        assertIs<AppResult.Success<CatalogOutcome>>(outcome)
        assertEquals(CatalogSource.CACHE, outcome.value.source)
        driver.close()
    }

    @Test
    fun boardRepositoryIsLazilySingleton() {
        val graph = AppGraph(logger = NoOpLogger, boardCacheOverride = InMemoryBoardCache())
        assertSame(graph.boardRepository, graph.boardRepository)
    }

    @Test
    fun boardApiBaseUrlWiresKtorNetworkPathNotDemo() = runTest {
        // No override, empty cache: an unreachable base URL must go through KtorBoardApi (network) and fail,
        // proving AppGraph used the real transport rather than the offline DemoBoardApi (which would succeed).
        val graph = AppGraph(
            logger = NoOpLogger,
            boardApiBaseUrl = "http://127.0.0.1:1/api/v1",
            boardCacheOverride = InMemoryBoardCache(),
        )
        assertIs<AppResult.Failure>(graph.boardRepository.load())
    }

    @Test
    fun selectBoardAttachesValidatedBoardConfigToActiveProjectDraft() = runTest {
        val graph = AppGraph(logger = NoOpLogger, boardApiOverride = DemoBoardApi(), boardCacheOverride = InMemoryBoardCache())
        val esp32 = DemoBoardApi.defaultBoards().first { it.fqbn == "esp32:esp32:esp32s3" }
        val config = BoardConfig.fromBoard(esp32)
            .select(esp32, "FlashSize", "16MB")
            .select(esp32, "PSRAM", "enabled")

        val result = graph.selectBoard(config)
        assertIs<AppResult.Success<ProjectDraft>>(result)
        assertEquals("esp32:esp32:esp32s3", graph.activeProjectDraft.value.boardFqbn)
        assertEquals("16MB", graph.activeProjectDraft.value.boardOptions["FlashSize"])
        assertEquals("enabled", graph.activeProjectDraft.value.boardOptions["PSRAM"])
        assertEquals(config, graph.activeProjectDraft.value.boardConfig)

        // Invalid option leaves the existing valid draft intact.
        val bad = graph.selectBoard(BoardConfig(esp32.fqbn, mapOf("FlashSize" to "999MB", "PSRAM" to "enabled")))
        assertIs<AppResult.Failure>(bad)
        assertEquals("16MB", graph.activeProjectDraft.value.boardOptions["FlashSize"])
    }

    @Test
    fun projectSyncEnginePersistsToSqlDelightAndDegradesOfflineWithoutBaseUrl() = runTest {
        val driver = JdbcSqliteDriver("jdbc:sqlite:")
        val db = MicroIdeDatabase(driver)
        MicroIdeDatabase.Schema.create(driver)

        val graph = AppGraph(logger = NoOpLogger, database = db)
        val engine = graph.projectSyncEngine(bearerToken = "tok")
        engine.editLocally(ProjectSnapshot("local-1", "Blink", "arduino:avr:uno", "void setup(){}", 0L))
        assertEquals(1L, db.local_projectQueries.count().executeAsOne())
        assertIs<SyncState.Offline>(engine.sync())

        driver.close()
    }

    @Test
    fun authenticatedBuildWorkflowDegradesOfflineWithoutBaseUrlAndUsesKtorWhenConfigured() = runTest {
        val noUrlGraph = AppGraph(logger = NoOpLogger)
        val offlineFlow = noUrlGraph.buildWorkflow(bearerToken = "tok")
        offlineFlow.start("esp32:esp32:esp32s3", "src/main.ino", "k1")
        assertIs<BuildWorkflowState.Offline>(offlineFlow.state.value)

        val unreachableGraph = AppGraph(logger = NoOpLogger, boardApiBaseUrl = "http://127.0.0.1:1/api/v1")
        val ktorFlow = unreachableGraph.buildWorkflow(bearerToken = "tok")
        ktorFlow.start("esp32:esp32:esp32s3", "src/main.ino", "k2")
        assertIs<BuildWorkflowState.Offline>(ktorFlow.state.value)
    }

    @Test
    fun themeModeAndAuthSessionPersistThroughPreferencesAndTokenStore() = runTest {
        val prefs = com.microide.core.db.InMemoryPreferences()
        val fakeAuth = object : com.microide.feature.sync.auth.AuthApi {
            var revoked: String? = null
            override suspend fun login(userId: String) =
                AppResult.Success(com.microide.core.common.security.AuthTokens("jwt-$userId", "ref-$userId"))
            override suspend fun refresh(refreshToken: String) =
                AppResult.Success(com.microide.core.common.security.AuthTokens("jwt-2", "ref-2"))
            override suspend fun revoke(refreshToken: String): AppResult<Unit> {
                revoked = refreshToken
                return AppResult.Success(Unit)
            }
        }
        val graph = AppGraph(
            logger = NoOpLogger,
            preferences = prefs,
            authApiOverride = fakeAuth,
            boardApiBaseUrl = "http://127.0.0.1:1/api/v1",
        )

        assertEquals(com.microide.app.designsystem.ThemeMode.SYSTEM, graph.readThemeMode())
        graph.saveThemeMode(com.microide.app.designsystem.ThemeMode.LIGHT)
        assertEquals(com.microide.app.designsystem.ThemeMode.LIGHT, graph.readThemeMode())

        assertEquals(false, graph.sessionActive.value)
        assertIs<AppResult.Success<*>>(graph.signIn("alice"))
        assertEquals(true, graph.sessionActive.value)
        assertEquals("jwt-alice", graph.tokenStore.read()?.accessToken)

        graph.signOut()
        assertEquals(false, graph.sessionActive.value)
        assertEquals("ref-alice", fakeAuth.revoked)
        assertEquals(null, graph.tokenStore.read())
    }

    @Test
    fun offlineCatalogSeedAndPersistentProjectsAndUsbGuardWorkCleanly() = runTest {
        val prefs = com.microide.core.db.InMemoryPreferences()
        val graph1 = AppGraph(
            logger = NoOpLogger,
            preferences = prefs,
            boardApiBaseUrl = "http://127.0.0.1:1/api/v1",
        )
        graph1.seedOfflineCatalogIfEmpty()
        graph1.seedDefaultProjectIfEmpty()

        // Libraries degrade to seeded offline cache when backend is unreachable
        val libs = assertIs<AppResult.Success<com.microide.feature.catalog.library.LibraryCatalogOutcome>>(
            graph1.libraryRepository.load(),
        )
        assertEquals(CatalogSource.CACHE, libs.value.source)
        assertEquals(6, libs.value.libraries.size)

        // Starter project survives simulated app restart via shared Preferences
        val graph2 = AppGraph(logger = NoOpLogger, preferences = prefs)
        assertEquals(1, graph2.projectRepository.listRecent().size)
        assertEquals("SmartGreenhouse_S3", graph2.projectRepository.listRecent().first().name)

        // Flashing without selecting an authorized USB board fails cleanly with Device NOT_FOUND
        val artifact = com.microide.feature.usb.upload.FirmwareArtifact("esp32:esp32:esp32s3", "fw.bin", byteArrayOf(1, 2, 3))
        assertIs<AppResult.Failure>(graph2.flashFirmwareToSelectedDevice(artifact))

        // Language (UZ/RU/EN) and UserProfile persist across restarts via Preferences
        graph1.saveLanguage(com.microide.core.common.i18n.AppLanguage.RU)
        graph1.saveUserProfile(
            com.microide.core.common.profile.UserProfile(
                displayName = "Kuranbay Quronov",
                username = "qurons",
                email = "dev@microide.uz",
                role = "Embedded Lead",
                organization = "MicroIDE",
                avatarColorIndex = 2,
            ),
        )
        val graph3 = AppGraph(logger = NoOpLogger, preferences = prefs)
        assertEquals(com.microide.core.common.i18n.AppLanguage.RU, graph3.language.value)
        assertEquals("Kuranbay Quronov", graph3.userProfile.value.displayName)
        assertEquals("KQ", graph3.userProfile.value.initials())
        assertEquals(2, graph3.userProfile.value.avatarColorIndex)
    }

    @Test
    fun signUpAndPasswordSignInStoreTokensAndSyncCloudProfile() = runTest {
        val prefs = com.microide.core.db.InMemoryPreferences()
        val fakeAuth = object : com.microide.feature.sync.auth.AuthApi {
            override suspend fun login(userId: String) =
                AppResult.Success(com.microide.core.common.security.AuthTokens("dev-$userId", "ref-$userId"))
            override suspend fun refresh(refreshToken: String) =
                AppResult.Success(com.microide.core.common.security.AuthTokens("jwt-ref", "ref-2"))
            override suspend fun revoke(refreshToken: String) = AppResult.Success(Unit)
            override suspend fun register(
                email: String,
                password: String,
                displayName: String,
                username: String,
            ) = AppResult.Success(
                com.microide.feature.sync.auth.AuthSessionResult(
                    tokens = com.microide.core.common.security.AuthTokens("jwt-reg", "ref-reg"),
                    profile = com.microide.core.common.profile.UserProfile(
                        displayName = displayName,
                        username = username,
                        email = email,
                        avatarColorIndex = 3,
                    ),
                ),
            )
            override suspend fun loginWithPassword(emailOrUsername: String, password: String) =
                AppResult.Success(
                    com.microide.feature.sync.auth.AuthSessionResult(
                        tokens = com.microide.core.common.security.AuthTokens("jwt-pw", "ref-pw"),
                        profile = com.microide.core.common.profile.UserProfile(
                            displayName = "Returned Cloud User",
                            username = "cloud_dev",
                            email = emailOrUsername,
                        ),
                    ),
                )
        }
        val graph = AppGraph(logger = NoOpLogger, preferences = prefs, authApiOverride = fakeAuth)
        assertIs<AppResult.Success<*>>(graph.signUp("dev@microide.uz", "StrongPass!1", "Aziz Dev", "aziz_dev"))
        assertEquals(true, graph.sessionActive.value)
        assertEquals("jwt-reg", graph.tokenStore.read()?.accessToken)
        assertEquals("Aziz Dev", graph.userProfile.value.displayName)
        assertEquals(3, graph.userProfile.value.avatarColorIndex)

        assertIs<AppResult.Success<*>>(graph.signInWithPassword("dev@microide.uz", "StrongPass!1"))
        assertEquals("jwt-pw", graph.tokenStore.read()?.accessToken)
        assertEquals("Returned Cloud User", graph.userProfile.value.displayName)
    }

    @Test
    fun workspaceSessionsAndActiveBuildWorkflowPersistAcrossTabSwitches() {
        val graph = AppGraph(logger = NoOpLogger, boardApiBaseUrl = "http://127.0.0.1:1/api/v1")
        graph.tokenStore.save(com.microide.core.common.security.AuthTokens("jwt-live-1", "ref-1"))

        val firstWorkflow = graph.activeBuildWorkflow()
        val secondWorkflow = graph.activeBuildWorkflow()
        assertSame(firstWorkflow, secondWorkflow)
        assertSame(firstWorkflow, graph.activeBuildWorkflowFlow.value)

        val pinsPath = com.microide.feature.files.FilePath.of("src/pins.h")
        graph.editorSession.setActivePath(pinsPath)
        graph.editorSession.putBuffer(pinsPath, "#define LED_PIN 48\n")
        assertEquals(pinsPath, graph.editorSession.activePath.value)
        assertEquals("#define LED_PIN 48\n", graph.editorSession.getBuffer(pinsPath))

        graph.buildSession.setOfflineMode(true)
        assertEquals(true, graph.buildSession.state.value.useOfflineMode)

        graph.serialSession.updateTxText("status")
        graph.serialSession.updateSettings(com.microide.feature.usb.serial.SerialSettings.DEFAULT.copy(baudRate = 9600))
        assertEquals("status", graph.serialSession.state.value.txText)
        assertEquals(9600, graph.serialSession.state.value.settings.baudRate)
    }
}
