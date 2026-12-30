package io.github.jyunlion.healthhub.garmin

import io.github.jyunlion.healthhub.core.synced.DailyActivity
import io.github.jyunlion.healthhub.core.synced.EnergyGoal
import io.github.jyunlion.healthhub.core.synced.Sleep
import io.github.jyunlion.healthhub.core.synced.SyncWindow
import io.github.jyunlion.healthhub.core.synced.WeightReading
import io.github.jyunlion.healthhub.core.synced.Workout
import io.github.jyunlion.healthhub.remote.HttpAnswer
import io.github.jyunlion.healthhub.synced.Dataset
import io.github.jyunlion.healthhub.synced.SyncBatch
import io.github.jyunlion.healthhub.synced.SyncError
import io.github.jyunlion.healthhub.synced.SyncException
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException

class GarminClient(
    private val http: GarminHttp,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private var session: Session? = null

    suspend fun verify(apiKey: String) {
        if (apiKey.isEmpty() || apiKey.any { it !in '!'..'~' }) throw SyncException(SyncError.KEY_REJECTED)
        session = null
        token(apiKey)
    }

    suspend fun fetch(apiKey: String, dataset: Dataset, dates: ClosedRange<LocalDate>): SyncBatch = when (dataset) {
        Dataset.SLEEP ->
            SyncBatch.Sleeps(dates, SyncWindow.chunks(dates, SLEEP_DAYS).flatMap { sleeps(apiKey, it) })
        Dataset.ACTIVITY -> SyncBatch.Activities(dates, activities(apiKey, dates))
        Dataset.WORKOUT -> SyncBatch.Workouts(dates, workouts(apiKey, dates))
        Dataset.WEIGHT -> SyncBatch.Weights(dates, weights(apiKey, dates))
        Dataset.ENERGY_GOAL -> SyncBatch.Goal(dates, energyGoal(apiKey, dates.endInclusive))
    }

    private suspend fun activities(apiKey: String, dates: ClosedRange<LocalDate>): List<DailyActivity> =
        SyncWindow.chunks(dates, SUMMARY_DAYS).flatMap { chunk ->
            val body = get(
                apiKey,
                "/usersummary-service/v2/dailysummaries" +
                    "?startDate=${chunk.start}&endDate=${chunk.endInclusive}",
            )
            parse { GarminJson.dailyActivities(body) }
        }.within(dates, DailyActivity::date)

    private suspend fun sleeps(apiKey: String, dates: ClosedRange<LocalDate>): List<Sleep> {
        val body = get(
            apiKey,
            "/sleep-service/sleep/dailySleepSummariesByDate" +
                "?startDate=${dates.start}&endDate=${dates.endInclusive}",
        )
        return parse { GarminJson.sleeps(body) }.within(dates, Sleep::date)
    }

    private suspend fun workouts(apiKey: String, dates: ClosedRange<LocalDate>): List<Workout> {
        val found = mutableListOf<Workout>()
        var start = 0
        while (true) {
            val body = get(
                apiKey,
                "/activitylist-service/activities/search/activities" +
                    "?start=$start&limit=$PAGE&startDate=${dates.start}&endDate=${dates.endInclusive}",
            )
            val page = parse { GarminJson.workouts(body) }
            found += page.items
            if (page.received < PAGE) return found.within(dates, Workout::date)
            start += PAGE
        }
    }

    private suspend fun weights(apiKey: String, dates: ClosedRange<LocalDate>): List<WeightReading> =
        SyncWindow.chunks(dates, SUMMARY_DAYS).flatMap { chunk ->
            val body = get(
                apiKey,
                "/weight-service/weight/range/${chunk.start}/${chunk.endInclusive}?includeAll=true",
            )
            parse { GarminJson.weights(body) }
        }.within(dates, WeightReading::date)

    private suspend fun energyGoal(apiKey: String, date: LocalDate): EnergyGoal? {
        val answer = answer(apiKey, "/nutrition-service/food/logs/$date")
        if (answer.status == NOT_FOUND) return null
        val body = success(answer)
        return parse { GarminJson.energyGoal(body, date) }
    }

    private suspend fun get(apiKey: String, path: String): String = success(answer(apiKey, path))

    private suspend fun answer(apiKey: String, path: String): HttpAnswer {
        val known = session?.takeIf { it.apiKey == apiKey }
        var answer = send("GET", path, "Bearer ${known?.token ?: token(apiKey)}")
        if (answer.status == UNAUTHORIZED && known != null) {
            answer = send("GET", path, "Bearer ${token(apiKey)}")
        }
        return answer
    }

    private suspend fun token(apiKey: String): String {
        val answer = send("POST", TOKEN_PATH, "ApiKey $apiKey")
        if (answer.status == FORBIDDEN) throw SyncException(SyncError.KEY_REJECTED)
        val token = success(answer).trim()
        if (token.count { it == '.' } != 2 || token.any(Char::isWhitespace)) {
            throw SyncException(SyncError.UNEXPECTED_RESPONSE)
        }
        session = Session(apiKey, token)
        return token
    }

    private suspend fun send(method: String, path: String, authorization: String): HttpAnswer = try {
        http.send(method, path, authorization)
    } catch (_: IOException) {
        throw SyncException(SyncError.OFFLINE)
    }

    private fun success(answer: HttpAnswer): String = when (answer.status) {
        in 200..299 -> answer.body
        UNAUTHORIZED -> throw SyncException(SyncError.KEY_REJECTED)
        FORBIDDEN -> throw SyncException(SyncError.NOT_ALLOWED)
        TOO_MANY_REQUESTS -> throw SyncException(SyncError.RATE_LIMITED)
        in 500..599 -> throw SyncException(SyncError.SERVER)
        else -> throw SyncException(SyncError.UNEXPECTED_RESPONSE)
    }

    private suspend fun <T> parse(block: () -> T): T = try {
        withContext(dispatcher) { block() }
    } catch (_: JSONException) {
        throw SyncException(SyncError.UNEXPECTED_RESPONSE)
    }

    private fun <T> List<T>.within(dates: ClosedRange<LocalDate>, date: (T) -> LocalDate): List<T> =
        filter { date(it) in dates }

    private data class Session(val apiKey: String, val token: String)

    private companion object {
        const val TOKEN_PATH = "/personalapitoken-service/personal-api/personal-api-key/token"
        const val SLEEP_DAYS = 31L
        const val SUMMARY_DAYS = 365L
        const val PAGE = 100
        const val UNAUTHORIZED = 401
        const val FORBIDDEN = 403
        const val NOT_FOUND = 404
        const val TOO_MANY_REQUESTS = 429
    }
}
