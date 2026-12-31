package io.github.jyunlion.healthhub.healthconnect

import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Mass
import io.github.jyunlion.healthhub.core.synced.DailyActivity
import io.github.jyunlion.healthhub.core.synced.WorkoutKind
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HealthConnectRecordsTest {
    private val zone = ZoneId.of("Asia/Taipei")
    private val taipei = ZoneOffset.ofHours(8)
    private val day = LocalDate.of(2026, 3, 10)

    private fun at(text: String) = Instant.parse(text)

    private fun sleep(start: Instant, end: Instant, vararg stages: SleepSessionRecord.Stage) = SleepSessionRecord(
        start, taipei, end, taipei, Metadata.manualEntry(), stages = stages.toList(),
    )

    private fun session(start: Instant, minutes: Long, origin: String) = ExerciseSessionRecord(
        startTime = start,
        startZoneOffset = null,
        endTime = start.plusSeconds(minutes * 60),
        endZoneOffset = null,
        metadata = metadata(origin),
        exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_RUNNING,
    )

    private fun metadata(origin: String): Metadata = Metadata::class.java.declaredConstructors
        .first { it.parameterCount == 7 }
        .apply { isAccessible = true }
        .newInstance(0, "$origin-id", DataOrigin(origin), Instant.EPOCH, null, 0L, null) as Metadata

    @Test
    fun `days without values are missing`() {
        assertNull(HealthConnectRecords.activity(day, null, null))
        assertEquals(DailyActivity(day, 0, null), HealthConnectRecords.activity(day, 0, null))
    }

    @Test
    fun `sleep counts sleeping stages and belongs to the wake day`() {
        val start = at("2026-03-09T15:00:00Z")
        val main = sleep(
            start,
            start.plusSeconds(4 * 3600),
            SleepSessionRecord.Stage(start, start.plusSeconds(3600), SleepSessionRecord.STAGE_TYPE_LIGHT),
            SleepSessionRecord.Stage(start.plusSeconds(3600), start.plusSeconds(7200), SleepSessionRecord.STAGE_TYPE_AWAKE),
            SleepSessionRecord.Stage(start.plusSeconds(7200), start.plusSeconds(14_400), SleepSessionRecord.STAGE_TYPE_DEEP),
        )
        val nap = sleep(at("2026-03-10T05:00:00Z"), at("2026-03-10T06:00:00Z"))
        val result = HealthConnectRecords.mainSleeps(listOf(nap, main), zone).single()
        assertEquals(day, result.date)
        assertEquals(Duration.ofHours(3), result.asleep)
        assertEquals(Duration.ofHours(2), result.deep)
        assertEquals(Duration.ofHours(1), result.awake)
        assertNull(result.rem)
    }

    @Test
    fun `sleep without stages uses the session length`() {
        val nap = sleep(at("2026-03-10T05:00:00Z"), at("2026-03-10T06:00:00Z"))
        assertEquals(Duration.ofHours(1), HealthConnectRecords.mainSleeps(listOf(nap), zone).single().asleep)
    }

    @Test
    fun `the same workout from two apps counts once`() {
        val start = at("2026-03-10T00:00:00Z")
        val watch = session(start, 60, "watch")
        val phone = session(start.plusSeconds(120), 50, "phone")
        val later = session(start.plusSeconds(3_500), 30, "phone2")
        assertEquals(listOf(watch, later), HealthConnectRecords.distinctSessions(listOf(phone, watch, later)))
    }

    @Test
    fun `workouts and weights without an offset use the phone zone`() {
        val workout = HealthConnectRecords.workout(session(at("2026-03-09T23:30:00Z"), 30, "watch"), 0.0, zone)
        assertEquals(day, workout.date)
        assertEquals(WorkoutKind.RUN, workout.kind)
        assertNull(workout.distanceMeters)
        val weight = WeightRecord(at("2026-03-09T23:00:00Z"), null, Mass.grams(60_500.0), Metadata.manualEntry())
        val reading = HealthConnectRecords.weight(weight, zone)
        assertEquals(day, reading.date)
        assertEquals(60.5, reading.kilograms, 0.001)
    }
}
