package io.github.ewoc2026.visualroutines

import java.io.File
import java.nio.charset.CharacterCodingException
import java.util.UUID
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

internal const val CURRENT_ROUTINE_STORE_FORMAT_VERSION = 4
private const val LEGACY_ROUTINE_STORE_FORMAT_VERSION = 1

@Serializable
internal data class StoredRoutineDocument(
    val formatVersion: Int = CURRENT_ROUTINE_STORE_FORMAT_VERSION,
    val routines: List<StoredRoutine> = emptyList(),
) {
    init {
        require(formatVersion == CURRENT_ROUTINE_STORE_FORMAT_VERSION) {
            "Unsupported routine store formatVersion: $formatVersion"
        }
        require(routines.distinctBy { it.id }.size == routines.size) {
            "Routine ids must be unique."
        }
    }
}

@Serializable
internal data class StoredRoutine(
    val id: String,
    val title: String,
    val steps: List<StoredRoutineStep>,
    val readingLanguage: RoutineReadingLanguage = RoutineReadingLanguage.TalkBackDefault,
) {
    init {
        require(id.isUuidLike()) { "Routine id must be a UUID string." }
        require(title.trim().isNotEmpty()) { "Routine title must not be blank." }
        require(steps.isNotEmpty()) { "Routine must have at least one step." }
        require(steps.distinctBy { it.id }.size == steps.size) {
            "Step ids must be unique inside a routine."
        }
    }
}

@Serializable
internal data class StoredRoutineStep(
    val id: String,
    val instruction: String,
    @SerialName("note")
    val note: String? = null,
    val image: StoredRoutineStepImage? = null,
) {
    init {
        require(id.isUuidLike()) { "Step id must be a UUID string." }
        require(instruction.trim().isNotEmpty()) { "Step instruction must not be blank." }
        require(note == null || note.trim().isNotEmpty()) { "Step note must not be blank." }
    }
}

@Serializable
internal data class StoredRoutineStepImage(
    val source: StoredImageSource,
    val assetId: String,
    val semanticRole: StoredImageSemanticRole,
    val descriptionOverride: String? = null,
) {
    init {
        require(assetId.trim().isNotEmpty()) { "Image asset id must not be blank." }
        require(descriptionOverride == null || descriptionOverride.trim().isNotEmpty()) {
            "Image description override must not be blank."
        }
    }
}

@Serializable
internal enum class StoredImageSource {
    @SerialName("bundled")
    BUNDLED,

    @SerialName("imported")
    IMPORTED,
}

@Serializable
internal enum class StoredImageSemanticRole {
    @SerialName("informative")
    INFORMATIVE,

    @SerialName("redundant")
    REDUNDANT,
}

/** Fixed failure categories; callers must never classify failures by parsing exception text. */
internal enum class RoutineStoreFailureKind(val code: String) {
    Unknown("unknown"),
    Read("read"),
    InvalidDocument("invalid_document"),
    UnsupportedFormat("unsupported_format"),
    Migration("migration"),
}

internal class RoutineStoreException(
    message: String,
    cause: Throwable? = null,
    val kind: RoutineStoreFailureKind = RoutineStoreFailureKind.Unknown,
) : RuntimeException(message, cause) {
    val mayHaveCommitted: Boolean
        get() = (cause as? AtomicDocumentIoException)?.commitOutcome ==
            DocumentCommitOutcome.MAY_HAVE_COMMITTED
}

internal data class RoutineCatalog(
    val routines: List<Routine>,
    val userRoutineIds: Set<String> = emptySet(),
    val userRoutineLoadError: RoutineStoreException? = null,
    val userRoutineDocumentMissing: Boolean = false,
)

internal data class RoutineStepContent(
    val instruction: String,
    val note: String? = null,
    val id: String? = null,
    val image: RoutineStepImage? = null,
)

internal interface RoutineRepository {
    /** Use the same source for fresh lists and for resolving the language of a saved run. */
    val bundledContent: BundledRoutineContentSource

    fun loadCatalog(): RoutineCatalog

