package io.github.jyunlion.healthhub.core.journal

val ENERGY_REFERENCE_RANGE = 1_200..6_000

fun energyReference(typed: String): Int? = typed.toIntOrNull()?.takeIf { it in ENERGY_REFERENCE_RANGE }
