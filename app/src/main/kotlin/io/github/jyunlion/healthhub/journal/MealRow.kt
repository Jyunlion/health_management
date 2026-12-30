package io.github.jyunlion.healthhub.journal

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import io.github.jyunlion.healthhub.core.journal.Energy
import io.github.jyunlion.healthhub.core.journal.EnergyBasis
import io.github.jyunlion.healthhub.core.journal.Nutrients
import io.github.jyunlion.healthhub.core.journal.SavedMeal
import java.time.Instant

@Entity(tableName = "meals")
data class MealRow(
    @PrimaryKey val name: String,
    @ColumnInfo(name = "energy_kcal") val energyKcal: Int?,
    @ColumnInfo(name = "energy_basis") val energyBasis: String?,
    @ColumnInfo(name = "protein_g") val proteinGrams: Double?,
    @ColumnInfo(name = "carbs_g") val carbsGrams: Double?,
    @ColumnInfo(name = "fat_g") val fatGrams: Double?,
    @ColumnInfo(name = "last_eaten_at") val lastEatenAt: Long,
    @ColumnInfo(index = true) val barcode: String? = null,
)

fun SavedMeal.toRow() = MealRow(
    name = name,
    energyKcal = energy?.kcal,
    energyBasis = energy?.basis?.name,
    proteinGrams = nutrients.protein,
    carbsGrams = nutrients.carbs,
    fatGrams = nutrients.fat,
    lastEatenAt = lastEatenAt.toEpochMilli(),
    barcode = barcode,
)

fun MealRow.toSavedMeal() = SavedMeal(
    name = name,
    energy = energyKcal?.let { Energy(it, EnergyBasis.valueOf(checkNotNull(energyBasis))) },
    nutrients = Nutrients(proteinGrams, carbsGrams, fatGrams),
    lastEatenAt = Instant.ofEpochMilli(lastEatenAt),
    barcode = barcode,
)
