package io.github.ewoc2026.visualroutines

import android.content.res.Resources
import androidx.annotation.StringRes

/**
 * Published step IDs are persistence keys, even when their suffix looks like a position.
 * Keep each ID with its action when rewording or moving it; new actions need unused IDs.
 */
internal object BundledRoutines {
    /** Resolves one catalog from the caller's resources; it does not alter saved routines or progress. */
    fun load(resources: Resources): List<Routine> {
        fun step(id: String, @StringRes instruction: Int, image: RoutineStepImage? = null) =
            RoutineStep(id, resources.getString(instruction), image = image)

        fun image(assetId: String, role: RoutineImageSemanticRole, descriptionOverride: String? = null) =
            RoutineStepImage(RoutineImageSource.BUNDLED, assetId, role, descriptionOverride)

        return listOf(
            Routine(
                id = "change-bed-linen",
                name = resources.getString(R.string.example_bed_linen_name),
                steps = listOf(
                    step("change-bed-linen-step-1", R.string.example_bed_linen_remove_bedspread),
                    step(
                        "change-bed-linen-step-2", R.string.example_bed_linen_remove_duvet,
                        image("bed-linen-remove-duvet-cover", RoutineImageSemanticRole.INFORMATIVE),
                    ),
                    step("change-bed-linen-step-3", R.string.example_bed_linen_remove_pillow),
                    step(
                        "change-bed-linen-step-4", R.string.example_bed_linen_remove_sheet,
                        image(
                            "bed-linen-remove-sheet", RoutineImageSemanticRole.INFORMATIVE,
                            resources.getString(R.string.example_bed_linen_remove_sheet_description),
                        ),
                    ),
                    step("change-bed-linen-step-5", R.string.example_bed_linen_collect_laundry),
                    step("change-bed-linen-step-6", R.string.example_bed_linen_fit_sheet),
                    step("change-bed-linen-step-7", R.string.example_bed_linen_insert_pillow),
                    step(
                        "change-bed-linen-step-8", R.string.example_bed_linen_insert_duvet,
                        image("bed-linen-insert-duvet-cover", RoutineImageSemanticRole.INFORMATIVE),
                    ),
                    step(
                        "change-bed-linen-step-9", R.string.example_bed_linen_finish,
                        image("bed-linen-finish-with-bedspread", RoutineImageSemanticRole.REDUNDANT),
                    ),
                ),
            ),
            Routine(
                id = "prepare-for-exercise",
                name = resources.getString(R.string.example_exercise_name),
                steps = listOf(
                    step("prepare-for-exercise-step-1", R.string.example_exercise_change_clothes),
                    step("prepare-for-exercise-step-2", R.string.example_exercise_fill_bottle),
                    step("prepare-for-exercise-step-3", R.string.example_exercise_place_towel_and_fan),
                    step("prepare-for-exercise-step-4", R.string.example_exercise_put_on_heart_rate_strap),
                    step("prepare-for-exercise-step-5", R.string.example_exercise_turn_on_equipment),
                    step("prepare-for-exercise-step-6", R.string.example_exercise_open_workout_app),
                    step("prepare-for-exercise-step-7", R.string.example_exercise_check_connections),
                    step("prepare-for-exercise-step-8", R.string.example_exercise_start_workout),
                ),
            ),
            Routine(
                id = "clean-a-room",
                name = resources.getString(R.string.example_room_name),
                steps = listOf(
                    step("clean-a-room-step-1", R.string.example_room_put_items_back),
                    step("clean-a-room-step-2", R.string.example_room_clear_floor),
                    step("clean-a-room-step-3", R.string.example_room_get_cloth_and_cleaner),
                    step("clean-a-room-step-4", R.string.example_room_wipe_surfaces),
                    step("clean-a-room-step-5", R.string.example_room_put_cloth_and_cleaner_away),
                    step("clean-a-room-step-6", R.string.example_room_get_vacuum_cleaner),
                    step("clean-a-room-step-7", R.string.example_room_vacuum_floor),
                    step("clean-a-room-step-8", R.string.example_room_put_vacuum_cleaner_away),
                ),
            ),
            Routine(
                id = "chickpea-salad-bowl",
                name = resources.getString(R.string.example_salad_name),
                steps = listOf(
                    step("chickpea-salad-bowl-step-1", R.string.example_salad_place_bowl),
                    step("chickpea-salad-bowl-step-2", R.string.example_salad_get_chickpeas),
                    step("chickpea-salad-bowl-step-3", R.string.example_salad_open_chickpeas),
                    step("chickpea-salad-bowl-step-4", R.string.example_salad_rinse_chickpeas),
                    step("chickpea-salad-bowl-step-5", R.string.example_salad_add_chickpeas),
                    step("chickpea-salad-bowl-step-6", R.string.example_salad_add_salad),
                    step("chickpea-salad-bowl-step-7", R.string.example_salad_add_dressing),
                    step("chickpea-salad-bowl-step-8", R.string.example_salad_mix),
                    step("chickpea-salad-bowl-step-9", R.string.example_salad_put_ingredients_away),
                    step("chickpea-salad-bowl-step-10", R.string.example_salad_eat),
                ),
            ),
        )
    }
}
