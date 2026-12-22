package io.github.ewoc2026.visualroutines

import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProgressDocumentTest {
    private val f = ProgressFixture()
    private val catalog = f.catalog
    private val id = f.first.id
    private val cursor = f.first.steps.first().id
    private val record = """{"runId":"b9268091-f06b-44dd-9822-ceb26e543cd8","routineId":"$id","revision":1,
        "currentStepId":"$cursor","doneStepIds":["$cursor"],"skippedStepIds":[],"bundledContentLanguage":"en"}"""

    private fun document(records: String = record) = """{"formatVersion":1,"runs":[$records]}"""

    @Test
    @Config(sdk = [23, 35])
    fun malformedOrUnsupportedDocumentsFailClosedOnReadAndWrite() = runBlocking {
        val valid = document()
        f.file.writeText(valid)
        val run = f.open().load(catalog).run(f.first)
        val digest = "a".repeat(64)
        val invalid = listOf(
            "", "{}", "[]", valid.dropLast(2), "$valid$valid",
            valid.replace("formatVersion", "unknownVersion"),
            valid.replace("\"formatVersion\":1", "\"formatVersion\":2"),
            valid.replace("\"formatVersion\":1", "\"formatVersion\":\"1\""),
            valid.replace("\"runs\":", "\"runs\":[],\"runs\":"),
            valid.replace("\"revision\":1", "\"revision\":1,\"revision\":1"),
            valid.replace("\"revision\":1", "\"revision\":0"),
            valid.replace("\"revision\":1", "\"revision\":1.5"),
            valid.replace("\"revision\":1", "\"revision\":9223372036854775808"),
            valid.replace("currentStepId", "unknown"),
            valid.replace("\"currentStepId\":\"$cursor\"", "\"currentStepId\":42"),
            valid.replace("\"currentStepId\":\"$cursor\"", "\"currentStepId\":\"\\ud800\""),
            valid.replace("\"doneStepIds\":[\"$cursor\"]", "\"doneStepIds\":[\"$cursor\",\"$cursor\"]"),
            valid.replace("\"skippedStepIds\":[]", "\"skippedStepIds\":[\"$cursor\"]"),
            valid.replace("\"runs\":", "\"pendingLegacyId\":\"$id\",\"runs\":"),
            valid.replace("\"runs\":", "\"legacyDigest\":\"$digest\",\"pendingLegacyId\":\"$id\",\"runs\":"),
            document("$record,$record"),
            document(record + "," + record.replace(id, f.second.id)),
            document(record + "," + record.replace("b9268091", "b9268092")),
        ).map { it.encodeToByteArray() } + listOf(byteArrayOf(0xc3.toByte(), 0x28))
        f.seedIds(f.second)
        val legacy = f.preferences.all
        for ((i, bytes) in invalid.withIndex()) {
            f.file.writeBytes(bytes)
            assertEquals("invalid file $i", ProgressResult.Failure.InvalidData, f.open().load(catalog))
            assertEquals(ProgressResult.Failure.InvalidData, f.open().remove(catalog, run))
            assertEquals(ProgressResult.Failure.InvalidData, f.open().start(catalog, f.second.id, UUID.randomUUID()))
            assertArrayEquals(bytes, f.file.readBytes())
            assertEquals(legacy, f.preferences.all)
        }
    }

    @Test fun unresolvedStepOrLanguageIsPreservedAcrossAnUnrelatedWrite() = runBlocking {
        for (invalid in listOf(
            record.replace("\"currentStepId\":\"$cursor\"", "\"currentStepId\":\"missing\""),
            record.replace("\"doneStepIds\":[\"$cursor\"]", "\"doneStepIds\":[\"missing\"]"),
            record.replace("\"en\"", "\"sv\""),
        )) {
            f.file.writeText(document(invalid))
            val old = ProgressJson.decode(f.file.readBytes()).runs.getValue(id)
            val state = f.open().load(catalog).verified()
            assertTrue(state.runs.isEmpty())
            assertEquals(setOf(id), state.unavailable)
            assertEquals(ProgressResult.Failure.Unavailable, f.open().remove(catalog, old))
            val other = f.open().start(catalog, f.second.id, UUID.randomUUID()).run(f.second)
            assertEquals(mapOf(f.second.id to other), f.open().load(catalog).verified().runs)
            assertEquals(old, ProgressJson.decode(f.file.readBytes()).runs[id])
        }
    }
}
