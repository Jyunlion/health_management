package io.github.jyunlion.healthhub.core.journal

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class EntryKind { MEAL, HUNGER, CRAVING, DISCOMFORT }

enum class MealSlot { BREAKFAST, LUNCH, SNACK, DINNER }

enum class EnergyBasis { ESTIMATE, LABEL, AI, FOOD_TABLE }

enum class Trigger { SAW_FOOD, BORED, STRESSED, TIRED, SOCIAL, HABIT }

enum class Symptom { REFLUX, BLOATING, STOMACH_PAIN, NAUSEA, HEADACHE, FATIGUE, OTHER }

data class Energy(val kcal: Int, val basis: EnergyBasis) {
    val isEstimate: Boolean get() = basis != EnergyBasis.LABEL
}

data class Nutrients(val protein: Double? = null, val carbs: Double? = null, val fat: Double? = null) {
    val isEmpty: Boolean get() = protein == null && carbs == null && fat == null
}

sealed interface EntryDetail {
    val kind: EntryKind

    data class Meal(
        val slot: MealSlot,
        val name: String = "",
        val energy: Energy? = null,
        val nutrients: Nutrients = Nutrients(),
        val portion: Double = 1.0,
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
