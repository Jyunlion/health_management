package io.github.jyunlion.healthhub.estimate

import android.net.Uri
import io.github.jyunlion.healthhub.core.journal.Nutrients
import io.github.jyunlion.healthhub.garmin.FakeApiKeyStore
import io.github.jyunlion.healthhub.remote.ApiKeyStore

class FakeEstimator : MealEstimator {
    val inputs = mutableListOf<MealInput>()
    val results = ArrayDeque<EstimateResult>()

    override suspend fun check(apiKey: String): EstimateError? =
        if (apiKey == "good") null else EstimateError.KEY_REJECTED

    override suspend fun estimate(apiKey: String, input: MealInput): EstimateResult {
        inputs += input
        return results.removeFirst()
    }
}

val sampleEstimate = MealEstimate(
    name = "牛肉麵",
    kcal = 650,
    range = 500..800,
    nutrients = Nutrients(protein = 30.0, carbs = 80.0, fat = 20.0),
    assumptions = "以一般碗裝份量計，湯沒喝完",
)

fun estimatesWith(estimator: MealEstimator = FakeEstimator(), keys: ApiKeyStore = FakeApiKeyStore()) =
    EstimateViewModel(
        keys,
        estimator,
        object : PhotoReader {
            override suspend fun read(photo: Uri, smallPrint: Boolean): ByteArray? = byteArrayOf(1).takeIf { photo.path == "/ok" }
        },
    )
