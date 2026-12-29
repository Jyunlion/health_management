package io.github.jyunlion.healthhub.core.journal

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class EntryKind { MEAL, HUNGER, CRAVING, DISCOMFORT }

enum class MealSlot { BREAKFAST, LUNCH, SNACK, DINNER }

enum class EnergyBasis { ESTIMATE, LABEL }

enum class Trigger { SAW_FOOD, BORED, STRESSED, TIRED, SOCIAL, HABIT }

enum class Symptom { REFLUX, BLOATING, STOMACH_PAIN, NAUSEA, HEADACHE, OTHER }

data class Energy(val kcal: Int, val basis: EnergyBasis)

sealed interface EntryDetail {
    val kind: EntryKind

    data class Meal(
        val slot: MealSlot,
        val name: String = "",
        val energy: Energy? = null,
    ) : EntryDetail {
        override val kind = EntryKind.MEAL
    }

    data class Hunger(val level: Int? = null) : EntryDetail {
        override val kind = EntryKind.HUNGER
    }

    data class Craving(
        val level: Int? = null,
        val triggers: Set<Trigger> = emptySet(),
    ) : EntryDetail {
        override val kind = EntryKind.CRAVING
    }

    data class Discomfort(
        val level: Int? = null,
        val symptoms: Set<Symptom> = emptySet(),
    ) : EntryDetail {
        override val kind = EntryKind.DISCOMFORT
    }
}

data class Entry(
    val id: String,
    val occurredAt: Instant,
    val zone: ZoneId,
    val detail: EntryDetail,
    val note: String,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    val date: LocalDate get() = occurredAt.atZone(zone).toLocalDate()
}
