package io.github.ewoc2026.visualroutines

import android.content.pm.PackageManager
import android.os.Build
import android.os.Looper
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Exercise the real entry point, AndroidX scheduling and process-owned files without a device clock change. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [23, 35])
class HistoryExpiryWorkerTest {
    private val app = ApplicationProvider.getApplicationContext<VisualRoutinesApplication>()
    private val dates = File(app.filesDir, "history.json")
    private val settings = File(app.filesDir, "recording.json")
    private val manager get() = WorkManager.getInstance(app)
    private val driver get() = requireNotNull(WorkManagerTestInitHelper.getTestDriver(app))

    @Before fun init() {
        enableSeparateActivityResources()
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
    }

    @After fun close() {
        WorkManagerTestInitHelper.closeWorkDatabase()
    }

    private fun jobs() = manager.getWorkInfosForUniqueWork(HistoryExpiryWorker.NAME).get(5, TimeUnit.SECONDS)

    private fun work() = jobs().single { !it.state.isFinished }

    /** Seed only between checks, with the original local date exactly on each side of the cutoff. */
    private fun seed(): Completion {
        val today = app.historyStore.clock.today()
        fun entry(age: Int) = Completion(UUID.randomUUID().toString(), "routine", HistoryDay(today.epochDay - age))
        val kept = entry(29)
        val policy = RecordingPolicy("routine", false, 30, HistoryDay(today.epochDay - 100))
        settings.writeText(Json.encodeToString(RecordingFile(1, listOf(policy), listOf(entry(30)))))
        dates.writeText(Json.encodeToString(HistoryFile(1, listOf(entry(30), kept))))
        return kept
    }

    private fun assertCleaned(kept: Completion) {
        assertEquals(listOf(kept), Json.decodeFromString<HistoryFile>(dates.readText()).recorded)
        val recording = Json.decodeFromString<RecordingFile>(settings.readText())
        assertTrue(recording.staged.isEmpty())
        assertFalse(recording.policies.single().enabled)
    }

    private fun await(condition: () -> Boolean) {
        val until = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (!condition()) {
            check(System.nanoTime() < until) { "Timed out waiting for expiry" }
            shadowOf(Looper.getMainLooper()).idle()
            Thread.yield()
        }
    }

    @Test fun launchAndForegroundReturnCleanAndRefreshTheSameViewModel() {
        if (Build.VERSION.SDK_INT == 23) {
            // Robolectric 23 does not grant AndroidX Core's own signature permission on install.
            val permission = app.packageName + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
            @Suppress("DEPRECATION")
            assertTrue(permission in app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
                .requestedPermissions.orEmpty())
            shadowOf(app).grantPermissions(permission)
        }
        val first = seed()
        Robolectric.buildActivity(MainActivity::class.java).setup().use { activity ->
            val owner = ViewModelProvider(activity.get())[VisualRoutinesViewModel::class.java]
            fun refreshed(entry: Completion) = !owner.state.progressBusy &&
                owner.state.progress.historySnapshot?.history?.recorded == listOf(entry)
            await { refreshed(first) && jobs().isNotEmpty() }
            assertCleaned(first)
            val id = work().id
            activity.pause().stop()
            val second = seed()
            activity.restart().start().resume()
            await { refreshed(second) }
            assertCleaned(second)
            assertEquals(id, work().id)
        }
    }

    @Test @Config(sdk = [35])
    fun enablingAWindowSchedulesImmediatelyAndSwitchingToUnlimitedCancels() {
        val id = UUID.randomUUID().toString()
        app.routineRepository.createRoutine(id, "Routine", listOf(RoutineStepContent("Done")))
        Robolectric.buildActivity(MainActivity::class.java).setup().use { activity ->
            val state = ViewModelProvider(activity.get())[VisualRoutinesViewModel::class.java].state.awaitProgress()
            if (state.screen == AppScreen.ErrorLogIntroduction) state.completeErrorLogIntroduction(false)
            assertTrue(jobs().isEmpty())
            state.openRoutine(id)
            state.openHistory()
            state.awaitProgress()
            val view = (state.screen as AppScreen.History).view
            fun choose(days: Int?) {
                view.choosePeriod()
                view.select(days)
                view.savePeriod(view.page as HistoryPage.Picker)
                state.awaitProgress()
            }
            choose(30)
            assertEquals(30, view.records!!.policy!!.keepDays)
            await { jobs().any { !it.state.isFinished } }
            val job = work()
            view.pause()
            state.awaitProgress()
            choose(90)
            assertEquals(job.id, work().id)
            choose(null)
            await { jobs().all { it.state.isFinished } }
            assertNull(view.records!!.policy!!.keepDays)
        }
    }

    @Test fun oneDailyJobRunsWithoutAnActivityAndSurvivesAReadFailure() {
        fun schedule() = HistoryExpiryWorker.schedule(app, needed = true).result.get(5, TimeUnit.SECONDS)
        schedule()
        val job = work()
        val day = TimeUnit.DAYS.toMillis(1)
        assertEquals(day, job.initialDelayMillis)
        assertEquals(day, job.periodicityInfo!!.repeatIntervalMillis)
        assertEquals(NetworkType.NOT_REQUIRED, job.constraints.requiredNetworkType)
        schedule()
        assertEquals(job.id, work().id)
        assertEquals(job.nextScheduleTimeMillis, work().nextScheduleTimeMillis)
        assertFalse(dates.exists())
        assertFalse(settings.exists())

        val kept = seed()
        assertEquals(0L, app.historyStore.expiryVersion.value)
        driver.setInitialDelayMet(job.id)
        await { app.historyStore.expiryVersion.value == 1L && work().state == WorkInfo.State.ENQUEUED }
        assertCleaned(kept)

        val before = settings.readBytes()
        dates.writeText("damaged")
        driver.setPeriodDelayMet(job.id)
        await { work().state == WorkInfo.State.ENQUEUED }
        assertEquals("damaged", dates.readText())
        assertArrayEquals(before, settings.readBytes())
        val next = seed()
        driver.setPeriodDelayMet(job.id)
        await { app.historyStore.expiryVersion.value == 2L && work().state == WorkInfo.State.ENQUEUED }
        assertCleaned(next)
        assertEquals(job.id, work().id)
    }

    @Test fun schedulingAddsNoNetworkOrForegroundServicePermission() {
        @Suppress("DEPRECATION")
        val permissions = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty().toSet()
        assertFalse("android.permission.INTERNET" in permissions)
        assertFalse("android.permission.ACCESS_NETWORK_STATE" in permissions)
        assertFalse("android.permission.FOREGROUND_SERVICE" in permissions)
        assertFalse("android.permission.WAKE_LOCK" in permissions)
        assertTrue("android.permission.RECEIVE_BOOT_COMPLETED" in permissions)
    }
}
