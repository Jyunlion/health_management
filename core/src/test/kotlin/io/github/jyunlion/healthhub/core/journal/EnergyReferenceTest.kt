package io.github.jyunlion.healthhub.core.journal

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class EnergyReferenceTest {
    @Test
    fun `only a plausible whole number becomes a reference`() {
        assertEquals(
            listOf(null, null, 1_200, 2_000, 6_000, null, null),
            listOf("", "1199", "1200", "2000", "6000", "6001", "abc").map(::energyReference),
        )
    }
}
