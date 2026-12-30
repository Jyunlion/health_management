package io.github.jyunlion.healthhub.journal

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.journal.Energy
import io.github.jyunlion.healthhub.core.journal.EnergyBasis
import io.github.jyunlion.healthhub.core.journal.Entry
import io.github.jyunlion.healthhub.core.journal.EntryDetail
import io.github.jyunlion.healthhub.core.journal.EntryKind
import io.github.jyunlion.healthhub.core.journal.MealSlot
import io.github.jyunlion.healthhub.core.journal.Nutrients
import io.github.jyunlion.healthhub.core.journal.Symptom
import io.github.jyunlion.healthhub.core.journal.Trigger
import io.github.jyunlion.healthhub.ui.KindColor
import io.github.jyunlion.healthhub.ui.LocalKindColors
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.TAIWAN)
private val dateFormat = DateTimeFormatter.ofPattern("M 月 d 日（EEEEE）", Locale.TAIWAN)
private val fullDateFormat = DateTimeFormatter.ofPattern("yyyy 年 M 月 d 日（EEEEE）", Locale.TAIWAN)

fun Instant.timeText(zone: ZoneId): String = timeFormat.format(atZone(zone))

fun LocalDate.dateText(today: LocalDate = this): String =
    (if (year == today.year) dateFormat else fullDateFormat).format(this)

@get:StringRes
val EntryKind.label: Int
    get() = when (this) {
        EntryKind.MEAL -> R.string.kind_meal
        EntryKind.HUNGER -> R.string.kind_hunger
        EntryKind.CRAVING -> R.string.kind_craving
        EntryKind.DISCOMFORT -> R.string.kind_discomfort
    }

@get:DrawableRes
val EntryKind.icon: Int
    get() = when (this) {
        EntryKind.MEAL -> R.drawable.ic_meal
        EntryKind.HUNGER -> R.drawable.ic_hunger
        EntryKind.CRAVING -> R.drawable.ic_craving
        EntryKind.DISCOMFORT -> R.drawable.ic_discomfort
    }

val EntryKind.color: Color
    @Composable get() = colors.mark

val EntryKind.fill: Brush
    @Composable get() = Brush.verticalGradient(listOf(colors.top, colors.bottom))

private val EntryKind.colors: KindColor
    @Composable get() = when (this) {
        EntryKind.MEAL -> LocalKindColors.current.meal
        EntryKind.HUNGER -> LocalKindColors.current.hunger
        EntryKind.CRAVING -> LocalKindColors.current.craving
        EntryKind.DISCOMFORT -> LocalKindColors.current.discomfort
    }

@get:StringRes
val MealSlot.label: Int
    get() = when (this) {
        MealSlot.BREAKFAST -> R.string.slot_breakfast
        MealSlot.LUNCH -> R.string.slot_lunch
        MealSlot.SNACK -> R.string.slot_snack
        MealSlot.DINNER -> R.string.slot_dinner
    }

@get:StringRes
val EnergyBasis.label: Int
    get() = when (this) {
        EnergyBasis.ESTIMATE -> R.string.basis_estimate
        EnergyBasis.LABEL -> R.string.basis_label
        EnergyBasis.AI -> R.string.basis_ai
        EnergyBasis.FOOD_TABLE -> R.string.basis_food_table
    }

@get:StringRes
val Trigger.label: Int
    get() = when (this) {
        Trigger.SAW_FOOD -> R.string.trigger_saw_food
        Trigger.BORED -> R.string.trigger_bored
        Trigger.STRESSED -> R.string.trigger_stressed
        Trigger.TIRED -> R.string.trigger_tired
        Trigger.SOCIAL -> R.string.trigger_social
        Trigger.HABIT -> R.string.trigger_habit
    }

@get:StringRes
val Symptom.label: Int
    get() = when (this) {
        Symptom.REFLUX -> R.string.symptom_reflux
        Symptom.BLOATING -> R.string.symptom_bloating
        Symptom.STOMACH_PAIN -> R.string.symptom_stomach_pain
        Symptom.NAUSEA -> R.string.symptom_nausea
        Symptom.HEADACHE -> R.string.symptom_headache
        Symptom.FATIGUE -> R.string.symptom_fatigue
        Symptom.OTHER -> R.string.symptom_other
    }

@Composable
fun energyText(kcal: Int, estimated: Boolean): String = stringResource(
    if (estimated) R.string.energy_value_estimate else R.string.energy_value,
    kcal,
)

@Composable
fun portionText(portion: Double): String = if (portion == HALF) {
    stringResource(R.string.portion_half)
} else {
    stringResource(R.string.portion_value, BigDecimal.valueOf(portion).stripTrailingZeros().toPlainString())
}

private const val HALF = 0.5

@Composable
fun Entry.title(): String = when (val detail = detail) {
    is EntryDetail.Meal -> detail.name.ifBlank { stringResource(detail.slot.label) }
    else -> stringResource(detail.kind.label)
}

@Composable
fun Entry.loggedName(): String =
    (detail as? EntryDetail.Meal)?.name?.takeIf(String::isNotBlank) ?: stringResource(detail.kind.label)

@Composable
fun EntryDetail.Meal.amountsText(): String = listOfNotNull(
    energy?.let { energyText(it.kcal, it.isEstimate) },
    nutrients.text().takeIf(String::isNotEmpty),
).joinToString("；")

@Composable
fun Entry.loggedNumbers(showsEnergy: Boolean): String {
    val meal = detail as? EntryDetail.Meal ?: return ""
    val energy = meal.energy?.takeIf { showsEnergy }?.let { energyText(it.kcal, it.isEstimate) }
    val portion = meal.portion.takeIf { it != 1.0 }?.let { portionText(it) }
    return listOfNotNull(portion, energy).joinToString("、")
}

@Composable
fun Nutrients.text(): String = listOfNotNull(
    protein?.let { stringResource(R.string.nutrient_protein_value, it.roundToInt()) },
    fat?.let { stringResource(R.string.nutrient_fat_value, it.roundToInt()) },
    carbs?.let { stringResource(R.string.nutrient_carbs_value, it.roundToInt()) },
).joinToString("、").let { if (it.isEmpty()) it else stringResource(R.string.nutrients_grams, it) }

@Composable
fun Entry.summary(showsEnergy: Boolean = true): String {
    val parts = when (val detail = detail) {
        is EntryDetail.Meal -> listOfNotNull(
            if (detail.name.isBlank()) null else stringResource(detail.slot.label),
            detail.energy?.takeIf { showsEnergy }?.let { energy: Energy -> energyText(energy.kcal, energy.isEstimate) },
            detail.portion.takeIf { it != 1.0 }?.let { portionText(it) },
        )
        is EntryDetail.Hunger -> listOfNotNull(detail.level?.let { stringResource(R.string.level_summary, it) })
        is EntryDetail.Craving -> levelAndTags(detail.level, detail.triggers.sorted().map { it.label })
        is EntryDetail.Discomfort -> levelAndTags(detail.level, detail.symptoms.sorted().map { it.label })
    }
    return (parts + note).filter { it.isNotBlank() }.joinToString("、")
}

@Composable
private fun levelAndTags(level: Int?, tags: List<Int>): List<String> =
    tags.map { stringResource(it) } +
        listOfNotNull(level?.let { stringResource(R.string.level_summary, it) })
