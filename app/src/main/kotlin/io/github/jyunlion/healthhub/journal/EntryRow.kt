package io.github.jyunlion.healthhub.journal

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import io.github.jyunlion.healthhub.core.journal.Energy
import io.github.jyunlion.healthhub.core.journal.EnergyBasis
import io.github.jyunlion.healthhub.core.journal.Entry
import io.github.jyunlion.healthhub.core.journal.EntryDetail
import io.github.jyunlion.healthhub.core.journal.EntryKind
import io.github.jyunlion.healthhub.core.journal.MealSlot
import io.github.jyunlion.healthhub.core.journal.Nutrients
import io.github.jyunlion.healthhub.core.journal.Symptom
import io.github.jyunlion.healthhub.core.journal.Trigger
import java.time.Instant
import java.time.ZoneId

@Entity(tableName = "entries", indices = [Index("local_date", "occurred_at")])
data class EntryRow(
    @PrimaryKey val id: String,
    val kind: String,
    @ColumnInfo(name = "occurred_at") val occurredAt: Long,
    @ColumnInfo(name = "zone_id") val zoneId: String,
    @ColumnInfo(name = "local_date") val localDate: String,
    @ColumnInfo(name = "meal_slot") val mealSlot: String?,
    @ColumnInfo(name = "meal_name") val mealName: String?,
    @ColumnInfo(name = "energy_kcal") val energyKcal: Int?,
    @ColumnInfo(name = "energy_basis") val energyBasis: String?,
    val level: Int?,
    val tags: String?,
    val note: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "protein_g") val proteinGrams: Double? = null,
    @ColumnInfo(name = "carbs_g") val carbsGrams: Double? = null,
    @ColumnInfo(name = "fat_g") val fatGrams: Double? = null,
    @ColumnInfo(defaultValue = "1") val portion: Double = 1.0,
)

fun Entry.toRow(): EntryRow {
    val base = EntryRow(
        id = id,
        kind = detail.kind.name,
        occurredAt = occurredAt.toEpochMilli(),
        zoneId = zone.id,
        localDate = date.toString(),
        mealSlot = null,
        mealName = null,
        energyKcal = null,
        energyBasis = null,
        level = null,
        tags = null,
        note = note,
        createdAt = createdAt.toEpochMilli(),
        updatedAt = updatedAt.toEpochMilli(),
    )
    return when (val detail = detail) {
        is EntryDetail.Meal -> base.copy(
            mealSlot = detail.slot.name,
            mealName = detail.name,
            energyKcal = detail.energy?.kcal,
            energyBasis = detail.energy?.basis?.name,
            proteinGrams = detail.nutrients.protein,
            carbsGrams = detail.nutrients.carbs,
            fatGrams = detail.nutrients.fat,
            portion = detail.portion,
        )
        is EntryDetail.Hunger -> base.copy(level = detail.level)
        is EntryDetail.Craving -> base.copy(level = detail.level, tags = joinTags(detail.triggers))
        is EntryDetail.Discomfort -> base.copy(level = detail.level, tags = joinTags(detail.symptoms))
    }
}

fun EntryRow.toEntry(): Entry = Entry(
    id = id,
    occurredAt = Instant.ofEpochMilli(occurredAt),
    zone = ZoneId.of(zoneId),
    detail = when (EntryKind.valueOf(kind)) {
        EntryKind.MEAL -> EntryDetail.Meal(
            slot = MealSlot.valueOf(checkNotNull(mealSlot)),
            name = mealName.orEmpty(),
            energy = energyKcal?.let { Energy(it, EnergyBasis.valueOf(checkNotNull(energyBasis))) },
            nutrients = Nutrients(proteinGrams, carbsGrams, fatGrams),
            portion = portion,
        )
        EntryKind.HUNGER -> EntryDetail.Hunger(level)
        EntryKind.CRAVING -> EntryDetail.Craving(level, splitTags(tags, Trigger::valueOf))
        EntryKind.DISCOMFORT -> EntryDetail.Discomfort(level, splitTags(tags, Symptom::valueOf))
    },
    note = note,
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
)

private fun joinTags(tags: Set<Enum<*>>): String? =
    if (tags.isEmpty()) null else tags.sortedBy { it.ordinal }.joinToString(",") { it.name }

private fun <T> splitTags(tags: String?, parse: (String) -> T): Set<T> =
    tags?.split(",")?.map(parse)?.toSet().orEmpty()
