package io.github.ewoc2026.visualroutines

import android.annotation.SuppressLint
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import java.util.Locale

/**
 * One bundled image whose stable asset id is independent of Android resource
 * names and build-specific resource ids.
 */
internal data class BundledImageAsset(
    val assetId: String,
    val drawableResourceId: Int,
    val nameResourceId: Int,
    val defaultDescriptionResourceId: Int,
)

/**
 * A reading-only translation does not declare an Android interface locale.
 * Resolve its descriptions directly, without changing the chooser or TalkBack default.
 */
@SuppressLint("AppBundleLocaleChanges")
@Composable
internal fun BundledImageAsset.descriptionFor(language: RoutineReadingLanguage): String {
    language.standaloneDescriptions?.let { return stringResource(it.getValue(assetId)) }
    val tag = language.languageTag ?: return stringResource(defaultDescriptionResourceId)
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val resources = remember(context, config, tag) {
        context.createConfigurationContext(Configuration(config).apply {
            setLocale(Locale.forLanguageTag(tag))
        }).resources
    }
    return resources.getString(defaultDescriptionResourceId)
}

/**
 * The bounded offline image library. Unknown references intentionally resolve
 * to `null` so callers can keep the complete text-only step.
 */
internal object BundledImageLibrary {
    val all: List<BundledImageAsset> = listOf(
        BundledImageAsset(
            assetId = "bed-linen-remove-sheet",
            drawableResourceId = R.drawable.bed_linen_remove_sheet,
            nameResourceId = R.string.bundled_image_remove_sheet_name,
            defaultDescriptionResourceId = R.string.bundled_image_remove_sheet_description,
        ),
        BundledImageAsset(
            assetId = "bed-linen-remove-duvet-cover",
            drawableResourceId = R.drawable.bed_linen_remove_duvet_cover,
            nameResourceId = R.string.bundled_image_remove_duvet_cover_name,
            defaultDescriptionResourceId = R.string.bundled_image_remove_duvet_cover_description,
        ),
        BundledImageAsset(
            assetId = "bed-linen-insert-duvet-cover",
            drawableResourceId = R.drawable.bed_linen_insert_duvet_cover,
            nameResourceId = R.string.bundled_image_insert_duvet_cover_name,
            defaultDescriptionResourceId = R.string.bundled_image_insert_duvet_cover_description,
        ),
        BundledImageAsset(
            assetId = "bed-linen-finish-with-bedspread",
            drawableResourceId = R.drawable.bed_linen_finish_with_bedspread,
            nameResourceId = R.string.bundled_image_finish_with_bedspread_name,
            defaultDescriptionResourceId = R.string.bundled_image_finish_with_bedspread_description,
        ),
        BundledImageAsset(
            assetId = "everyday-payment-card",
            drawableResourceId = R.drawable.everyday_payment_card,
            nameResourceId = R.string.bundled_image_payment_card_name,
            defaultDescriptionResourceId = R.string.bundled_image_payment_card_description,
        ),
        BundledImageAsset(
            assetId = "everyday-keys",
            drawableResourceId = R.drawable.everyday_keys,
            nameResourceId = R.string.bundled_image_keys_name,
            defaultDescriptionResourceId = R.string.bundled_image_keys_description,
        ),
        BundledImageAsset(
            assetId = "everyday-phone",
            drawableResourceId = R.drawable.everyday_phone,
            nameResourceId = R.string.bundled_image_phone_name,
            defaultDescriptionResourceId = R.string.bundled_image_phone_description,
        ),
        BundledImageAsset(
            assetId = "everyday-water-bottle",
            drawableResourceId = R.drawable.everyday_water_bottle,
            nameResourceId = R.string.bundled_image_water_bottle_name,
            defaultDescriptionResourceId = R.string.bundled_image_water_bottle_description,
        ),
        BundledImageAsset(
            assetId = "everyday-toothbrush",
            drawableResourceId = R.drawable.everyday_toothbrush,
            nameResourceId = R.string.bundled_image_toothbrush_name,
            defaultDescriptionResourceId = R.string.bundled_image_toothbrush_description,
        ),
        BundledImageAsset(
            assetId = "everyday-wallet",
            drawableResourceId = R.drawable.everyday_wallet,
            nameResourceId = R.string.bundled_image_wallet_name,
            defaultDescriptionResourceId = R.string.bundled_image_wallet_description,
        ),
        BundledImageAsset(
            assetId = "everyday-handbag",
            drawableResourceId = R.drawable.everyday_handbag,
            nameResourceId = R.string.bundled_image_handbag_name,
            defaultDescriptionResourceId = R.string.bundled_image_handbag_description,
        ),
    )

    private val assetsById = all.associateBy(BundledImageAsset::assetId)

    fun resolve(image: RoutineStepImage?): BundledImageAsset? {
        return image
            ?.takeIf { it.source == RoutineImageSource.BUNDLED }
            ?.let { assetsById[it.assetId] }
    }

    fun resolve(assetId: String): BundledImageAsset? = assetsById[assetId]
}
