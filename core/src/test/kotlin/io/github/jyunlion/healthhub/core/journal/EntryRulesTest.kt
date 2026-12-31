package io.github.jyunlion.healthhub.core.journal

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class EntryRulesTest {
    private val taipei = ZoneId.of("Asia/Taipei")
    private val now = Instant.parse("2026-03-10T00:30:00Z")

    private fun entry(detail: EntryDetail = EntryDetail.Hunger(), note: String = "", at: Instant = now) =
        Entry("id", at, taipei, detail, note, now, now)

    @Test
    fun `quick entry is valid without any detail`() {
        EntryKind.entries.forEach { kind ->
            val quick = EntryRules.quickEntry("id", kind, now, taipei)
            assertEquals(kind, quick.detail.kind)
            assertEquals(now, quick.occurredAt)
            assertEquals(emptySet<EntryProblem>(), EntryRules.problems(quick, now))
        }
    }

    @Test
    fun `quick meal uses the local time to pick its slot`() {
        val quick = EntryRules.quickEntry("id", EntryKind.MEAL, now, taipei)
        assertEquals(EntryDetail.Meal(MealSlot.BREAKFAST), quick.detail)
    }

    @ParameterizedTest
    @CsvSource(
        "04:59,SNACK", "05:00,BREAKFAST", "10:59,BREAKFAST", "11:00,LUNCH", "13:59,LUNCH",
        "14:00,SNACK", "16:59,SNACK", "17:00,DINNER", "21:59,DINNER", "22:00,SNACK",
    )
    fun `meal slot follows the time of day`(time: LocalTime, slot: MealSlot) {
        assertEquals(slot, EntryRules.mealSlotAt(time))
    }

    @Test
    fun `date follows the zone recorded with the entry`() {
        val late = entry(at = Instant.parse("2026-03-10T16:30:00Z"))
        assertEquals(LocalDate.of(2026, 3, 11), late.date)
        assertEquals(LocalDate.of(2026, 3, 10), late.copy(zone = ZoneId.of("UTC")).date)
    }

    @Test
    fun `future time is rejected beyond one minute`() {
        assertEquals(emptySet<EntryProblem>(), EntryRules.problems(entry(at = now.plusSeconds(60)), now))
        assertEquals(setOf(EntryProblem.TIME_IN_FUTURE), EntryRules.problems(entry(at = now.plusSeconds(61)), now))
    }

    @ParameterizedTest
    @CsvSource("0,false", "1,true", "5,true", "6,false")
    fun `level must be between one and five`(level: Int, valid: Boolean) {
        val expected = if (valid) emptySet() else setOf(EntryProblem.LEVEL_OUT_OF_RANGE)
        listOf(
            EntryDetail.Hunger(level),
            EntryDetail.Craving(level),
            EntryDetail.Discomfort(level),
        ).forEach { assertEquals(expected, EntryRules.problems(entry(it), now)) }
    }

    @ParameterizedTest
    @CsvSource("-1,false", "0,true", "10000,true", "10001,false")
    fun `energy must be a plausible amount and may be zero`(kcal: Int, valid: Boolean) {
        val meal = EntryDetail.Meal(MealSlot.LUNCH, energy = Energy(kcal, EnergyBasis.LABEL))
        val expected = if (valid) emptySet() else setOf(EntryProblem.ENERGY_OUT_OF_RANGE)
        assertEquals(expected, EntryRules.problems(entry(meal), now))
    }

    @Test
    fun `every problem is reported together`() {
        val meal = EntryDetail.Meal(MealSlot.LUNCH, name = "a".repeat(81), energy = Energy(10_001, EnergyBasis.LABEL))
        assertEquals(
            setOf(EntryProblem.NAME_TOO_LONG, EntryProblem.NOTE_TOO_LONG, EntryProblem.ENERGY_OUT_OF_RANGE),
            EntryRules.problems(entry(meal, note = "a".repeat(501)), now),
        )
    }

    @Test
    fun `only the same kind within a second counts as an accidental repeat`() {
        val previous = entry()
        fun repeats(kind: EntryKind, at: Instant) =
            EntryRules.isAccidentalRepeat(previous, EntryRules.quickEntry("next", kind, at, previous.zone))
        assertEquals(true, repeats(EntryKind.HUNGER, now.plusMillis(999)))
        assertEquals(false, repeats(EntryKind.HUNGER, now.plusSeconds(1)))
        assertEquals(false, repeats(EntryKind.MEAL, now))
        assertEquals(false, EntryRules.isAccidentalRepeat(null, previous))
    }
}