    /**
     * Creates one routine using [routineId] as the stable identity of the
     * editor draft. Retrying the same draft updates that identity in place.
     */
    fun createRoutine(routineId: String, title: String, steps: List<RoutineStepContent>,
        readingLanguage: RoutineReadingLanguage = RoutineReadingLanguage.TalkBackDefault): RoutineCatalog
    fun updateRoutine(routineId: String, title: String, steps: List<RoutineStepContent>,
        readingLanguage: RoutineReadingLanguage = RoutineReadingLanguage.TalkBackDefault): RoutineCatalog

    /** A repository without personal storage cannot confirm a correction. */
    fun correctNames(change: RoutineNameChange): RoutineCatalog = throw NameRejected(RoutineNameProblem.Stale)

    fun deleteRoutine(routineId: String): RoutineCatalog
    fun reorderUserRoutines(routineIds: List<String>): RoutineCatalog
}

/**
 * Reports caller-requested catalog loads, outside image bookkeeping and save reconciliation.
 * Wrap the complete application repository so internal reads cannot duplicate save diagnostics.
 */
internal class RoutineLoadLoggingRepository(
    private val delegate: RoutineRepository,
    private val errorLogger: TechnicalErrorLogger,
) : RoutineRepository by delegate {
    override fun loadCatalog(): RoutineCatalog = delegate.loadCatalog().also { catalog ->
        catalog.userRoutineLoadError?.let { error ->
            val failure = error.cause as? AtomicDocumentIoException
            val outcome = failure?.commitOutcome ?: when (error.kind) {
                RoutineStoreFailureKind.InvalidDocument,
                RoutineStoreFailureKind.UnsupportedFormat -> DocumentCommitOutcome.NOT_ATTEMPTED
                else -> null
            }
            errorLogger.routineLoadFailed(error.kind, failure?.operation, outcome)
        }
    }
}

internal class BundledRoutineRepository(override val bundledContent: BundledRoutineContentSource) : RoutineRepository {
    constructor(routines: List<Routine>) : this(EnglishBundledRoutineContentSource(routines))

    private val bundledRoutines get() = bundledContent.current().routines

    override fun loadCatalog(): RoutineCatalog = RoutineCatalog(bundledRoutines)

    override fun createRoutine(
        routineId: String,
        title: String,
        steps: List<RoutineStepContent>,
        readingLanguage: RoutineReadingLanguage,
    ): RoutineCatalog {
        val routine = Routine(
            id = routineId,
            name = title.trim(),
            readingLanguage = readingLanguage,
            steps = steps.mapIndexed { index, step ->
                RoutineStep(
                    id = step.id ?: generatedStepId(routineId, index),
                    instruction = step.instruction.trim(),
                    supportingInstruction = step.note?.trim(),
                    image = step.image?.normalized(),
                )
            },
        )
        return RoutineCatalog(
            routines = listOf(routine) + bundledRoutines,
            userRoutineIds = setOf(routine.id),
        )
    }

    override fun updateRoutine(
        routineId: String,
        title: String,
        steps: List<RoutineStepContent>,
        readingLanguage: RoutineReadingLanguage,
    ): RoutineCatalog = loadCatalog()

    override fun deleteRoutine(routineId: String): RoutineCatalog = loadCatalog()

    override fun reorderUserRoutines(routineIds: List<String>): RoutineCatalog = loadCatalog()
}

