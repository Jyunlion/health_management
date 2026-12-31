package io.github.jyunlion.healthhub

import android.app.Application
import androidx.room.Room
import io.github.jyunlion.healthhub.backup.BackupFiles
import io.github.jyunlion.healthhub.backup.BackupStore
import io.github.jyunlion.healthhub.backup.ExportLog
import io.github.jyunlion.healthhub.backup.StoredDatabase
import io.github.jyunlion.healthhub.estimate.ClaudeMealEstimator
import io.github.jyunlion.healthhub.estimate.MealEstimator
import io.github.jyunlion.healthhub.estimate.MealPhotos
import io.github.jyunlion.healthhub.estimate.UrlConnectionClaudeHttp
import io.github.jyunlion.healthhub.food.BuiltInFoodTable
import io.github.jyunlion.healthhub.food.FoodTable
import io.github.jyunlion.healthhub.garmin.GarminClient
import io.github.jyunlion.healthhub.garmin.GarminSync
import io.github.jyunlion.healthhub.garmin.KeyExpiry
import io.github.jyunlion.healthhub.garmin.UrlConnectionGarminHttp
import io.github.jyunlion.healthhub.healthconnect.HealthConnectSync
import io.github.jyunlion.healthhub.healthconnect.StoredHealthConnectLink
import io.github.jyunlion.healthhub.healthconnect.SystemHealthConnectReader
import io.github.jyunlion.healthhub.journal.HomeDisplay
import io.github.jyunlion.healthhub.journal.JournalDatabase
import io.github.jyunlion.healthhub.journal.JournalRepository
import io.github.jyunlion.healthhub.journal.RoomJournalRepository
import io.github.jyunlion.healthhub.lock.AppLock
import io.github.jyunlion.healthhub.lock.StoredLockSetting
import io.github.jyunlion.healthhub.product.OpenFoodFacts
import io.github.jyunlion.healthhub.product.ProductLookup
import io.github.jyunlion.healthhub.product.ProductSettings
import io.github.jyunlion.healthhub.product.UrlConnectionProductHttp
import io.github.jyunlion.healthhub.reminder.EveningReminder
import io.github.jyunlion.healthhub.remote.ApiKeyStore
import io.github.jyunlion.healthhub.remote.EncryptedApiKeyStore
import io.github.jyunlion.healthhub.synced.RoomSyncedRepository
import io.github.jyunlion.healthhub.synced.SyncedDatabase
import io.github.jyunlion.healthhub.synced.SyncedRepository
import io.github.jyunlion.healthhub.weight.RoomWeightRepository
import io.github.jyunlion.healthhub.weight.WeightRepository

class HealthHubApp : Application() {
    private val backupFiles by lazy { BackupFiles(this) }

    private val journalDatabase by lazy { openJournal(JOURNAL) }

    private val syncedDatabase by lazy { openSynced(SYNCED) }

    val journalRepository: JournalRepository by lazy { RoomJournalRepository(journalDatabase.entries()) }

    val weightRepository: WeightRepository by lazy { RoomWeightRepository(journalDatabase.weights()) }

    val syncedRepository: SyncedRepository by lazy { RoomSyncedRepository(syncedDatabase.synced()) }

    val backupStore: BackupStore by lazy {
        BackupStore(
            files = backupFiles,
            databases = listOf(
                StoredDatabase(JOURNAL, { journalDatabase }, { openJournal(it.path) }),
                StoredDatabase(SYNCED, { syncedDatabase }, { openSynced(it.path) }),
            ),
            appVersion = packageManager.getPackageInfo(packageName, 0).longVersionCode,
        )
    }

    val appLock: AppLock by lazy { AppLock(StoredLockSetting(this)) }

    val homeDisplay: HomeDisplay by lazy { HomeDisplay(this) }

    val exportLog: ExportLog by lazy { ExportLog(this) }

    val eveningReminder: EveningReminder by lazy { EveningReminder(this) }

    val garminSync: GarminSync by lazy {
        GarminSync(
            client = GarminClient(UrlConnectionGarminHttp()),
            keys = EncryptedApiKeyStore(noBackupFilesDir.resolve("garmin-key"), "garmin-api-key"),
            repository = syncedRepository,
            expiry = KeyExpiry(this),
        )
    }

    val healthConnectSync: HealthConnectSync by lazy {
        HealthConnectSync(SystemHealthConnectReader(this), StoredHealthConnectLink(this), syncedRepository)
    }

    val estimateKeys: ApiKeyStore by lazy {
        EncryptedApiKeyStore(noBackupFilesDir.resolve("claude-key"), "claude-api-key")
    }

    val mealEstimator: MealEstimator by lazy { ClaudeMealEstimator(UrlConnectionClaudeHttp()) }

    val productSettings: ProductSettings by lazy { ProductSettings(this) }

    val productLookup: ProductLookup by lazy {
        OpenFoodFacts(UrlConnectionProductHttp(packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()))
    }

    val foodTable: FoodTable by lazy { BuiltInFoodTable(this) }

    val mealPhotos: MealPhotos by lazy { MealPhotos(this) }

    override fun onCreate() {
        super.onCreate()
        backupFiles.applyPendingRestore()
    }

    suspend fun forgetEverything() {
        garminSync.disconnect(deleteData = true)
        healthConnectSync.disconnect(deleteData = true)
        estimateKeys.clear()
        mealPhotos.discardTaken()
        homeDisplay.reset()
        productSettings.reset()
        exportLog.reset()
        eveningReminder.setTime(null)
        appLock.setEnabled(false)
    }

    private fun openJournal(name: String) = Room.databaseBuilder(this, JournalDatabase::class.java, name).build()

    private fun openSynced(name: String) = Room.databaseBuilder(this, SyncedDatabase::class.java, name).build()

    private companion object {
        const val JOURNAL = "journal.db"
        const val SYNCED = "synced.db"
    }
}
