package io.github.jyunlion.healthhub.core.product

import io.github.jyunlion.healthhub.core.journal.Energy
import io.github.jyunlion.healthhub.core.journal.EnergyBasis
import io.github.jyunlion.healthhub.core.journal.EntryRules
import io.github.jyunlion.healthhub.core.journal.Nutrients
import kotlin.math.roundToInt

enum class ProductOrigin { SAVED, ONLINE, LABEL_PHOTO, TYPED }

enum class AmountKind { SERVING, PACKAGE, HUNDRED }

enum class SizeUnit { GRAM, MILLILITER }

data class NutritionFacts(
    val kcal: Double? = null,
    val protein: Double? = null,
    val carbs: Double? = null,
    val fat: Double? = null,
) {
    val isEmpty: Boolean get() = listOfNotNull(kcal, protein, carbs, fat).isEmpty()

    fun times(factor: Double) =
        NutritionFacts(kcal?.times(factor), protein?.times(factor), carbs?.times(factor), fat?.times(factor))
}

data class ProductAmount(
    val kind: AmountKind,
    val size: Double?,
    val unit: SizeUnit,
    val energy: Energy?,
    val nutrients: Nutrients,
)

data class ScannedProduct(
    val barcode: String,
    val name: String,
    val origin: ProductOrigin,
    val amounts: List<ProductAmount> = emptyList(),
)

data class PackageLabel(
    val hundred: NutritionFacts = NutritionFacts(),
    val serving: NutritionFacts = NutritionFacts(),
    val servingSize: Double? = null,
    val packageSize: Double? = null,
    val servings: Double? = null,
    val unit: SizeUnit = SizeUnit.GRAM,
) {
    val amounts: List<ProductAmount>
        get() {
            val oneServing = serving.takeUnless(NutritionFacts::isEmpty)
                ?: servingSize?.let { hundred.times(it / HUNDRED) }
            val whole = packageSize?.takeUnless { hundred.isEmpty }?.let { hundred.times(it / HUNDRED) }
                ?: servings?.takeIf { it > 0 && oneServing != null }?.let { oneServing?.times(it) }
            val wholeSize = packageSize ?: servings?.let { count -> servingSize?.times(count) }
            val isOneServing = servings == 1.0 || (servingSize != null && servingSize == wholeSize)
            return listOfNotNull(
                oneServing?.amount(AmountKind.SERVING, servingSize),
                whole?.takeUnless { isOneServing && oneServing != null }?.amount(AmountKind.PACKAGE, wholeSize),
                hundred.amount(AmountKind.HUNDRED, HUNDRED),
            )
        }

    private fun NutritionFacts.amount(kind: AmountKind, size: Double?): ProductAmount? {
        if (isEmpty) return null
        val energy = kcal?.takeIf(Double::isFinite)?.roundToInt()?.takeIf { it in EntryRules.ENERGY_RANGE }
        return ProductAmount(
            kind = kind,
            size = size,
            unit = unit,
            energy = energy?.let { Energy(it, EnergyBasis.LABEL) },
            nutrients = Nutrients(protein.grams(), carbs.grams(), fat.grams()),
        )
    }

    private fun Double?.grams(): Double? =
        this?.takeIf { it in EntryRules.NUTRIENT_RANGE }?.let { (it * TENTHS).roundToInt() / TENTHS }

    private companion object {
        const val HUNDRED = 100.0
        const val TENTHS = 10.0
    }
}

fun barcodeOf(text: String): String? {
    val digits = text.filterNot { it.isWhitespace() || it == '-' }
    if (digits.isEmpty() || !digits.all { it in '0'..'9' }) return null
    val code = when (digits.length) {
        UPC_LENGTH -> "0$digits"
        EAN_LENGTH, SHORT_EAN_LENGTH -> digits
        else -> return null
    }
    val sum = code.reversed().mapIndexed { index, digit -> digit.digitToInt() * if (index % 2 == 0) 1 else 3 }.sum()
    return code.takeIf { sum % 10 == 0 }
}

private const val SHORT_EAN_LENGTH = 8
private const val UPC_LENGTH = 12
private const val EAN_LENGTH = 13