internal class JsonRoutineRepository(
    private val store: JsonRoutineStore,
    override val bundledContent: BundledRoutineContentSource,
    private val errorLogger: TechnicalErrorLogger = TechnicalErrorLogger.Disabled,
) : RoutineRepository {
    constructor(
        store: JsonRoutineStore,
        bundledRoutines: List<Routine>,
        errorLogger: TechnicalErrorLogger = TechnicalErrorLogger.Disabled,
    ) : this(store, EnglishBundledRoutineContentSource(bundledRoutines), errorLogger)

    private val bundledRoutines get() = bundledContent.current().routines

    override fun loadCatalog(): RoutineCatalog {
        return try {
            val document = store.loadOrNull()
            if (document == null) {
                RoutineCatalog(bundledRoutines, userRoutineDocumentMissing = true)
            } else {
                catalogFor(document)
            }
        } catch (error: RoutineStoreException) {
            RoutineCatalog(bundledRoutines, userRoutineLoadError = error)
        }
    }

    override fun createRoutine(
        routineId: String,
        title: String,
        steps: List<RoutineStepContent>,
        readingLanguage: RoutineReadingLanguage,
    ): RoutineCatalog {
        if (title.isBlank()) throw NameRejected(RoutineNameProblem.NotVisible)
        val routine = storedRoutine(routineId, title.trim(), steps, readingLanguage)
        val document = updateAndReconcile(
            committedState = { current ->
                current.routines.find { it.id == routine.id } == routine
            },
        ) { current ->
            PersonalRoutineNames.from(current).problem(routineId, title)?.let { throw NameRejected(it) }
            when (val existing = current.routines.find { it.id == routine.id }) {
                null -> current.copy(routines = current.routines + routine)
                routine -> current
                else -> current.copy(
                    routines = current.routines.map { stored ->
                        if (stored.id == existing.id) routine else stored
                    },
                )
            }
        }
        return catalogFor(document)
    }

    override fun updateRoutine(
        routineId: String,
        title: String,
        steps: List<RoutineStepContent>,
        readingLanguage: RoutineReadingLanguage,
    ): RoutineCatalog {
        if (title.isBlank()) throw NameRejected(RoutineNameProblem.NotVisible)
        val updatedRoutine = storedRoutine(routineId, title.trim(), steps, readingLanguage)
        val document = updateAndReconcile(
            committedState = { current ->
                val saved = current.routines.find { it.id == routineId }
                saved == updatedRoutine || saved == updatedRoutine.copy(title = title)
            },
        ) { current ->
            // The document may have disappeared while the editor was open.
            val existing = current.routines.find { it.id == routineId }
                ?: throw RoutineStoreException("The routine to update is no longer available.")
            PersonalRoutineNames.from(current).problem(routineId, title)?.let { throw NameRejected(it) }
            val replacement = if (existing.title == title) updatedRoutine.copy(title = title) else updatedRoutine
            current.copy(
                routines = current.routines.map { stored ->
                    if (stored.id == routineId) replacement else stored
                },
            )
        }
        return catalogFor(document)
    }

    override fun correctNames(change: RoutineNameChange): RoutineCatalog =
        catalogFor(updateAndReconcile(change::isSaved, change::applyTo))

    override fun deleteRoutine(routineId: String): RoutineCatalog {
        val document = updateAndReconcile(
            committedState = { current -> current.routines.none { it.id == routineId } },
        ) { current ->
            if (current.routines.none { it.id == routineId }) {
                throw RoutineStoreException("The selected routine is no longer available.")
            }
            current.copy(routines = current.routines.filterNot { it.id == routineId })
        }
        return catalogFor(document)
    }

    override fun reorderUserRoutines(routineIds: List<String>): RoutineCatalog {
        require(routineIds.distinct().size == routineIds.size) { "Routine order must not contain duplicates." }
        val document = updateAndReconcile(
            committedState = { current -> current.routines.map(StoredRoutine::id) == routineIds },
        ) { current ->
            require(routineIds.toSet() == current.routines.map(StoredRoutine::id).toSet()) {
                "Routine order must contain every user routine exactly once."
            }
            val routinesById = current.routines.associateBy(StoredRoutine::id)
            current.copy(routines = routineIds.map(routinesById::getValue))
        }
        return catalogFor(document)
    }

    private fun updateAndReconcile(
        committedState: (StoredRoutineDocument) -> Boolean,
        transform: (StoredRoutineDocument) -> StoredRoutineDocument,
    ): StoredRoutineDocument {
        return try {
            store.update(transform)
        } catch (error: RoutineStoreException) {
            val failure = error.cause as? AtomicDocumentIoException
            if (!error.mayHaveCommitted) {
                val outcome = when (failure?.commitOutcome) {
                    DocumentCommitOutcome.NOT_ATTEMPTED -> RoutineSaveOutcome.NotAttempted
                    DocumentCommitOutcome.NOT_COMMITTED -> RoutineSaveOutcome.NotCommitted
                    else -> RoutineSaveOutcome.Unknown
                }
                errorLogger.routineSaveFailed(failure?.operation, outcome)
                throw error
            }
            val document = try {
                // A missing file cannot confirm a write, even when deleting the last routine.
                store.loadOrNull()
            } catch (_: RoutineStoreException) {
                errorLogger.routineSaveFailed(failure?.operation, RoutineSaveOutcome.Uncertain)
                throw error
            }
            if (document == null || !committedState(document)) {
                errorLogger.routineSaveFailed(failure?.operation, RoutineSaveOutcome.Uncertain)
                throw error
            }
            errorLogger.routineSaveFailed(failure?.operation, RoutineSaveOutcome.RequestedStateFound)
            document
        }
    }

    private fun catalogFor(document: StoredRoutineDocument): RoutineCatalog {
        val userRoutines = document.routines.map { it.toRoutine() }
        return RoutineCatalog(
            routines = userRoutines + bundledRoutines,
            userRoutineIds = userRoutines.mapTo(mutableSetOf(), Routine::id),
        )
    }
}

