package io.github.ewoc2026.visualroutines

import android.os.Build
import java.io.File
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

/** Reopen the private documents selected by the packaged XML. Android transport is tested separately. */
@RunWith(RobolectricTestRunner::class)
class HistoryDeviceTransferTest {
    private val f = ProgressFixture()

    private fun includedFiles(): Set<String> = buildSet {
        val modern = Build.VERSION.SDK_INT >= 31
        val rules = if (modern) R.xml.data_extraction_rules else R.xml.backup_rules
        f.context.resources.getXml(rules).use { xml ->
            var section = ""
            while (xml.next() != XmlPullParser.END_DOCUMENT) {
                if (xml.eventType != XmlPullParser.START_TAG) continue
                if (xml.depth == 2) section = xml.name
                if (xml.name != "include" || xml.getAttributeValue(null, "domain") != "file") continue
                if (modern) assertEquals("device-transfer", section)
                else assertEquals("deviceToDeviceTransfer", xml.getAttributeValue(null, "requireFlags"))
                add(xml.getAttributeValue(null, "path"))
            }
        }
    }

    @Test @Config(sdk = [23, 26])
    fun noHistoryOnPlatformsWithoutTransferOnlyRules() {
        assertTrue(includedFiles().isEmpty())
    }

    @Test @Config(sdk = [29, 35])
    fun receivingDateFiltersBothListsAndRetryPreservesTheOriginalDayAndIdentity() = runBlocking {
        val files = f.context.filesDir
        val source = f.open()
        val start = source.start(f.catalog, f.second.id, UUID.randomUUID()).run(f.second)
        val paused = source.save(f.catalog, start, f.marked(f.second)).run(f.second)
        val entries = syntheticHistory(f.first.id, LocalDate.parse("2024-01-31"), LocalDate.parse("2024-02-02")) { 2 }
        val (old, oldPending, retained, pending) = entries
        val permanent = syntheticHistory(f.second.id, LocalDate.parse("2023-01-01"), LocalDate.parse("2023-01-02")) { 1 }.single()
        val policies = listOf(
            RecordingPolicy(f.first.id, false, 30, old.date),
            RecordingPolicy(f.second.id, true, null, permanent.date),
        )
        val recording = RecordingFile(1, policies, listOf(oldPending, retained, pending))
        val history = HistoryFile(1, listOf(old, retained, permanent))
        File(files, "recording.json").writeText(Json.encodeToString(recording))
        File(files, "history.json").writeText(Json.encodeToString(history))
        val clock = TestHistoryClock().apply { on("2024-02-29") }
        assertEquals(HistoryCounts(2, 2), HistoryStore(files, clock).load()!!.records(f.first.id)!!.counts(clock.today()))

        val destination = File(f.context.cacheDir, "receiver")
        val paths = includedFiles()
        assertEquals(setOf("routines.json", "progress.json", "recording.json", "history.json", "user_images/"), paths)
        for (file in files.listFiles().orEmpty().filter { it.isFile && it.name in paths }) {
            file.copyTo(File(destination, file.name))
        }
        clock.on("2024-03-01")
        val progress = f.open(AndroidXAtomicDocumentBackend(ProgressStore.appPrivateFile(destination)))
        val store = HistoryStore(destination, clock)
        val restored = store.load()!!
        assertEquals(recording, restored.recording)
        assertEquals(history, restored.history)
        assertEquals(HistoryCounts(1, 1), restored.records(f.first.id)!!.counts(clock.today()))
        assertEquals(listOf(pending), restored.pending(clock.today()))
        assertEquals(1, restored.routine(f.first.id)!!.month(2024, 2, clock.today()).total)
        assertEquals(RecordingResult.Expired, store.retry(oldPending))
        assertTrue(store.expire(progress::retireFinished))
        assertEquals(RecordingResult.Recorded, store.retry(pending))
        assertEquals(RecordingResult.Recorded, store.retry(pending))
        val reopened = HistoryStore(destination, clock).load()!!
        assertEquals(policies, reopened.recording.policies)
        assertEquals(listOf(retained, permanent, pending), reopened.history!!.recorded)
        assertTrue(reopened.pending(clock.today())!!.isEmpty())
        assertEquals(paused, progress.load(f.catalog).run(f.second))
        assertEquals(recording, HistoryStore(files, clock).load()!!.recording)
    }
}
