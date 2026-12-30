package io.github.jyunlion.healthhub.product

import io.github.jyunlion.healthhub.core.journal.EntryRules
import io.github.jyunlion.healthhub.core.product.NutritionFacts
import io.github.jyunlion.healthhub.core.product.PackageLabel
import io.github.jyunlion.healthhub.core.product.ProductOrigin
import io.github.jyunlion.healthhub.core.product.ScannedProduct
import io.github.jyunlion.healthhub.core.product.SizeUnit
import io.github.jyunlion.healthhub.remote.HttpAnswer
import io.github.jyunlion.healthhub.remote.httpCall
import java.io.IOException
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import org.json.JSONException
import org.json.JSONObject

sealed interface LookupResult {
    data class Found(val product: ScannedProduct) : LookupResult
    data object Unknown : LookupResult
    data object Offline : LookupResult
    data object Unavailable : LookupResult
}

fun interface ProductLookup {
    suspend fun find(barcode: String): LookupResult
}

fun interface ProductHttp {
    @Throws(IOException::class)
    suspend fun get(path: String): HttpAnswer
}

class UrlConnectionProductHttp(
    private val appVersion: String,
    private val baseUrl: String = "https://world.openfoodfacts.org",
) : ProductHttp {
    override suspend fun get(path: String): HttpAnswer = httpCall(
        url = baseUrl + path,
        method = "GET",
        headers = mapOf("User-Agent" to "PersonalFoodLog/$appVersion", "Accept" to "application/json"),
    )
}

class OpenFoodFacts(private val http: ProductHttp) : ProductLookup {
    override suspend fun find(barcode: String): LookupResult = try {
        val answer = http.get("/api/v3/product/$barcode?cc=tw&lc=zh&fields=$FIELDS")
        when (answer.status) {
            in 200..299 -> read(barcode, JSONObject(answer.body))
            in 300..399, HTTP_NOT_FOUND -> LookupResult.Unknown
            else -> LookupResult.Unavailable
        }
    } catch (_: IOException) {
        LookupResult.Offline
    } catch (_: JSONException) {
        LookupResult.Unavailable
    }

    private fun read(barcode: String, answer: JSONObject): LookupResult {
        val product = answer.optJSONObject("product")?.takeIf { it.length() > 0 } ?: return LookupResult.Unknown
        val name = listOf("product_name", "brands")
            .firstNotNullOfOrNull { product.textOrNull(it) }
            .orEmpty()
        val found = ScannedProduct(barcode, name.take(EntryRules.MAX_NAME_LENGTH), ProductOrigin.ONLINE, label(product).amounts)
        return if (found.name.isEmpty() && found.amounts.isEmpty()) LookupResult.Unknown else LookupResult.Found(found)
    }

    private fun label(product: JSONObject): PackageLabel {
        val aggregated = product.optJSONObject("nutrition")?.optJSONObject("aggregated_set")
        val per = aggregated?.textOrNull("per")
        val current = aggregated?.optJSONObject("nutrients")?.let { nutrients ->
            facts { nutrients.optJSONObject(it)?.let { nutrient -> nutrient.numberOrNull("value") ?: nutrient.numberOrNull("value_computed") } }
        }
        val older = product.optJSONObject("nutriments")
        val units = listOf("serving_quantity_unit", "product_quantity_unit").mapNotNull(product::textOrNull)
        return PackageLabel(
            hundred = current?.takeIf { per in PER_HUNDRED } ?: facts { older?.numberOrNull("${it}_100g") },
            serving = current?.takeIf { per == "serving" } ?: facts { older?.numberOrNull("${it}_serving") },
            servingSize = product.numberOrNull("serving_quantity")?.takeIf { it > 0 },
            packageSize = product.numberOrNull("product_quantity")?.takeIf { it > 0 },
            unit = if (per == "100ml" || units.firstOrNull() == "ml") SizeUnit.MILLILITER else SizeUnit.GRAM,
        )
    }

    private fun facts(number: (String) -> Double?) = NutritionFacts(
        kcal = number("energy-kcal") ?: number("energy-kj")?.div(KILOJOULES_PER_KCAL),
        protein = number("proteins"),
        carbs = number("carbohydrates"),
        fat = number("fat"),
    )

    private companion object {
        const val FIELDS = "product_name,brands,nutriments,nutrition,serving_quantity,serving_quantity_unit," +
            "product_quantity,product_quantity_unit"
        const val KILOJOULES_PER_KCAL = 4.184
        val PER_HUNDRED = setOf("100g", "100ml")
    }
}

private fun JSONObject.numberOrNull(name: String): Double? = optDouble(name).takeIf(Double::isFinite)

private fun JSONObject.textOrNull(name: String): String? =
    (opt(name) as? String)?.trim()?.takeIf(String::isNotEmpty)
