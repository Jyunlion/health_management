package io.github.jyunlion.healthhub.core.review

import io.github.jyunlion.healthhub.core.journal.Energy
import io.github.jyunlion.healthhub.core.journal.EnergyBasis
import io.github.jyunlion.healthhub.core.journal.EntryDetail
import io.github.jyunlion.healthhub.core.journal.EntryKind
import io.github.jyunlion.healthhub.core.journal.EntryRules
import io.github.jyunlion.healthhub.core.journal.MealSlot
import io.github.jyunlion.healthhub.core.journal.Symptom
import io.github.jyunlion.healthhub.core.synced.EnergyBurned
import io.github.jyunlion.healthhub.core.synced.Source
import io.github.jyunlion.healthhub.core.synced.Sourced
import io.github.jyunlion.healthhub.core.synced.SyncedDay
import io.github.jyunlion.healthhub.core.synced.WeightReading
import io.github.jyunlion.healthhub.core.weight.DailyWeight
import io.github.jyunlion.healthhub.core.weight.Weight
import io.github.jyunlion.healthhub.core.weight.dailyWeights
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class PeriodFactsTest {
    private val zone = ZoneId.of("Asia/Taipei")
    private val tuesday = LocalDate.of(2026, 3, 10)
    private val week = weekOf(tuesday)

    private fun at(date: LocalDate, hour: Int = 12): Instant = date.atTime(LocalTime.of(hour, 0)).atZone(zone).toInstant()

    private fun entry(date: LocalDate, detail: EntryDetail) = EntryRules.entryNow("$date-$detail", detail, at(date), zone)

    private fun meal(kcal: Int?) = EntryDetail.Meal(MealSlot.LUNCH, energy = kcal?.let { Energy(it, EnergyBasis.ESTIMATE) })

    @Test
    fun `a week runs from monday to sunday`() {
        assertEquals(LocalDate.of(2026, 3, 9)..LocalDate.of(2026, 3, 15), week)
        assertEquals(week, weekOf(week.start))
        assertEquals(week, weekOf(week.endInclusive))
    }

    @Test
    fun `no data stays missing instead of zero`() {
        val facts = periodFacts(week, tuesday, emptyList(), emptyList(), emptyList())
        assertEquals(0, facts.loggedDays)
        assertNull(facts.sleepMinutes)
        assertNull(facts.steps)
        assertNull(facts.energy)
        assertNull(facts.lastWeight)
    }

    @Test
    fun `the recent average of burned energy covers seven finished days`() {
        val dates = recentDates(tuesday)
        assertEquals(tuesday.minusDays(7)..tuesday.minusDays(1), dates)
        val days = listOf(0L to 500, 1L to 2_000, 7L to 2_200, 8L to 9_000)
            .map { (ago, kcal) -> SyncedDay(tuesday.minusDays(ago), burned = Sourced(Source.GARMIN, EnergyBurned(kcal))) } + SyncedDay(tuesday.minusDays(2))
        assertEquals(DayAverage(2_100.0, 2), periodFacts(dates, tuesday, emptyList(), days, emptyList()).burned)
        assertNull(periodFacts(week, tuesday, emptyList(), emptyList(), emptyList()).burned)
    }

    @Test
    fun `energy and steps leave out the unfinished day and other weeks`() {
        val monday = week.start
        val entries = listOf(
            entry(monday, meal(600)),
            entry(monday, meal(null)),
            entry(tuesday, meal(100)),
            entry(monday.minusDays(1), meal(5_000)),
        )
        val days = listOf(monday to 8_000, tuesday to 500, monday.minusDays(1) to 1)
            .map { (date, steps) -> SyncedDay(date, steps = Sourced(Source.GARMIN, steps)) }
        val facts = periodFacts(week, tuesday, entries, days, emptyList())
        assertNull(facts.energy)
        assertEquals(1, facts.mealsWithoutEnergy)
        val nextDay = periodFacts(week, tuesday.plusDays(1), entries, days, emptyList())
        assertEquals(DayAverage(100.0, 1), nextDay.energy)
        assertEquals(1, nextDay.mealsWithoutEnergy)
        assertEquals(DayAverage(8_000.0, 1), facts.steps)
        assertEquals(2, facts.loggedDays)
        assertEquals(3, facts.counts[EntryKind.MEAL])
    }

    @Test
    fun `counts each symptom and lists discomfort in order`() {
        val entries = listOf(
            entry(tuesday, EntryDetail.Discomfort(symptoms = setOf(Symptom.BLOATING))),
            entry(week.start, EntryDetail.Discomfort(symptoms = setOf(Symptom.BLOATING, Symptom.NAUSEA))),
        )
        val facts = periodFacts(week, tuesday, entries, emptyList(), emptyList())
        assertEquals(mapOf(Symptom.BLOATING to 2, Symptom.NAUSEA to 1), facts.symptoms)
        assertEquals(listOf(week.start, tuesday), facts.discomforts.map { it.date })
    }

    @Test
    fun `the later of a manual and a synced weight counts for the day`() {
        val manual = listOf(8, 20).map { hour -> weight(tuesday, hour, 60.0 + hour) }
        val readings = listOf(reading(tuesday, 12, 70.0), reading(week.start, 7, 71.0))
        assertEquals(
            listOf(DailyWeight(week.start, 71.0, Source.GARMIN), DailyWeight(tuesday, 80.0, null)),
            dailyWeights(manual, readings),
        )
        assertEquals(70.0, dailyWeights(manual.take(1), readings).last().kilograms)
    }

    private fun weight(date: LocalDate, hour: Int, kilograms: Double) =
        Weight("$date$hour", at(date, hour), zone, kilograms, at(date, hour), at(date, hour))

    private fun reading(date: LocalDate, hour: Int, kilograms: Double) =
        Sourced(Source.GARMIN, WeightReading("$date", at(date, hour), date, kilograms))
}
