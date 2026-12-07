package com.focuslock.app

import com.focuslock.app.data.local.entity.AppSettingsEntity
import com.focuslock.app.data.local.entity.DailyUsageEntity
import com.focuslock.app.data.local.entity.SessionRecordEntity
import com.focuslock.app.data.preferences.FocusLockPreferences
import com.focuslock.app.data.preferences.PersistedSessionSnapshot
import com.focuslock.app.data.repository.FocusLockRepository
import com.focuslock.app.domain.engine.DailyResetManager
import com.focuslock.app.domain.engine.SessionEngine
import com.focuslock.app.domain.model.BlockEvent
import com.focuslock.app.domain.model.SessionRunState
import com.focuslock.app.domain.time.TimeProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class SessionEngineTest {

    private class FakeTimeProvider(
        var monoMillis: Long = 10_000L,
        var wallMillis: Long = ZonedDateTime.of(2026, 12, 7, 10, 0, 0, 0, ZoneId.of("UTC"))
            .toInstant().toEpochMilli(),
        var zone: ZoneId = ZoneId.of("UTC")
    ) : TimeProvider {
        override fun elapsedRealtime(): Long = monoMillis
        override fun currentTimeMillis(): Long = wallMillis
        override fun zoneId(): ZoneId = zone

        fun advanceBoth(millis: Long) {
            monoMillis += millis
            wallMillis += millis
        }
    }

    private class InMemoryFocusLockRepository : FocusLockRepository {
        private val apps = MutableStateFlow<Map<String, AppSettingsEntity>>(emptyMap())
        private val usages = MutableStateFlow<Map<Pair<String, String>, DailyUsageEntity>>(emptyMap())
        val records = mutableListOf<SessionRecordEntity>()

        override fun observeAllAppSettings(): Flow<List<AppSettingsEntity>> =
            apps.map { it.values.toList() }

        override suspend fun getAllAppSettings(): List<AppSettingsEntity> = apps.value.values.toList()

        override suspend fun getAppSettings(packageName: String): AppSettingsEntity? =
            apps.value[packageName]

        override fun observeAppSettings(packageName: String): Flow<AppSettingsEntity?> =
            apps.map { it[packageName] }

        override suspend fun saveAppSettings(entity: AppSettingsEntity) {
            apps.value = apps.value + (entity.packageName to entity)
        }

        override suspend fun addAppsWithDefaults(apps: List<Pair<String, String>>, nowMillis: Long) {
            apps.forEach { (pkg, name) ->
                saveAppSettings(
                    AppSettingsEntity(
                        packageName = pkg,
                        appName = name,
                        sessionDurationSeconds = 300,
                        sessionsPerDay = 5,
                        strictMode = true,
                        protectionEnabled = true,
                        createdAt = nowMillis,
                        updatedAt = nowMillis
                    )
                )
            }
        }

        override suspend fun removeApp(packageName: String) {
            apps.value = apps.value - packageName
        }

        override fun observeDailyUsage(date: String): Flow<List<DailyUsageEntity>> =
            usages.map { map -> map.values.filter { it.date == date } }

        override suspend fun getDailyUsageList(date: String): List<DailyUsageEntity> =
            usages.value.values.filter { it.date == date }

        override suspend fun getOrCreateDailyUsage(packageName: String, date: String): DailyUsageEntity {
            val key = packageName to date
            val existing = usages.value[key]
            if (existing != null) return existing
            val created = DailyUsageEntity(packageName, date, 0, 0, date)
            usages.value = usages.value + (key to created)
            return created
        }

        override suspend fun saveDailyUsage(usage: DailyUsageEntity) {
            usages.value = usages.value + ((usage.packageName to usage.date) to usage)
        }

        override fun observeUsageFromDate(startDate: String): Flow<List<DailyUsageEntity>> =
            usages.map { map -> map.values.filter { it.date >= startDate } }

        override suspend fun recordSession(record: SessionRecordEntity) {
            records.add(record)
        }

        override fun observeRecentSessions(limit: Int): Flow<List<SessionRecordEntity>> =
            MutableStateFlow(records.takeLast(limit))
    }

    private lateinit var clock: FakeTimeProvider
    private lateinit var repo: InMemoryFocusLockRepository
    private lateinit var prefs: FocusLockPreferences
    private lateinit var resetManager: DailyResetManager
    private lateinit var engine: SessionEngine
    private val testDispatcher = UnconfinedTestDispatcher()
    private val testScope = TestScope(testDispatcher)

    private val instagramPkg = "com.instagram.android"

    @Before
    fun setup() {
        clock = FakeTimeProvider()
        repo = InMemoryFocusLockRepository()
        prefs = object : FocusLockPreferences(android.app.Application()) {
            private var resetDate: String? = null
            private var snapshot: PersistedSessionSnapshot? = null
            override suspend fun getLastResetDate(): String? = resetDate
            override suspend fun setLastResetDate(date: String) { resetDate = date }
            override suspend fun saveSessionSnapshot(snapshot: PersistedSessionSnapshot?) {
                this.snapshot = snapshot
            }
            override suspend fun getSessionSnapshot() = snapshot
        }
        resetManager = DailyResetManager(repo, prefs, clock)
        engine = SessionEngine(
            repository = repo,
            preferences = prefs,
            dailyResetManager = resetManager,
            timeProvider = clock,
            scope = testScope
        )
    }

    @Test
    fun `instagram 5min session pauses on switch resumes on return and blocks on expiration`() =
        runTest(testDispatcher) {
            val capturedBlocks = mutableListOf<BlockEvent>()
            val job = launch { engine.blockEvents.collect { capturedBlocks.add(it) } }

            repo.addAppsWithDefaults(listOf(instagramPkg to "Instagram"), clock.currentTimeMillis())
            engine.initialize()

            engine.onForegroundAppChanged(instagramPkg)
            assertEquals(SessionRunState.RUNNING, engine.activeSession.value.state)
            assertEquals(300, engine.activeSession.value.remainingSeconds)

            clock.advanceBoth(120_000L)
            engine.tickNow()
            engine.onForegroundAppChanged("com.motorola.launcher3")
            assertEquals(SessionRunState.PAUSED, engine.activeSession.value.state)
            assertEquals(180, engine.activeSession.value.remainingSeconds)

            clock.advanceBoth(600_000L)
            assertEquals(180, engine.activeSession.value.remainingSeconds)

            engine.onForegroundAppChanged(instagramPkg)
            assertEquals(SessionRunState.RUNNING, engine.activeSession.value.state)
            assertEquals(1, engine.activeSession.value.sessionNumberToday)

            clock.advanceBoth(180_000L)
            engine.tickNow()

            assertEquals(SessionRunState.IDLE, engine.activeSession.value.state)
            assertEquals(1, capturedBlocks.size)
            assertEquals("Your session has ended.", capturedBlocks.last().titleMessage)
            assertEquals(4, capturedBlocks.last().sessionsRemainingToday)
            assertFalse(capturedBlocks.last().isDailyLimitExhausted)

            engine.onForegroundAppChanged(instagramPkg)
            assertEquals(2, capturedBlocks.size)

            engine.onForegroundAppChanged("com.motorola.launcher3")
            engine.onForegroundAppChanged(instagramPkg)
            assertEquals(SessionRunState.RUNNING, engine.activeSession.value.state)
            assertEquals(2, engine.activeSession.value.sessionNumberToday)

            job.cancel()
        }

    @Test
    fun `exhausting all 5 sessions blocks until local midnight reset`() =
        runTest(testDispatcher) {
            val capturedBlocks = mutableListOf<BlockEvent>()
            val job = launch { engine.blockEvents.collect { capturedBlocks.add(it) } }

            repo.addAppsWithDefaults(listOf(instagramPkg to "Instagram"), clock.currentTimeMillis())
            engine.initialize()

            repeat(5) {
                engine.onForegroundAppChanged("com.motorola.launcher3")
                engine.onForegroundAppChanged(instagramPkg)
                clock.advanceBoth(300_000L)
                engine.tickNow()
            }

            val fifthBlock = capturedBlocks.last()
            assertTrue(fifthBlock.isDailyLimitExhausted)
            assertEquals("Daily sessions completed. Come back tomorrow.", fifthBlock.titleMessage)
            assertEquals(0, fifthBlock.sessionsRemainingToday)

            engine.onForegroundAppChanged("com.motorola.launcher3")
            engine.onForegroundAppChanged(instagramPkg)
            assertEquals(SessionRunState.IDLE, engine.activeSession.value.state)
            assertEquals("Daily sessions completed. Come back tomorrow.", capturedBlocks.last().titleMessage)

            clock.advanceBoth(15 * 3600_000L)
            engine.onTimeOrDateChanged()

            engine.onForegroundAppChanged(instagramPkg)
            assertEquals(SessionRunState.RUNNING, engine.activeSession.value.state)
            assertEquals(1, engine.activeSession.value.sessionNumberToday)
            assertEquals(5, engine.activeSession.value.sessionsAllowedToday)

            job.cancel()
        }
}