/**
 * Reads and writes the user-authored routine document as one app-private JSON
 * file.
 */
internal class JsonRoutineStore(
    private val documentIo: AtomicDocumentIo,
    private val documentDescription: String,
) {
    constructor(file: File) : this(
        documentIo = AtomicDocumentIo(file),
        documentDescription = file.path,
    )

    fun load(): StoredRoutineDocument = loadOrNull() ?: StoredRoutineDocument()

    /** Distinguishes absent data from a valid empty document without changing missing-as-empty reads. */
    fun loadOrNull(): StoredRoutineDocument? {
        return try {
            val currentBytes = documentIo.readOrReplace { existingBytes ->
                val decoded = decodeVersioned(existingBytes)
                if (decoded.requiresMigration) {
                    encodeValidated(decoded.document)
                } else {
                    null
                }
            }
            currentBytes?.let { decodeVersioned(it).document }
        } catch (error: AtomicDocumentIoException) {
            // A standalone load writes only when a recognized document needs migration.
            val kind = if (error.operation == DocumentIoOperation.READ) {
                RoutineStoreFailureKind.Read
            } else {
                RoutineStoreFailureKind.Migration
            }
            throw RoutineStoreException("Could not read routine store: $documentDescription", error, kind)
        }
    }

    /**
     * Applies one JSON-specific mutation inside the document I/O boundary's
     * serialized read-modify-write operation. A current document is not
     * rewritten when [transform] returns equal content.
     */
    fun update(transform: (StoredRoutineDocument) -> StoredRoutineDocument): StoredRoutineDocument {
        try {
            val committedBytes = documentIo.readOrReplace { existingBytes ->
                val decoded = decodeVersioned(existingBytes)
                val replacement = transform(decoded.document)
                if (!decoded.requiresMigration && replacement == decoded.document) {
                    null
                } else {
                    encodeValidated(replacement)
                }
            }
            return decodeVersioned(committedBytes).document
        } catch (error: AtomicDocumentIoException) {
            throw RoutineStoreException("Could not update routine store: $documentDescription", error)
        }
    }

    private fun decodeVersioned(bytes: ByteArray?): DecodedRoutineDocument {
        if (bytes == null) {
            return DecodedRoutineDocument(StoredRoutineDocument(), requiresMigration = false)
        }
        return try {
            val encoded = bytes.decodeToString(throwOnInvalidSequence = true)
            val formatVersion = routineStoreHeaderJson
                .decodeFromString<StoredRoutineDocumentHeader>(encoded)
                .formatVersion
            when (formatVersion) {
                LEGACY_ROUTINE_STORE_FORMAT_VERSION -> DecodedRoutineDocument(
                    document = routineStoreJson
                        .decodeFromString<StoredRoutineDocumentV1>(encoded)
                        .migrateToCurrent(),
                    requiresMigration = true,
                )
                2 -> DecodedRoutineDocument(
                    document = routineStoreJson.decodeFromString<StoredRoutineDocumentV2>(encoded).let {
                        StoredRoutineDocument(routines = it.routines)
                    },
                    requiresMigration = true,
                )
                3 -> DecodedRoutineDocument(
                    document = routineStoreJson.decodeFromString<StoredRoutineDocumentV3>(encoded).let {
                        StoredRoutineDocument(routines = it.routines)
                    },
                    requiresMigration = true,
                )
                CURRENT_ROUTINE_STORE_FORMAT_VERSION -> DecodedRoutineDocument(
                    document = routineStoreJson.decodeFromString<StoredRoutineDocument>(encoded),
                    requiresMigration = false,
                )
                else -> throw RoutineStoreException(
                    "Unsupported routine store formatVersion $formatVersion: $documentDescription",
                    kind = RoutineStoreFailureKind.UnsupportedFormat,
                )
            }
        } catch (error: CharacterCodingException) {
            throw RoutineStoreException(
                "Invalid routine store UTF-8: $documentDescription", error, RoutineStoreFailureKind.InvalidDocument,
            )
        } catch (error: SerializationException) {
            throw RoutineStoreException(
                "Invalid routine store JSON: $documentDescription", error, RoutineStoreFailureKind.InvalidDocument,
            )
        } catch (error: IllegalArgumentException) {
            throw RoutineStoreException(
                "Invalid routine store: $documentDescription", error, RoutineStoreFailureKind.InvalidDocument,
            )
        }
    }

    private fun encodeValidated(document: StoredRoutineDocument): ByteArray {
        val bytes = routineStoreJson
            .encodeToString(StoredRoutineDocument.serializer(), document)
            .encodeToByteArray()
        val validated = decodeVersioned(bytes)
        check(!validated.requiresMigration)
        check(validated.document == document)
        return bytes
    }

    companion object {
        const val FILE_NAME = "routines.json"

        fun appPrivateFile(filesDir: File): File = File(filesDir, FILE_NAME)
    }
}

