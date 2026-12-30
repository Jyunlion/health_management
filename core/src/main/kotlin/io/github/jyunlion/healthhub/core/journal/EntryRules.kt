package io.github.jyunlion.healthhub.core.journal

import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

enum class EntryProblem {
    TIME_IN_FUTURE,
    NAME_MISSING,
    NAME_TAKEN,
    NAME_TOO_LONG,
    NOTE_TOO_LONG,
    ENERGY_OUT_OF_RANGE,
    NUTRIENT_OUT_OF_RANGE,
    LEVEL_OUT_OF_RANGE,
}

object EntryRules {
    const val MAX_NAME_LENGTH = 80
    const val MAX_NOTE_LENGTH = 500
    val ENERGY_RANGE = 0..10_000
    val NUTRIENT_RANGE = 0.0..1_000.0
    val LEVEL_RANGE = 1..5
    private val CLOCK_TOLERANCE: Duration = Duration.ofMinutes(1)
    private val ACCIDENTAL_REPEAT: Duration = Duration.ofSeconds(1)

    fun quickEntry(id: String, kind: EntryKind, now: Instant, zone: ZoneId): Entry =
        entryNow(id, defaultDetail(kind, now.atZone(zone).toLocalTime()), now, zone)

    fun entryNow(id: String, detail: EntryDetail, now: Instant, zone: ZoneId): Entry = Entry(
        id = id,
        occurredAt = now,
        zone = zone,
        detail = detail,
        note = "",
        createdAt = now,
        updatedAt = now,
    )

    fun moved(entry: Entry, at: Instant): Entry {
        val meal = entry.detail as? EntryDetail.Meal
        val detail = if (meal != null && meal.slot == mealSlotAt(entry.localTime())) {
            meal.copy(slot = mealSlotAt(at.atZone(entry.zone).toLocalTime()))
        } else {
            entry.detail
        }
        return entry.copy(occurredAt = at, detail = detail)
    }

    private fun Entry.localTime(): LocalTime = occurredAt.atZone(zone).toLocalTime()

    fun isAccidentalRepeat(previous: Entry?, next: Entry): Boolean =
        previous != null &&
            previous.detail == next.detail &&
            Duration.between(previous.createdAt, next.createdAt).abs() < ACCIDENTAL_REPEAT

    fun mealSlotAt(time: LocalTime): MealSlot = when (time.hour) {
        in 5..10 -> MealSlot.BREAKFAST
        in 11..13 -> MealSlot.LUNCH
        in 17..21 -> MealSlot.DINNER
        else -> MealSlot.SNACK
    }

    fun problems(entry: Entry, now: Instant): Set<EntryProblem> = buildSet {
        if (entry.occurredAt > now + CLOCK_TOLERANCE) add(EntryProblem.TIME_IN_FUTURE)
        if (entry.note.length > MAX_NOTE_LENGTH) add(EntryProblem.NOTE_TOO_LONG)
        val level = when (val detail = entry.detail) {
            is EntryDetail.Meal -> {
                addAll(mealProblems(detail.name, detail.energy, detail.nutrients))
                null
            }
            is EntryDetail.Hunger -> detail.level
            is EntryDetail.Craving -> detail.level
            is EntryDetail.Discomfort -> detail.level
        }
        if (level != null && level !in LEVEL_RANGE) add(EntryProblem.LEVEL_OUT_OF_RANGE)
    }

    fun problems(meal: SavedMeal, original: SavedMeal?, saved: List<SavedMeal>): Set<EntryProblem> = buildSet {
        addAll(mealProblems(meal.name, meal.energy, meal.nutrients))
        if (meal.name.isBlank()) add(EntryProblem.NAME_MISSING)
        val others = saved.filter { it.name != original?.name }
        if (meal.name.trim() != original?.name && others.named(meal.name) != null) add(EntryProblem.NAME_TAKEN)
    }

    private fun mealProblems(name: String, energy: Energy?, nutrients: Nutrients): Set<EntryProblem> = buildSet {
        if (name.length > MAX_NAME_LENGTH) add(EntryProblem.NAME_TOO_LONG)
        if (energy != null && energy.kcal !in ENERGY_RANGE) add(EntryProblem.ENERGY_OUT_OF_RANGE)
        val (protein, carbs, fat) = nutrients
        if (listOfNotNull(protein, carbs, fat).any { it !in NUTRIENT_RANGE }) add(EntryProblem.NUTRIENT_OUT_OF_RANGE)
    }

    private fun defaultDetail(kind: EntryKind, time: LocalTime): EntryDetail = when (kind) {
        EntryKind.MEAL -> EntryDetail.Meal(slot = mealSlotAt(time))
        EntryKind.HUNGER -> EntryDetail.Hunger()
        EntryKind.CRAVING -> EntryDetail.Craving()
        EntryKind.DISCOMFORT -> EntryDetail.Discomfort()
    }
}
