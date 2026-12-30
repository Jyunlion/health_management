package io.github.jyunlion.healthhub.estimate

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jyunlion.healthhub.core.journal.Nutrients
import io.github.jyunlion.healthhub.remote.HttpAnswer
import java.io.IOException
import java.util.Base64
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ClaudeMealEstimatorTest {
    private val input = MealInput("synthetic meal")

    private fun answering(status: Int, body: String) = ClaudeMealEstimator { _, _, _, _ -> HttpAnswer(status, body) }

    private fun message(meal: String, stopReason: String = "end_turn") = JSONObject()
        .put("stop_reason", stopReason)
        .put(
            "content",
            JSONArray()
                .put(JSONObject().put("type", "thinking").put("thinking", ""))
                .put(JSONObject().put("type", "text").put("text", meal)),
        )
        .toString()

    private fun meal(
        kcal: String = "654.4",
        low: String = "500",
        high: String = "800",
        fat: String = "null",
        isFood: Boolean = true,
    ) = """{"is_food":$isFood,"name":" 牛肉麵 ","kcal":$kcal,"kcal_low":$low,"kcal_high":$high,
        "protein_g":30.4,"carbs_g":80,"fat_g":$fat,"assumptions":"一碗"}"""

    private suspend fun errorOf(status: Int, body: String) =
        (answering(status, body).estimate("k", input) as EstimateResult.Failed).error

    private suspend fun estimateOf(meal: String) =
        (answering(200, message(meal)).estimate("k", input) as EstimateResult.Estimated).estimate

    @Test
    fun `sends only the meal and asks for a fixed shape`() = runTest {
        var sent: JSONObject? = null
        val estimator = ClaudeMealEstimator { method, path, key, body ->
            assertEquals(listOf("POST", "/v1/messages", "k"), listOf(method, path, key))
            sent = JSONObject(checkNotNull(body))
            HttpAnswer(200, message(meal()))
        }
        estimator.estimate("k", MealInput("半碗飯", byteArrayOf(1, 2, 3)))
        val request = checkNotNull(sent)
        assertEquals("claude-sonnet-5-6", request.getString("model"))
        val messages = request.getJSONArray("messages")
        assertEquals(1, messages.length())
        val content = messages.getJSONObject(0).getJSONArray("content")
        assertEquals(2, content.length())
        val source = content.getJSONObject(0).getJSONObject("source")
        assertEquals("image/jpeg", source.getString("media_type"))
        assertEquals(listOf<Byte>(1, 2, 3), Base64.getDecoder().decode(source.getString("data")).toList())
        assertEquals("半碗飯", content.getJSONObject(1).getString("text"))
        val schema = request.getJSONObject("output_config").getJSONObject("format").getJSONObject("schema")
        assertFalse(schema.getBoolean("additionalProperties"))
        assertEquals(schema.getJSONObject("properties").length(), schema.getJSONArray("required").length())
    }

    @Test
    fun `reads an estimate without false precision`() = runTest {
        assertEquals(
            MealEstimate("牛肉麵", 650, 500..800, Nutrients(30.0, 80.0, null), "一碗"),
            estimateOf(meal()),
        )
    }

    @Test
    fun `numbers that make no sense are dropped, not turned into zero`() = runTest {
        val estimate = estimateOf(meal(low = "700", fat = "5000"))
        assertNull(estimate.range)
        assertNull(estimate.nutrients.fat)
        assertEquals(EstimateError.UNREADABLE_ANSWER, errorOf(200, message(meal(kcal = "null"))))
        assertEquals(EstimateError.UNREADABLE_ANSWER, errorOf(200, message(meal(kcal = "99999"))))
    }

    @Test
    fun `answers that cannot be used are explained`() = runTest {
        assertEquals(EstimateError.NOT_FOOD, errorOf(200, message(meal(kcal = "null", isFood = false))))
        assertEquals(EstimateError.REFUSED, errorOf(200, """{"stop_reason":"refusal","content":[]}"""))
        assertEquals(EstimateError.UNREADABLE_ANSWER, errorOf(200, message("{\"is_food\":", "max_tokens")))
        assertEquals(
            EstimateError.UNREADABLE_ANSWER,
            errorOf(200, """{"stop_reason":"schema_enforcement_failed","content":[]}"""),
        )
        assertEquals(EstimateError.UNREADABLE_ANSWER, errorOf(200, "<html>"))
    }

    @Test
    fun `service problems are told apart`() = runTest {
        assertEquals(EstimateError.KEY_REJECTED, errorOf(401, ""))
        assertEquals(EstimateError.NO_CREDIT, errorOf(402, ""))
        assertEquals(EstimateError.NO_CREDIT, errorOf(400, "Your credit balance is too low"))
        assertEquals(EstimateError.UNREADABLE_ANSWER, errorOf(400, "invalid"))
        assertEquals(EstimateError.NOT_ALLOWED, errorOf(403, ""))
        assertEquals(EstimateError.RATE_LIMITED, errorOf(429, ""))
        assertEquals(EstimateError.SERVER, errorOf(529, ""))
        val offline = ClaudeMealEstimator { _, _, _, _ -> throw IOException() }
        assertEquals(EstimateResult.Failed(EstimateError.OFFLINE), offline.estimate("k", input))
        assertEquals(EstimateError.OFFLINE, offline.check("k"))
        assertNull(answering(200, "{}").check("k"))
        assertEquals(EstimateError.KEY_REJECTED, answering(401, "").check("k"))
    }

    @Test
    fun `a key with characters no key can have is never sent`() = runTest {
        val estimator = ClaudeMealEstimator { _, _, _, _ -> error("sent") }
        listOf("", "金鑰", "a\nb", "a b").forEach {
            assertEquals(EstimateError.KEY_REJECTED, estimator.check(it))
        }
    }

    @Test
    fun `a label is copied exactly and asked for with its own shape`() = runTest {
        var sent: JSONObject? = null
        val label = """{"is_label":true,"name":"測試餅乾","unit":"g","kcal":133.4,"protein_g":2,"carbs_g":null,"fat_g":6,
            "kcal_100":444.7,"protein_100":6.7,"carbs_100":null,"fat_100":20,"serving_size":30,"servings":5}"""
        val estimator = ClaudeMealEstimator { _, _, _, body ->
            sent = JSONObject(checkNotNull(body))
            HttpAnswer(200, message(label))
        }
        val read = estimator.estimate("k", MealInput("", byteArrayOf(1), isLabel = true)) as EstimateResult.LabelRead
        assertEquals("測試餅乾", read.name)
        assertEquals(listOf(133, 667, 445), read.label.amounts.map { it.energy?.kcal })
        val schema = checkNotNull(sent).getJSONObject("output_config").getJSONObject("format").getJSONObject("schema")
        assertEquals(13, schema.getJSONArray("required").length())
        assertEquals(
            EstimateResult.Failed(EstimateError.NOT_LABEL),
            answering(200, message("""{"is_label":false,"name":""}""")).estimate("k", MealInput("", byteArrayOf(1), isLabel = true)),
        )
    }
}