private val routineStoreJson = Json {
    prettyPrint = true
    encodeDefaults = true
    explicitNulls = false
}

private val routineStoreHeaderJson = Json {
    ignoreUnknownKeys = true
}

private data class DecodedRoutineDocument(
    val document: StoredRoutineDocument,
    val requiresMigration: Boolean,
)

@Serializable
private data class StoredRoutineDocumentHeader(
    val formatVersion: Int,
)

@Serializable
private data class StoredRoutineDocumentV2(
    val formatVersion: Int,
    val routines: List<StoredRoutine> = emptyList(),
) {
    init {
        require(formatVersion == 2)
        require(routines.distinctBy { it.id }.size == routines.size)
        require(routines.all { it.readingLanguage == RoutineReadingLanguage.TalkBackDefault })
        require(routines.flatMap { it.steps }.all { it.image == null || it.image.source == StoredImageSource.BUNDLED })
    }
}

@Serializable
private data class StoredRoutineDocumentV3(
    val formatVersion: Int,
    val routines: List<StoredRoutine> = emptyList(),
) {
    init {
        require(formatVersion == 3)
        require(routines.distinctBy { it.id }.size == routines.size)
        require(routines.all { it.readingLanguage == RoutineReadingLanguage.TalkBackDefault })
    }
}

@Serializable
private data class StoredRoutineDocumentV1(
    val formatVersion: Int,
    val routines: List<StoredRoutineV1> = emptyList(),
) {
    init {
        require(formatVersion == LEGACY_ROUTINE_STORE_FORMAT_VERSION) {
            "Unsupported legacy routine store formatVersion: $formatVersion"
        }
        require(routines.distinctBy { it.id }.size == routines.size) {
            "Routine ids must be unique."
        }
    }
}

