package io.github.jyunlion.healthhub.healthconnect

import io.github.jyunlion.healthhub.synced.Dataset
import io.github.jyunlion.healthhub.synced.SyncBatch
import io.github.jyunlion.healthhub.synced.SyncError
import io.github.jyunlion.healthhub.synced.SyncException
import java.time.LocalDate

class FakeHealthConnectReader : HealthConnectReader {
    var availability = Availability.AVAILABLE
    var granted = emptySet<String>()
    var broken = false
    val requests = mutableListOf<Pair<Dataset, ClosedRange<LocalDate>>>()

    override fun availability() = availability

    override suspend fun granted() = granted

    override suspend fun fetch(dataset: Dataset, dates: ClosedRange<LocalDate>): SyncBatch {
        requests += dataset to dates
        if (broken) throw SyncException(SyncError.SERVER)
        val permission = when (dataset) {
            Dataset.SLEEP -> HealthConnectPermissions.sleep
            Dataset.ACTIVITY -> HealthConnectPermissions.steps
            Dataset.WORKOUT -> HealthConnectPermissions.exercise
            Dataset.WEIGHT -> HealthConnectPermissions.weight
            Dataset.ENERGY_GOAL -> error("not a Health Connect dataset")
        }
        if (permission !in granted) throw SyncException(SyncError.NOT_ALLOWED)
        return when (dataset) {
            Dataset.SLEEP -> SyncBatch.Sleeps(dates, emptyList())
            Dataset.ACTIVITY -> SyncBatch.Activities(dates, emptyList())
            Dataset.WORKOUT -> SyncBatch.Workouts(dates, emptyList())
            Dataset.WEIGHT -> SyncBatch.Weights(dates, emptyList())
            Dataset.ENERGY_GOAL -> error("not a Health Connect dataset")
        }
    }
}

class FakeHealthConnectLink(
    override var connected: Boolean = false,
    override var grantedOn: LocalDate? = null,
) : HealthConnectLink
