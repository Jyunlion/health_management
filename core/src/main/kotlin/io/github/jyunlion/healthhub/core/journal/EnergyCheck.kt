package io.github.jyunlion.healthhub.core.journal

import kotlin.math.abs
import kotlin.math.roundToInt

private const val KCAL_PER_PROTEIN = 4
private const val KCAL_PER_CARBS = 4
private const val KCAL_PER_FAT = 9
private const val MIN_GAP = 100
private const val GAP_SHARE = 0.4

fun unlikelyEnergy(energy: Energy?, nutrients: Nutrients): Int? {
    val kcal = energy?.kcal ?: return null
    val (protein, carbs, fat) = nutrients
    if (protein == null || carbs == null || fat == null) return null
    val expected = protein * KCAL_PER_PROTEIN + carbs * KCAL_PER_CARBS + fat * KCAL_PER_FAT
    val allowed = maxOf(MIN_GAP.toDouble(), GAP_SHARE * maxOf(kcal.toDouble(), expected))
    return if (abs(kcal - expected) > allowed) expected.roundToInt() else null
}
