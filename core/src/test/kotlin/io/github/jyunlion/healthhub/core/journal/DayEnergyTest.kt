package io.github.jyunlion.healthhub.core.journal

import java.time.Instant
import java.time.ZoneId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class DayEnergyTest {
    private val now = Instant.parse("2026-03-10T04:00:00Z")

    private fun entry(detail: EntryDetail) =
        Entry("id", now, ZoneId.of("Asia/Taipei"), detail, "", now, now)

    private fun meal(energy: Energy?) = entry(EntryDetail.Meal(MealSlot.LUNCH, energy = energy))

    @Test
    fun `no meals means no total rather than zero`() {
        assertEquals(DayEnergy(null, false, 0), dayEnergy(listOf(entry(EntryDetail.Hunger()))))
    }

    @Test
    fun `meals without energy are counted and never treated as zero`() {
        assertEquals(DayEnergy(null, false, 2), dayEnergy(listOf(meal(null), meal(null))))
    }

    @Test
    fun `known energy is summed and marked when any part is estimated`() {
        val entries = listOf(
            meal(Energy(300, EnergyBasis.LABEL)),
            meal(Energy(450, EnergyBasis.ESTIMATE)),
            meal(null),
        )
        assertEquals(DayEnergy(750, true, 1), dayEnergy(entries))
    }

    @Test
    fun `label only totals are not marked as estimated`() {
        assertEquals(DayEnergy(300, false, 0), dayEnergy(listOf(meal(Energy(300, EnergyBasis.LABEL)))))
    }
}
