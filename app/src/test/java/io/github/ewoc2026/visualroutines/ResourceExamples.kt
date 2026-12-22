package io.github.ewoc2026.visualroutines

import android.content.Context
import androidx.test.core.app.ApplicationProvider

/** Loads the packaged examples for tests that exercise Android resource resolution. */
internal fun resourceExamples(): List<Routine> =
    BundledRoutines.load(ApplicationProvider.getApplicationContext<Context>().resources)

/** Keeps isolated screen tests independent of the application's persistent user data. */
internal fun resourceExampleRepository(): RoutineRepository = BundledRoutineRepository(
    ApplicationProvider.getApplicationContext<VisualRoutinesApplication>().bundledRoutineContent,
)
