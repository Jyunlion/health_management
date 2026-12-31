package io.github.jyunlion.healthhub.healthconnect

import android.content.Context
import android.os.RemoteException
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import io.github.jyunlion.healthhub.core.synced.DailyActivity
import io.github.jyunlion.healthhub.core.synced.Sleep
import io.github.jyunlion.healthhub.core.synced.WeightReading
import io.github.jyunlion.healthhub.core.synced.Workout
import io.github.jyunlion.healthhub.synced.Dataset
import io.github.jyunlion.healthhub.synced.SyncBatch
import io.github.jyunlion.healthhub.synced.SyncError
import io.github.jyunlion.healthhub.synced.SyncException
import java.io.IOException
import java.time.LocalDate
import java.time.LocalTime
import java.time.Period
import java.time.ZoneId
import kotlin.reflect.KClass

enum class Availability { AVAILABLE, NEEDS_UPDATE, UNSUPPORTED }

interface HealthConnectReader {
    fun availability(): Availability

    suspend fun granted(): Set<String>

    suspend fun fetch(dataset: Dataset, dates: ClosedRange<LocalDate>): SyncBatch
}

object HealthConnectPermissions {
    val steps = HealthPermission.getReadPermission(StepsRecord::class)
    val restingHeartRate = HealthPermission.getReadPermission(RestingHeartRateRecord::class)
    val sleep = HealthPermission.getReadPermission(SleepSessionRecord::class)
    val exercise = HealthPermission.getReadPermission(ExerciseSessionRecord::class)
    val distance = HealthPermission.getReadPermission(DistanceRecord::class)
    val weight = HealthPermission.getReadPermission(WeightRecord::class)
    val all = setOf(steps, restingHeartRate, sleep, exercise, distance, weight)
}

class SystemHealthConnectReader(
    private val context: Context,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) : HealthConnectReader {
    private val client by lazy { HealthConnectClient.getOrCreate(context) }

    override fun availability(): Availability = when (HealthConnectClient.getSdkStatus(context)) {
        HealthConnectClient.SDK_AVAILABLE -> Availability.AVAILABLE
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> Availability.NEEDS_UPDATE
        else -> Availability.UNSUPPORTED
    }

    override suspend fun granted(): Set<String> = guarded { client.permissionController.getGrantedPermissions() }

    override suspend fun fetch(dataset: Dataset, dates: ClosedRange<LocalDate>): SyncBatch = guarded {
        val granted = client.permissionController.getGrantedPermissions()
        when (dataset) {
            Dataset.SLEEP -> {
                require(HealthConnectPermissions.sleep, granted)
                SyncBatch.Sleeps(dates, sleeps(dates))
            }
            Dataset.ACTIVITY -> SyncBatch.Activities(dates, activities(dates, granted))
            Dataset.WORKOUT -> {
                require(HealthConnectPermissions.exercise, granted)
                SyncBatch.Workouts(dates, workouts(dates, HealthConnectPermissions.distance in granted))
            }
            Dataset.WEIGHT -> {
                require(HealthConnectPermissions.weight, granted)
                SyncBatch.Weights(dates, weights(dates))
            }
            Dataset.ENERGY_GOAL -> throw SyncException(SyncError.NOT_ALLOWED)
        }
    }

    private suspend fun activities(dates: ClosedRange<LocalDate>, granted: Set<String>): List<DailyActivity> {
        val metrics = setOfNotNull(
            StepsRecord.COUNT_TOTAL.takeIf { HealthConnectPermissions.steps in granted },
            RestingHeartRateRecord.BPM_AVG.takeIf { HealthConnectPermissions.restingHeartRate in granted },
        )
        if (metrics.isEmpty()) throw SyncException(SyncError.NOT_ALLOWED)
        val range = TimeRangeFilter.between(
            dates.start.atStartOfDay(),
            dates.endInclusive.plusDays(1).atStartOfDay(),
        )
        return client.aggregateGroupByPeriod(AggregateGroupByPeriodRequest(metrics, range, Period.ofDays(1)))
            .mapNotNull { day ->
                HealthConnectRecords.activity(
                    day.startTime.toLocalDate(),
                    day.result[StepsRecord.COUNT_TOTAL],
                    day.result[RestingHeartRateRecord.BPM_AVG],
                )
            }
    }

    private suspend fun sleeps(dates: ClosedRange<LocalDate>): List<Sleep> =
        HealthConnectRecords.mainSleeps(read(SleepSessionRecord::class, dates.start.minusDays(1)..dates.endInclusive), zone())
            .filter { it.date in dates }

    private suspend fun workouts(dates: ClosedRange<LocalDate>, withDistance: Boolean): List<Workout> =
        HealthConnectRecords.distinctSessions(read(ExerciseSessionRecord::class, dates)).map { session ->
            val distance = if (withDistance) distance(session) else null
            HealthConnectRecords.workout(session, distance, zone())
        }.filter { it.date in dates }

    private suspend fun distance(session: ExerciseSessionRecord): Double? = client.aggregate(
        AggregateRequest(
            metrics = setOf(DistanceRecord.DISTANCE_TOTAL),
            timeRangeFilter = TimeRangeFilter.between(session.startTime, session.endTime),
            dataOriginFilter = setOf(session.metadata.dataOrigin),
        ),
    )[DistanceRecord.DISTANCE_TOTAL]?.inMeters

    private suspend fun weights(dates: ClosedRange<LocalDate>): List<WeightReading> =
        read(WeightRecord::class, dates).map { HealthConnectRecords.weight(it, zone()) }.filter { it.date in dates }

    private suspend fun <T : Record> read(type: KClass<T>, dates: ClosedRange<LocalDate>): List<T> {
        val range = TimeRangeFilter.between(
            dates.start.atStartOfDay(),
            dates.endInclusive.atTime(LocalTime.MAX),
        )
        val found = mutableListOf<T>()
        var page: String? = null
        do {
            val response = client.readRecords(ReadRecordsRequest(type, range, pageToken = page))
            found += response.records
            page = response.pageToken
        } while (!page.isNullOrEmpty())
        return found
    }

    private fun require(permission: String, granted: Set<String>) {
        if (permission !in granted) throw SyncException(SyncError.NOT_ALLOWED)
    }

    private suspend fun <T> guarded(block: suspend () -> T): T = try {
        block()
    } catch (_: SecurityException) {
        throw SyncException(SyncError.NOT_ALLOWED)
    } catch (_: RemoteException) {
        throw SyncException(SyncError.SERVER)
    } catch (_: IOException) {
        throw SyncException(SyncError.SERVER)
    } catch (_: IllegalStateException) {
        throw SyncException(SyncError.SERVER)
    }
}
