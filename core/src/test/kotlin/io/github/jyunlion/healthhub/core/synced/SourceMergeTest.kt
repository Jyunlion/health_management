package io.github.jyunlion.healthhub.core.synced

import io.github.jyunlion.healthhub.core.synced.Source.GARMIN
import io.github.jyunlion.healthhub.core.synced.Source.HEALTH_CONNECT
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SourceMergeTest {
    private val date = LocalDate.of(2026, 3, 10)
    private val eight = Instant.parse("2026-03-10T00:00:00Z")

    private fun workout(source: Source, startMinute: Long, minutes: Long?) = Sourced(
        source,
        Workout(
            "$source-$startMinute", WorkoutKind.RUN, null, eight.plusSeconds(startMinute * 60),
            ZoneOffset.ofHours(8), minutes?.let(Duration::ofMinutes), null, null, null,
        ),
    )

    private fun weight(source: Source, minute: Long, kilograms: Double) =
        Sourced(source, WeightReading("$source-$minute", eight.plusSeconds(minute * 60), date, kilograms))

    private fun sleep(source: Source, minutes: Long) = Sourced(
        source,
        Sleep(date, Duration.ofMinutes(minutes), null, null, null, null, null, null, null, null),
    )

    @Test
    fun `one source per value and never a sum`() {
        val day = SourceMerge.day(
            date,
            listOf(
                Sourced(HEALTH_CONNECT, DailyActivity(date, 7_900, 57)),
                Sourced(GARMIN, DailyActivity(date, 8_000, null)),
            ),
            listOf(sleep(HEALTH_CONNECT, 400), sleep(GARMIN, 420)),
            emptyList(),
            emptyList(),
        )
        assertEquals(Sourced(GARMIN, 8_000), day.steps)
        assertEquals(Sourced(HEALTH_CONNECT, 57), day.restingHeartRate)
        assertEquals(sleep(GARMIN, 420), day.sleep)
    }

    @Test
    fun `zero steps from the preferred source is a value`() {
        val activities = listOf(
            Sourced(GARMIN, DailyActivity(date, 0, null)),
            Sourced(HEALTH_CONNECT, DailyActivity(date, 10, null)),
        )
        val day = SourceMerge.day(date, activities, emptyList(), emptyList(), emptyList())
        assertEquals(Sourced(GARMIN, 0), day.steps)
    }

    @Test
    fun `the same workout from two sources is kept once`() {
        val garmin = workout(GARMIN, 0, 60)
        assertEquals(listOf(garmin), SourceMerge.workouts(listOf(workout(HEALTH_CONNECT, 2, 55), garmin)))
        assertEquals(listOf(garmin), SourceMerge.workouts(listOf(garmin, workout(HEALTH_CONNECT, 4, null))))
    }

    @Test
    fun `separate workouts and workouts of one source stay apart`() {
        val first = workout(GARMIN, 0, 60)
        val later = workout(HEALTH_CONNECT, 55, 30)
        assertEquals(listOf(later, first), SourceMerge.workouts(listOf(first, later)))
        val overlapping = workout(GARMIN, 10, 20)
        assertEquals(listOf(overlapping, first), SourceMerge.workouts(listOf(first, overlapping)))
    }

    @Test
    fun `the latest weight wins and a tie goes to the preferred source`() {
        val newest = weight(HEALTH_CONNECT, 60, 60.2)
        assertEquals(newest, SourceMerge.latestWeight(listOf(weight(GARMIN, 0, 60.5), newest)))
        val tie = weight(GARMIN, 60, 60.2)
        assertEquals(tie, SourceMerge.latestWeight(listOf(newest, tie)))
    }
}
