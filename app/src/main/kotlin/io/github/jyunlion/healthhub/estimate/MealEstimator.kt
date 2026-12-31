package io.github.jyunlion.healthhub.estimate

import io.github.jyunlion.healthhub.core.journal.Nutrients
import io.github.jyunlion.healthhub.core.product.PackageLabel

class MealInput(val text: String, val photo: ByteArray? = null, val isLabel: Boolean = false)

data class MealEstimate(
    val name: String,
    val kcal: Int,
    val range: IntRange?,
    val nutrients: Nutrients,
    val assumptions: String,
)

enum class EstimateError {
    OFFLINE,
    KEY_REJECTED,
    NO_CREDIT,
    NOT_ALLOWED,
    RATE_LIMITED,
    SERVER,
    REFUSED,
    NOT_FOOD,
    NOT_LABEL,
    UNREADABLE_ANSWER,
    UNREADABLE_PHOTO,
    NOT_STORED,
}

sealed interface EstimateResult {
    data class Estimated(val estimate: MealEstimate) : EstimateResult
    data class LabelRead(val name: String, val label: PackageLabel) : EstimateResult
    data class Failed(val error: EstimateError) : EstimateResult
}

interface MealEstimator {
    suspend fun check(apiKey: String): EstimateError?

    suspend fun estimate(apiKey: String, input: MealInput): EstimateResult
}
