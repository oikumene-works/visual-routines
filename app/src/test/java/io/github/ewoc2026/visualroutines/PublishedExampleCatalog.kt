package io.github.ewoc2026.visualroutines

/** Frozen English 0.3.0 catalog for persistence compatibility and resource-migration checks. */
internal object PublishedExampleCatalog {
    val all: List<Routine> = listOf(
        Routine(
            id = "prepare-for-exercise",
            name = "Prepare for exercise",
            steps = listOf(
                RoutineStep("prepare-for-exercise-step-1", "Change into workout clothes."),
                RoutineStep("prepare-for-exercise-step-2", "Fill the water bottle."),
                RoutineStep("prepare-for-exercise-step-3", "Put the towel and fan in place."),
                RoutineStep("prepare-for-exercise-step-4", "Put on the heart rate strap."),
                RoutineStep("prepare-for-exercise-step-5", "Turn on the exercise equipment."),
                RoutineStep("prepare-for-exercise-step-6", "Open the workout app."),
                RoutineStep("prepare-for-exercise-step-7", "Check the device connections."),
                RoutineStep("prepare-for-exercise-step-8", "Start the workout."),
            ),
        ),
        Routine(
            id = "clean-a-room",
            name = "Clean a room",
            steps = listOf(
                RoutineStep("clean-a-room-step-1", "Put misplaced items back where they belong."),
                RoutineStep("clean-a-room-step-2", "Clear the floor for vacuuming."),
                RoutineStep("clean-a-room-step-3", "Get a cloth and surface cleaner."),
                RoutineStep("clean-a-room-step-4", "Wipe the surfaces."),
                RoutineStep("clean-a-room-step-5", "Put the cloth and cleaner away."),
                RoutineStep("clean-a-room-step-6", "Get the vacuum cleaner."),
                RoutineStep("clean-a-room-step-7", "Vacuum the floor."),
                RoutineStep("clean-a-room-step-8", "Put the vacuum cleaner away."),
            ),
        ),
        Routine(
            id = "chickpea-salad-bowl",
            name = "Chickpea salad bowl",
            steps = listOf(
                RoutineStep("chickpea-salad-bowl-step-1", "Put a bowl on the counter."),
                RoutineStep("chickpea-salad-bowl-step-2", "Get the chickpea container."),
                RoutineStep("chickpea-salad-bowl-step-3", "Open the chickpea container."),
                RoutineStep("chickpea-salad-bowl-step-4", "Drain and rinse the chickpeas."),
                RoutineStep("chickpea-salad-bowl-step-5", "Add the chickpeas to the bowl."),
                RoutineStep("chickpea-salad-bowl-step-6", "Add ready salad to the bowl."),
                RoutineStep("chickpea-salad-bowl-step-7", "Add dressing to the bowl."),
                RoutineStep("chickpea-salad-bowl-step-8", "Mix the salad."),
                RoutineStep("chickpea-salad-bowl-step-9", "Put away the remaining ingredients."),
                RoutineStep("chickpea-salad-bowl-step-10", "Eat the salad."),
            ),
        ),
    )
}
