package io.github.jyunlion.healthhub.garmin

import io.github.jyunlion.healthhub.core.synced.DailyActivity
import io.github.jyunlion.healthhub.core.synced.EnergyBurned
import io.github.jyunlion.healthhub.core.synced.EnergyGoal
import io.github.jyunlion.healthhub.core.synced.Sleep
import io.github.jyunlion.healthhub.core.synced.WeightReading
import io.github.jyunlion.healthhub.core.synced.Workout
import io.github.jyunlion.healthhub.core.synced.WorkoutKind
import java.time.DateTimeException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeParseException
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

object GarminJson {
    data class Page<T>(val items: List<T>, val received: Int)

    private const val GRAMS_ABOVE = 1_000.0
    private const val GRAMS_PER_KILOGRAM = 1_000.0

    fun dailyActivities(body: String): List<DailyActivity> {
        if (body.isBlank()) return emptyList()
        return JSONObject(body).getJSONArray("data").objects().mapNotNull { item ->
            val date = item.date("calendarDate")
            val steps = item.optJSONObject("movement")?.optJSONObject("steps")?.count("value")
            val restingHeartRate = item.optJSONObject("heartRate")?.positiveInt("restingValue")
            val burned = item.optJSONObject("calories")?.burned()
            if (steps == null && restingHeartRate == null && burned == null) {
                null
            } else {
                DailyActivity(date, steps, restingHeartRate, burned)
            }
        }
    }

    fun energyGoal(body: String, date: LocalDate): EnergyGoal? {
        if (body.isBlank()) return null
        val day = JSONObject(body)
        if (day.length() == 0) return null
        if (!day.has("dailyNutritionGoals") && !day.has("mealDate")) throw JSONException("dailyNutritionGoals")
        val goals = day.optJSONObject("dailyNutritionGoals") ?: return null
        if (!goals.has("calories")) throw JSONException("calories")
        return goals.positiveInt("calories")?.let { EnergyGoal(date, it) }
    }

    fun sleeps(body: String): List<Sleep> {
        if (body.isBlank()) return emptyList()
        return JSONArray(body).objects().mapNotNull { item ->
            val date = item.date("calendarDate")
            val asleep = item.seconds("sleepTimeSeconds")?.takeIf { !it.isZero } ?: return@mapNotNull null
            val startedAt = item.instant("sleepStartTimestampGMT")
            Sleep(
                date = date,
                asleep = asleep,
                startedAt = startedAt,
                endedAt = item.instant("sleepEndTimestampGMT"),
                offset = offset(startedAt, item.instant("sleepStartTimestampLocal")),
                deep = item.seconds("deepSleepSeconds"),
                light = item.seconds("lightSleepSeconds"),
                rem = item.seconds("remSleepSeconds"),
                awake = item.seconds("awakeSleepSeconds"),
                score = item.optJSONObject("sleepScores")?.optJSONObject("overall")?.positiveInt("value"),
            )
        }
    }

    fun workouts(body: String): Page<Workout> {
        if (body.isBlank()) return Page(emptyList(), 0)
        val items = JSONArray(body).objects()
        return Page(
            items = items.map { item ->
                val id = item.getLong("activityId")
                val startedAt = item.instant("startTimeGMT") ?: throw JSONException("startTimeGMT")
                val offset = offset(startedAt, item.instant("startTimeLocal")) ?: throw JSONException("startTimeLocal")
                Workout(
                    externalId = id.toString(),
                    kind = kind(item.optJSONObject("activityType")?.optString("typeKey").orEmpty()),
                    name = item.text("activityName"),
                    startedAt = startedAt,
                    offset = offset,
                    duration = item.seconds("duration"),
                    distanceMeters = item.number("distance")?.takeIf { it > 0 },
                    averageHeartRate = item.positiveInt("averageHR"),
                    maxHeartRate = item.positiveInt("maxHR"),
                )
            },
            received = items.size,
        )
    }

    fun weights(body: String): List<WeightReading> {
        if (body.isBlank()) return emptyList()
        return JSONObject(body).getJSONArray("dailyWeightSummaries").objects().flatMap { day ->
            day.optJSONArray("allWeightMetrics")?.objects()
                ?: listOfNotNull(day.optJSONObject("latestWeight"))
        }.mapNotNull { item ->
            val date = item.date("calendarDate")
            val measuredAt = item.instant("timestampGMT") ?: throw JSONException("timestampGMT")
            val value = item.number("weight")?.takeIf { it > 0 } ?: return@mapNotNull null
            WeightReading(
                externalId = item.optLong("samplePk").takeIf { it > 0 }?.toString()
                    ?: measuredAt.toEpochMilli().toString(),
                measuredAt = measuredAt,
                date = date,
                kilograms = if (value > GRAMS_ABOVE) value / GRAMS_PER_KILOGRAM else value,
            )
        }
    }

    fun kind(typeKey: String): WorkoutKind = when {
        "running" in typeKey || typeKey == "virtual_run" -> WorkoutKind.RUN
        "cycling" in typeKey || "biking" in typeKey || typeKey == "virtual_ride" || typeKey == "bmx" ->
            WorkoutKind.RIDE
        "walking" in typeKey || typeKey == "hiking" -> WorkoutKind.WALK
        "swimming" in typeKey -> WorkoutKind.SWIM
        typeKey == "strength_training" -> WorkoutKind.STRENGTH
        else -> WorkoutKind.OTHER
    }

    private fun JSONObject.burned(): EnergyBurned? =
        positiveInt("burnedTotal")?.let { EnergyBurned(it, count("burnedActive"), positiveInt("burnedResting")) }

    private fun offset(gmt: Instant?, local: Instant?): ZoneOffset? {
        if (gmt == null || local == null) return null
        return try {
            ZoneOffset.ofTotalSeconds(Duration.between(gmt, local).seconds.toInt())
        } catch (_: DateTimeException) {
            null
        }
    }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map(::getJSONObject)

    private fun JSONObject.text(name: String): String? =
        if (isNull(name)) null else optString(name).trim().ifEmpty { null }

    private fun JSONObject.number(name: String): Double? = (opt(name) as? Number)?.toDouble()

    private fun JSONObject.count(name: String): Int? = number(name)?.takeIf { it >= 0 }?.roundToInt()

    private fun JSONObject.positiveInt(name: String): Int? = count(name)?.takeIf { it > 0 }

    private fun JSONObject.seconds(name: String): Duration? =
        number(name)?.takeIf { it >= 0 }?.let { Duration.ofSeconds(it.toLong()) }

    private fun JSONObject.date(name: String): LocalDate = try {
        LocalDate.parse(getString(name))
    } catch (_: DateTimeParseException) {
        throw JSONException(name)
    }

    private fun JSONObject.instant(name: String): Instant? {
        val text = text(name) ?: return null
        val millis = number(name)?.toLong() ?: text.toLongOrNull()
        return millis?.let(Instant::ofEpochMilli) ?: utcInstant(text)
    }

    private fun utcInstant(text: String): Instant? = try {
        LocalDateTime.parse(text.removeSuffix("Z").replace(' ', 'T')).toInstant(ZoneOffset.UTC)
    } catch (_: DateTimeParseException) {
        null
    }
}
