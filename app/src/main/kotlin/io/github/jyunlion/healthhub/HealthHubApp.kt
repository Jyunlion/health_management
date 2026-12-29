package io.github.jyunlion.healthhub

import android.app.Application
import androidx.room.Room
import io.github.jyunlion.healthhub.garmin.EncryptedApiKeyStore
import io.github.jyunlion.healthhub.garmin.GarminClient
import io.github.jyunlion.healthhub.garmin.GarminSync
import io.github.jyunlion.healthhub.garmin.UrlConnectionGarminHttp
import io.github.jyunlion.healthhub.healthconnect.HealthConnectSync
import io.github.jyunlion.healthhub.healthconnect.StoredHealthConnectLink
import io.github.jyunlion.healthhub.healthconnect.SystemHealthConnectReader
import io.github.jyunlion.healthhub.journal.JournalDatabase
import io.github.jyunlion.healthhub.journal.JournalRepository
import io.github.jyunlion.healthhub.journal.RoomJournalRepository
import io.github.jyunlion.healthhub.lock.AppLock
import io.github.jyunlion.healthhub.lock.StoredLockSetting
import io.github.jyunlion.healthhub.synced.RoomSyncedRepository
import io.github.jyunlion.healthhub.synced.SyncedDatabase
import io.github.jyunlion.healthhub.synced.SyncedRepository
import io.github.jyunlion.healthhub.weight.RoomWeightRepository
import io.github.jyunlion.healthhub.weight.WeightRepository

class HealthHubApp : Application() {
    private val journalDatabase by lazy {
        Room.databaseBuilder(this, JournalDatabase::class.java, "journal.db").build()
    }

    val journalRepository: JournalRepository by lazy { RoomJournalRepository(journalDatabase.entries()) }

    val weightRepository: WeightRepository by lazy { RoomWeightRepository(journalDatabase.weights()) }

    val syncedRepository: SyncedRepository by lazy {
        val database = Room.databaseBuilder(this, SyncedDatabase::class.java, "synced.db").build()
        RoomSyncedRepository(database.synced())
    }

    val appLock: AppLock by lazy { AppLock(StoredLockSetting(this)) }

    val garminSync: GarminSync by lazy {
        GarminSync(
            client = GarminClient(UrlConnectionGarminHttp()),
            keys = EncryptedApiKeyStore(noBackupFilesDir.resolve("garmin-key")),
            repository = syncedRepository,
        )
    }

    val healthConnectSync: HealthConnectSync by lazy {
        HealthConnectSync(SystemHealthConnectReader(this), StoredHealthConnectLink(this), syncedRepository)
    }
}
