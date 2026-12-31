package io.github.jyunlion.healthhub.core.pattern

import io.github.jyunlion.healthhub.core.journal.Energy
import io.github.jyunlion.healthhub.core.journal.EnergyBasis
import io.github.jyunlion.healthhub.core.journal.Entry
import io.github.jyunlion.healthhub.core.journal.EntryDetail
import io.github.jyunlion.healthhub.core.journal.MealSlot
import io.github.jyunlion.healthhub.core.journal.Symptom
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class DiscomfortPatternsTest {
    private val today = LocalDate.of(2026, 3, 20)
    private val zone = ZoneId.of("Asia/Taipei")

    private fun entry(daysAgo: Long, hour: Int, detail: EntryDetail): Entry {
        val at = today.minusDays(daysAgo).atTime(hour, 0).atZone(zone).toInstant()
        return Entry("$daysAgo-$hour-${detail.kind}", at, zone, detail, "", at, at)
    }

    private fun meal(daysAgo: Long, name: String, hour: Int = 15) =
        entry(daysAgo, hour, EntryDetail.Meal(MealSlot.SNACK, name))

    private fun discomfort(daysAgo: Long, hour: Int = 20, symptom: Symptom = Symptom.REFLUX) =
        entry(daysAgo, hour, EntryDetail.Discomfort(symptoms = setOf(symptom)))

    private fun patterns(entries: List<Entry>, sleep: Map<LocalDate, Duration> = emptyMap(), symptom: Symptom? = null) =
        discomfortPatterns(entries, sleep, today, symptom)

    @Test
    fun `days with a meal are compared with the other recorded days`() {
        val entries = (1L..4).map { meal(it, if (it == 2L) "MILK tea" else "Milk Tea") } +
            (5L..9).map { meal(it, "湯") } +
            listOf(discomfort(1), discomfort(1, 21), discomfort(2), discomfort(3), discomfort(6), discomfort(30))
        val sleep = (1L..4).associate { today.minusDays(it - 1) to Duration.ofHours(5) } +
            (5L..7).associate { today.minusDays(it - 1) to Duration.ofHours(7) }
        val found = patterns(entries, sleep)
        val tea = found.meals.first()
        assertEquals("Milk Tea", tea.name)
        assertEquals(DayGroup(4, 3, NightAverage(4, Duration.ofHours(5))), tea.eaten)
        assertEquals(DayGroup(5, 1, NightAverage(3, Duration.ofHours(7))), tea.notEaten)
        assertEquals(9, found.recordedDays)
        assertEquals(6, found.episodes.size)
        assertEquals(4, found.nightsWith?.nights)
        assertEquals(3, found.nightsWithout?.nights)
    }

    @Test
    fun `the same food in different weights is one meal`() {
        val entries = listOf(meal(1, "白飯（160 克）"), meal(2, "白飯（200 克）"), meal(3, "白飯")) +
            (4L..6).map { meal(it, "湯") } + discomfort(2)
        val rice = patterns(entries).meals.first { it.name == "白飯" }
        assertEquals(DayGroup(3, 1, null) to DayGroup(3, 0, null), rice.eaten to rice.notEaten)
    }

    @Test
    fun `both groups count every day with discomfort and nights belong to the day before`() {
        val entries = (1L..3).map { meal(it, "茶", hour = 8) } + (4L..6).map { meal(it, "湯") } +
            listOf(discomfort(1, 7), discomfort(2, 21), discomfort(3, 20), discomfort(4, 2), discomfort(4, 20))
        val found = patterns(entries).meals
        assertEquals(listOf(3, 2), found.first { it.name == "茶" }.let { listOf(it.eaten.withDiscomfort, it.notEaten.withDiscomfort) })
        assertEquals(setOf(5), found.map { it.eaten.withDiscomfort + it.notEaten.withDiscomfort }.toSet())
        val lateOnly = patterns(entries.filter { it.detail !is EntryDetail.Discomfort } + discomfort(4, 2)).meals
        assertEquals(0, lateOnly.first { it.name == "茶" }.eaten.withDiscomfort)
        assertEquals(1, lateOnly.first { it.name == "湯" }.eaten.withDiscomfort)
    }

    @Test
    fun `a meal before five in the morning belongs to the same day as the discomfort after it`() {
        val nights = listOf(2L, 5L, 8L)
        val entries = (1L..9).map { meal(it, "便當", hour = 12) } +
            nights.flatMap { listOf(meal(it, "泡麵", hour = 1), discomfort(it, 3)) }
        val sleep = nights.associate { today.minusDays(it) to Duration.ofHours(5) }
        val noodles = patterns(entries, sleep).meals.first { it.name == "泡麵" }
        assertEquals(DayGroup(3, 3, NightAverage(3, Duration.ofHours(5))), noodles.eaten)
        assertEquals(0, noodles.notEaten.withDiscomfort)
        assertEquals(1, patterns(listOf(meal(3, "泡麵", hour = 1), meal(2, "湯"))).recordedDays)
    }

    @Test
    fun `few days, today and unnamed meals give no comparison`() {
        val entries = listOf(meal(0, "茶"), meal(1, "茶"), meal(2, "茶"), meal(1, "", 12)) +
            (3L..6).map { meal(it, "") } + discomfort(0)
        val found = patterns(entries)
        assertEquals(emptyList<MealPattern>(), found.meals)
        assertEquals(6, found.recordedDays)
        assertNull(found.nightsWith)
    }

    @Test
    fun `each episode lists earlier meals and the night that follows`() {
        val entries = listOf(meal(2, "早餐", 8), meal(2, "晚餐", 19), meal(2, "宵夜", 23), discomfort(2), discomfort(1, 2))
        val nights = mapOf(today.minusDays(1) to Duration.ofHours(6))
        val (late, evening) = patterns(entries, nights).episodes
        assertEquals(listOf("晚餐", "宵夜"), late.mealsBefore.map { (it.detail as EntryDetail.Meal).name })
        assertEquals(listOf("晚餐"), evening.mealsBefore.map { (it.detail as EntryDetail.Meal).name })
        assertEquals(Duration.ofHours(6), late.sleepAfter)
        assertEquals(Duration.ofHours(6), evening.sleepAfter)
    }

    @Test
    fun `energy is compared over days whose meals all have numbers`() {
        fun eaten(daysAgo: Long, kcal: Int?, hour: Int = 12, basis: EnergyBasis = EnergyBasis.LABEL) =
            entry(daysAgo, hour, EntryDetail.Meal(MealSlot.LUNCH, "飯", kcal?.let { Energy(it, basis) }))
        val entries = listOf(eaten(0, 9_000), eaten(1, 500), eaten(1, 700, 18), eaten(2, 1_000), eaten(3, 800)) +
            listOf(eaten(4, 5_000), eaten(4, null, 18)) +
            listOf(eaten(5, 900), eaten(6, 900, basis = EnergyBasis.AI), eaten(7, 600)) +
            listOf(discomfort(0), discomfort(1), discomfort(2), discomfort(3), discomfort(4))
        val found = patterns(entries)
        assertEquals(EnergyAverage(3, 1_000, isEstimate = false), found.energyWith)
        assertEquals(EnergyAverage(3, 800, isEstimate = true), found.energyWithout)
        assertNull(patterns(entries.filter { it.date != today.minusDays(7) }).energyWithout)
    }

    @Test
    fun `one symptom can be looked at alone`() {
        val entries = listOf(meal(1, "湯"), discomfort(1), discomfort(2, symptom = Symptom.HEADACHE))
        val found = patterns(entries, symptom = Symptom.HEADACHE)
        assertEquals(listOf(Symptom.REFLUX, Symptom.HEADACHE), found.symptoms)
        assertEquals(listOf(today.minusDays(2)), found.episodes.map { it.entry.date })
    }

    @Test
    fun `discomfort on the next day counts for the day the meal was eaten`() {
        val entries = (1L..4).map { meal(it * 2, "起司", hour = 19) } + (1L..4).map { meal(it * 2 - 1, "湯") } +
            listOf(discomfort(1), discomfort(3), discomfort(5))
        val cheese = { onset: Onset ->
            discomfortPatterns(entries, emptyMap(), today, null, onset).meals.first { it.name == "起司" }
        }
        assertEquals(0, cheese(Onset.SAME_DAY).eaten.withDiscomfort)
        assertEquals(DayGroup(4, 3, null) to DayGroup(3, 0, null), cheese(Onset.NEXT_DAY).let { it.eaten to it.notEaten })
        assertEquals(3, discomfortPatterns(entries, emptyMap(), today, null, Onset.NEXT_DAY).episodes.size)
    }
}
