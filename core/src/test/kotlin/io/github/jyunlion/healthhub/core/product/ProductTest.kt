package io.github.jyunlion.healthhub.core.product

import io.github.jyunlion.healthhub.core.journal.Energy
import io.github.jyunlion.healthhub.core.journal.EnergyBasis
import io.github.jyunlion.healthhub.core.journal.Nutrients
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ProductTest {
    @Test
    fun `barcodes are checked and brought to one form`() {
        assertEquals("4006381333931", barcodeOf(" 4006381333931"))
        assertEquals("96385074", barcodeOf("9638-5074"))
        assertEquals("0036000291452", barcodeOf("036000291452"))
        listOf("", "4006381333932", "12345", "https://example.com", "４００６３８１３３３９３１").forEach { assertNull(barcodeOf(it)) }
    }

    @Test
    fun `numbers per hundred become a serving and a package`() {
        val label = PackageLabel(
            hundred = NutritionFacts(kcal = 450.0, protein = 6.66, fat = 20.0),
            servingSize = 30.0,
            packageSize = 150.0,
        )
        assertEquals(
            listOf(AmountKind.SERVING to 135, AmountKind.PACKAGE to 675, AmountKind.HUNDRED to 450),
            label.amounts.map { it.kind to it.energy?.kcal },
        )
        assertEquals(Nutrients(protein = 2.0, carbs = null, fat = 6.0), label.amounts.first().nutrients)
        assertEquals(Energy(135, EnergyBasis.LABEL), label.amounts.first().energy)
    }

    @Test
    fun `numbers per serving become a package`() {
        val label = PackageLabel(serving = NutritionFacts(kcal = 100.0), servingSize = 250.0, servings = 2.4, unit = SizeUnit.MILLILITER)
        assertEquals(listOf(250.0 to 100, 600.0 to 240), label.amounts.map { it.size to it.energy?.kcal })
        assertEquals(1, label.copy(servings = 1.0).amounts.size)
        assertEquals(1, label.copy(servings = null).amounts.size)
    }

    @Test
    fun `nothing is made up for missing or senseless numbers`() {
        assertEquals(emptyList<ProductAmount>(), PackageLabel(servingSize = 30.0, packageSize = 90.0).amounts)
        val odd = PackageLabel(hundred = NutritionFacts(kcal = 99_999.0, protein = -1.0, fat = 0.0)).amounts.single()
        assertNull(odd.energy)
        assertEquals(Nutrients(fat = 0.0), odd.nutrients)
        assertEquals(0, PackageLabel(hundred = NutritionFacts(kcal = 0.0)).amounts.single().energy?.kcal)
    }
}
