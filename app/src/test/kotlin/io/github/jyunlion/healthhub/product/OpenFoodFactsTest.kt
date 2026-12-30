package io.github.jyunlion.healthhub.product

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jyunlion.healthhub.core.journal.Nutrients
import io.github.jyunlion.healthhub.core.product.AmountKind
import io.github.jyunlion.healthhub.core.product.SizeUnit
import io.github.jyunlion.healthhub.remote.HttpAnswer
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OpenFoodFactsTest {
    private suspend fun find(status: Int, body: String) = OpenFoodFacts { HttpAnswer(status, body) }.find("4006381333931")

    private suspend fun product(fields: String) =
        (find(200, """{"status":"success","product":{$fields}}""") as LookupResult.Found).product

    @Test
    fun `only the barcode is sent`() = runTest {
        var sent = ""
        OpenFoodFacts { sent = it; HttpAnswer(404, "") }.find("4006381333931")
        assertTrue(sent.startsWith("/api/v3/product/4006381333931?cc=tw&lc=zh&fields=product_name,"))
    }

    @Test
    fun `reads numbers per hundred with serving and package sizes`() = runTest {
        val found = product(
            """"product_name":" 測試餅乾 ","serving_quantity":"30","product_quantity":150,"product_quantity_unit":"g",
            "nutriments":{"energy-kcal_100g":450,"proteins_100g":6,"carbohydrates_100g":"60.5","fat_100g":20}""",
        )
        assertEquals("測試餅乾", found.name)
        assertEquals(listOf(135, 675, 450), found.amounts.map { it.energy?.kcal })
        assertEquals(Nutrients(6.0, 60.5, 20.0), found.amounts.last().nutrients)
    }

    @Test
    fun `reads the newer nutrition structure`() = runTest {
        val found = product(
            """"product_name":"","brands":"測試品牌","product_quantity":500,"nutrition":{"aggregated_set":{"per":"100ml",
            "nutrients":{"energy-kj":{"value":100},"carbohydrates":{"value_computed":5.5}}}}""",
        )
        assertEquals("測試品牌", found.name)
        assertEquals(listOf(AmountKind.PACKAGE to 120, AmountKind.HUNDRED to 24), found.amounts.map { it.kind to it.energy?.kcal })
        assertEquals(setOf(SizeUnit.MILLILITER), found.amounts.map { it.unit }.toSet())
    }

    @Test
    fun `reads numbers that are only given per serving`() = runTest {
        val found = product(""""product_name":"測試","nutriments":{"energy-kcal_serving":80}""")
        assertEquals(listOf(AmountKind.SERVING to 80), found.amounts.map { it.kind to it.energy?.kcal })
    }

    @Test
    fun `a product without numbers has no amounts`() = runTest {
        assertTrue(product(""""product_name":"測試","nutriments":{},"product_quantity":null""").amounts.isEmpty())
    }

    @Test
    fun `answers without a product are told apart from failures`() = runTest {
        assertEquals(LookupResult.Unknown, find(404, """{"status":"failure"}"""))
        assertEquals(LookupResult.Unknown, find(302, ""))
        assertEquals(LookupResult.Unknown, find(200, """{"status":"failure","result":{"id":"product_not_found"}}"""))
        assertEquals(LookupResult.Unknown, find(200, """{"product":{"nutriments":{}}}"""))
        assertEquals(LookupResult.Unavailable, find(429, ""))
        assertEquals(LookupResult.Unavailable, find(503, "<html>"))
        assertEquals(LookupResult.Unavailable, find(200, "<html>"))
        assertEquals(LookupResult.Offline, OpenFoodFacts { throw IOException() }.find("4006381333931"))
    }
}
