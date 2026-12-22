package io.github.ewoc2026.visualroutines

import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import java.io.StringReader
import java.io.StringWriter
import java.util.UUID

/** An imported run gets its own identity, just like a fresh start. */
internal data class SavedRun(val runId: UUID, val revision: Long, val session: ActiveSession)

/** A pending ID reserves its slot. After import the digest authorizes cleanup of that exact source only. */
internal data class LegacyReference(val digest: String, val pendingId: String? = null)

/** The committed collection contains only durable progress, including currently unresolvable runs. */
internal data class ProgressDocument(
    val runs: Map<String, SavedRun> = emptyMap(),
    val legacy: LegacyReference? = null,
)

/**
 * Private version 1 format. Read fields as a stream so duplicate names and
 * repeated marks cannot collapse into a map before validation.
 */
internal object ProgressJson {
    private const val VERSION = 1

    fun encode(document: ProgressDocument): ByteArray {
        val text = StringWriter()
        JsonWriter(text).use { writer ->
            writer.beginObject()
            writer.name("formatVersion").value(VERSION.toLong())
            document.legacy?.let {
                writer.name("legacyDigest").value(it.digest)
                it.pendingId?.let { id -> writer.name("pendingLegacyId").value(id) }
            }
            writer.name("runs").beginArray()
            document.runs.values.forEach { run ->
                val session = run.session
                writer.beginObject()
                writer.name("routineId").value(session.routineId)
                writer.name("runId").value(run.runId.toString())
                writer.name("revision").value(run.revision)
                writer.name("currentStepId").value(session.currentStepId)
                session.bundledContentLanguage?.let { writer.name("bundledContentLanguage").value(it) }
                if (session.awaitingRecordingChoice) writer.name("awaitingRecordingChoice").value(true)
                writer.name("doneStepIds").marks(session, StepStatus.DONE)
                writer.name("skippedStepIds").marks(session, StepStatus.SKIPPED)
                writer.endObject()
            }
            writer.endArray()
            writer.endObject()
        }
        return text.toString().encodeToByteArray(throwOnInvalidSequence = true)
    }

    private fun JsonWriter.marks(session: ActiveSession, status: StepStatus) {
        beginArray()
        session.statuses.forEach { (id, mark) -> if (mark == status) value(id) }
        endArray()
    }

    fun decode(bytes: ByteArray): ProgressDocument {
        val text = bytes.decodeToString(throwOnInvalidSequence = true)
        return JsonReader(StringReader(text)).use { reader ->
            var version: Long? = null
            var digest: String? = null
            var pendingId: String? = null
            val runs = mutableMapOf<String, SavedRun>()
            val identities = mutableSetOf<UUID>()
            val fields = reader.fields { name ->
                when (name) {
                    "formatVersion" -> version = reader.number()
                    "legacyDigest" -> digest = reader.id()
                    "pendingLegacyId" -> pendingId = reader.id()
                    "runs" -> {
                        reader.beginArray()
                        while (reader.hasNext()) {
                            val run = reader.runRecord()
                            require(identities.add(run.runId))
                            require(runs.put(run.session.routineId, run) == null)
                        }
                        reader.endArray()
                    }
                    else -> throw IllegalArgumentException()
                }
            }
            require(reader.peek() == JsonToken.END_DOCUMENT)
            require(version == VERSION.toLong() && "runs" in fields)
            require(pendingId == null || (digest != null && pendingId !in runs))
            val legacy = digest?.let {
                require(it.matches(Regex("[0-9a-f]{64}")))
                LegacyReference(it, pendingId)
            }
            ProgressDocument(runs, legacy)
        }
    }

    private fun JsonReader.runRecord(): SavedRun {
        var routine: String? = null
        var token: UUID? = null
        var revision: Long? = null
        var step: String? = null
        var language: String? = null
        var choice = false
        val marks = mutableMapOf<String, StepStatus>()
        val fields = fields { name ->
            when (name) {
                "routineId" -> routine = id()
                "runId" -> {
                    val raw = id()
                    token = UUID.fromString(raw).also { require(it.toString() == raw) }
                }
                "revision" -> revision = number()
                "currentStepId" -> step = id()
                "bundledContentLanguage" -> language = id()
                "awaitingRecordingChoice" -> {
                    require(peek() == JsonToken.BOOLEAN && nextBoolean())
                    choice = true
                }
                "doneStepIds", "skippedStepIds" -> {
                    val status = if (name == "doneStepIds") StepStatus.DONE else StepStatus.SKIPPED
                    beginArray()
                    while (hasNext()) require(marks.put(id(), status) == null)
                    endArray()
                }
                else -> throw IllegalArgumentException()
            }
        }
        require("doneStepIds" in fields && "skippedStepIds" in fields)
        return SavedRun(
            requireNotNull(token),
            requireNotNull(revision),
            ActiveSession(requireNotNull(routine), requireNotNull(step), marks, language, choice),
        )
    }

    private inline fun JsonReader.fields(read: (String) -> Unit): Set<String> {
        val seen = mutableSetOf<String>()
        beginObject()
        while (hasNext()) {
            val name = nextName()
            require(seen.add(name))
            read(name)
        }
        endObject()
        return seen
    }

    private fun JsonReader.id(): String {
        require(peek() == JsonToken.STRING)
        return nextString().also {
            require(it.isNotBlank())
            // Reject unpaired surrogates, including those introduced by JSON escapes.
            it.encodeToByteArray(throwOnInvalidSequence = true)
        }
    }

    private fun JsonReader.number(): Long {
        require(peek() == JsonToken.NUMBER)
        return nextString().toLong().also { require(it > 0) }
    }
}