@Serializable
private data class StoredRoutineV1(
    val id: String,
    val title: String,
    val steps: List<StoredRoutineStepV1>,
) {
    init {
        require(id.isUuidLike()) { "Routine id must be a UUID string." }
        require(title.trim().isNotEmpty()) { "Routine title must not be blank." }
        require(steps.isNotEmpty()) { "Routine must have at least one step." }
        require(steps.distinctBy { it.id }.size == steps.size) {
            "Step ids must be unique inside a routine."
        }
    }
}

@Serializable
private data class StoredRoutineStepV1(
    val id: String,
    val instruction: String,
    @SerialName("note")
    val note: String? = null,
) {
    init {
        require(id.isUuidLike()) { "Step id must be a UUID string." }
        require(instruction.trim().isNotEmpty()) { "Step instruction must not be blank." }
        require(note == null || note.trim().isNotEmpty()) { "Step note must not be blank." }
    }
}

private val uuidPattern = Regex(
    "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$",
)

private fun String.isUuidLike(): Boolean = uuidPattern.matches(this)

/** Preserve step IDs and image metadata when converting a draft into the stored representation. */
internal fun storedRoutine(
    routineId: String,
    title: String,
    steps: List<RoutineStepContent>,
    readingLanguage: RoutineReadingLanguage,
) = StoredRoutine(
    id = routineId,
    title = title,
    readingLanguage = readingLanguage,
    steps = steps.mapIndexed { index, step ->
        StoredRoutineStep(
            id = step.id ?: generatedStepId(routineId, index),
            instruction = step.instruction.trim(),
            note = step.note?.trim(),
            image = step.image?.normalized()?.toStoredImage(),
        )
    },
)

private fun generatedStepId(routineId: String, index: Int): String {
    return UUID.nameUUIDFromBytes("$routineId:step:$index".encodeToByteArray()).toString()
}

private fun StoredRoutineDocumentV1.migrateToCurrent(): StoredRoutineDocument {
    return StoredRoutineDocument(
        routines = routines.map { routine ->
            StoredRoutine(
                id = routine.id,
                title = routine.title,
                steps = routine.steps.map { step ->
                    StoredRoutineStep(
                        id = step.id,
                        instruction = step.instruction,
                        note = step.note,
                        image = null,
                    )
                },
            )
        },
    )
}

private fun StoredRoutine.toRoutine(): Routine {
    return Routine(
        id = id,
        name = title,
        readingLanguage = readingLanguage,
        steps = steps.map { it.toRoutineStep() },
    )
}

private fun StoredRoutineStep.toRoutineStep(): RoutineStep {
    return RoutineStep(
        id = id,
        instruction = instruction,
        supportingInstruction = note,
        image = image?.toRoutineImage(),
    )
}

private fun StoredRoutineStepImage.toRoutineImage(): RoutineStepImage {
    return RoutineStepImage(
        source = when (source) {
            StoredImageSource.BUNDLED -> RoutineImageSource.BUNDLED
            StoredImageSource.IMPORTED -> RoutineImageSource.IMPORTED
        },
        assetId = assetId,
        semanticRole = when (semanticRole) {
            StoredImageSemanticRole.INFORMATIVE -> RoutineImageSemanticRole.INFORMATIVE
            StoredImageSemanticRole.REDUNDANT -> RoutineImageSemanticRole.REDUNDANT
        },
        descriptionOverride = descriptionOverride,
    )
}

private fun RoutineStepImage.toStoredImage(): StoredRoutineStepImage {
    return StoredRoutineStepImage(
        source = when (source) {
            RoutineImageSource.BUNDLED -> StoredImageSource.BUNDLED
            RoutineImageSource.IMPORTED -> StoredImageSource.IMPORTED
        },
        assetId = assetId,
        semanticRole = when (semanticRole) {
            RoutineImageSemanticRole.INFORMATIVE -> StoredImageSemanticRole.INFORMATIVE
            RoutineImageSemanticRole.REDUNDANT -> StoredImageSemanticRole.REDUNDANT
        },
        descriptionOverride = descriptionOverride,
    )
}

private fun RoutineStepImage.normalized(): RoutineStepImage {
    return copy(
        assetId = assetId.trim(),
        descriptionOverride = descriptionOverride?.trim(),
    )
}
