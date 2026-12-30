package io.github.jyunlion.healthhub.garmin

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jyunlion.healthhub.core.synced.DailyActivity
import io.github.jyunlion.healthhub.core.synced.EnergyBurned
import io.github.jyunlion.healthhub.core.synced.EnergyGoal
import io.github.jyunlion.healthhub.core.synced.Sleep
import io.github.jyunlion.healthhub.core.synced.WeightReading
import io.github.jyunlion.healthhub.core.synced.Workout
import io.github.jyunlion.healthhub.core.synced.WorkoutKind
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GarminJsonTest {
    private val day = LocalDate.of(2026, 3, 10)
    private val taipei = ZoneOffset.ofHours(8)

    @Test
    fun `reads daily activity and keeps missing values missing`() {
        val body = """{"data":[
            {"calendarDate":"2026-03-10","movement":{"steps":{"value":8123,"goal":9000}},
             "heartRate":{"minValue":48,"restingValue":55}},
            {"calendarDate":"2026-03-09","movement":{"steps":{"value":0}},"heartRate":{"restingValue":null}},
            {"calendarDate":"2026-03-08","movement":{"steps":null},"heartRate":null}]}"""
        assertEquals(
            listOf(DailyActivity(day, 8123, 55), DailyActivity(day.minusDays(1), 0, null)),
            GarminJson.dailyActivities(body),
        )
    }

    @Test
    fun `reads burned energy and treats a missing total as missing`() {
        val body = """{"data":[
            {"calendarDate":"2026-03-10","calories":{"burnedTotal":2150.0,"burnedActive":400.4,"burnedResting":1750}},
            {"calendarDate":"2026-03-09","calories":{"burnedTotal":1800,"burnedActive":0}},
            {"calendarDate":"2026-03-08","calories":{"burnedTotal":0,"burnedResting":null}},
            {"calendarDate":"2026-03-07","calories":null}]}"""
        assertEquals(
            listOf(
                DailyActivity(day, null, null, EnergyBurned(2_150, 400, 1_750)),
                DailyActivity(day.minusDays(1), null, null, EnergyBurned(1_800, 0, null)),
            ),
            GarminJson.dailyActivities(body),
        )
    }

    @Test
    fun `reads the goal that does not move with exercise`() {
        val body = """{"mealDate":"2026-03-10","dailyNutritionGoals":{"calories":2000,"adjustedCalories":2400}}"""
        assertEquals(EnergyGoal(day, 2_000), GarminJson.energyGoal(body, day))
        listOf("", "{}", """{"mealDate":"2026-03-10"}""", """{"dailyNutritionGoals":null}""", """{"dailyNutritionGoals":{"calories":null}}""")
            .forEach { assertEquals(null, GarminJson.energyGoal(it, day)) }
    }

    @Test
    fun `reads sleep with its own offset and skips days without sleep`() {
        val start = Instant.parse("2026-03-09T15:40:00Z")
        val end = Instant.parse("2026-03-09T23:05:00Z")
        val body = """[
            {"calendarDate":"2026-03-10","sleepTimeSeconds":25920,"deepSleepSeconds":4800,
             "lightSleepSeconds":15720,"remSleepSeconds":5400,"awakeSleepSeconds":null,
             "sleepStartTimestampGMT":${start.toEpochMilli()},
             "sleepEndTimestampGMT":"${end.toEpochMilli()}",
             "sleepStartTimestampLocal":${start.plusSeconds(28_800).toEpochMilli()},
             "sleepScores":{"overall":{"value":82}}},
            {"calendarDate":"2026-03-09","sleepTimeSeconds":null},
            {"calendarDate":"2026-03-08","sleepTimeSeconds":0}]"""
        assertEquals(
            listOf(
                Sleep(
                    day, Duration.ofSeconds(25_920), start, end, taipei, Duration.ofSeconds(4_800),
                    Duration.ofSeconds(15_720), Duration.ofSeconds(5_400), null, 82,
                ),
            ),
            GarminJson.sleeps(body),
        )
    }

    @Test
    fun `reads workouts in their local day`() {
        val body = """[{"activityId":11,"activityName":"Run","startTimeGMT":"2026-03-09 23:30:00",
            "startTimeLocal":"2026-03-10 07:30:00","activityType":{"typeKey":"trail_running"},
            "distance":5200.5,"duration":1925.7,"averageHR":140.0,"maxHR":null}]"""
        val page = GarminJson.workouts(body)
        assertEquals(1, page.received)
        assertEquals(
            Workout(
                "11", WorkoutKind.RUN, "Run", Instant.parse("2026-03-09T23:30:00Z"), taipei,
                Duration.ofSeconds(1_925), 5200.5, 140, null,
            ),
            page.items.single(),
        )
        assertEquals(day, page.items.single().date)
    }

    @Test
    fun `reads weight in kilograms or grams`() {
        val at = Instant.parse("2026-03-09T23:00:00Z")
        val body = """{"dailyWeightSummaries":[{"summaryDate":"2026-03-10","allWeightMetrics":[
            {"samplePk":21,"calendarDate":"2026-03-10","weight":60.5,"timestampGMT":${at.toEpochMilli()}},
            {"samplePk":22,"calendarDate":"2026-03-10","weight":60400,"timestampGMT":${at.toEpochMilli()}},
            {"samplePk":23,"calendarDate":"2026-03-10","weight":null,"timestampGMT":${at.toEpochMilli()}}]}]}"""
        assertEquals(
            listOf(WeightReading("21", at, day, 60.5), WeightReading("22", at, day, 60.4)),
            GarminJson.weights(body),
        )
    }

    @Test
    fun `an empty body means no data`() {
        assertEquals(0, GarminJson.sleeps("").size + GarminJson.dailyActivities("").size + GarminJson.weights("").size)
        assertEquals(0, GarminJson.workouts("").received)
    }

    @Test
    fun `a changed format is an error instead of an empty result`() {
        listOf<() -> Any?>(
            { GarminJson.dailyActivities("{}") },
            { GarminJson.dailyActivities("""{"data":[{"date":"2026-03-10"}]}""") },
            { GarminJson.sleeps("""{"message":"x"}""") },
            { GarminJson.sleeps("""[{"calendarDate":"March 10"}]""") },
            { GarminJson.workouts("""[{"activityId":11}]""") },
            { GarminJson.weights("""{"items":[]}""") },
            { GarminJson.weights("<html>") },
            { GarminJson.energyGoal("""{"message":"x"}""", day) },
            { GarminJson.energyGoal("""{"dailyNutritionGoals":{"energy":2000}}""", day) },
        ).forEach { read -> assertEquals(JSONException::class.java, runCatching(read).exceptionOrNull()?.javaClass) }
    }

    @Test
    fun `maps activity types`() {
        val expected = mapOf(
            "running" to WorkoutKind.RUN,
            "road_biking" to WorkoutKind.RIDE,
            "indoor_cycling" to WorkoutKind.RIDE,
            "hiking" to WorkoutKind.WALK,
            "lap_swimming" to WorkoutKind.SWIM,
            "strength_training" to WorkoutKind.STRENGTH,
            "yoga" to WorkoutKind.OTHER,
            "" to WorkoutKind.OTHER,
        )
        assertEquals(expected, expected.mapValues { GarminJson.kind(it.key) })
    }
}
