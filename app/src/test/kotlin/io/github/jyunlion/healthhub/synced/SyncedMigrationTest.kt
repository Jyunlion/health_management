package io.github.jyunlion.healthhub.synced

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jyunlion.healthhub.core.synced.Source
import io.github.jyunlion.healthhub.core.synced.Sourced
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SyncedMigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val day = LocalDate.of(2026, 3, 10)

    @Test
    fun `older data is kept and earlier activity is read again for burned energy`() = runTest {
        val schema = JSONObject(File("schemas/${SyncedDatabase::class.java.name}/1.json").readText()).getJSONObject("database")
        val file = context.getDatabasePath("synced.db").apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { database ->
            val tables = schema.getJSONArray("entities")
            (0 until tables.length()).map(tables::getJSONObject).forEach { table ->
                val indices = table.optJSONArray("indices")
                val statements = listOf(table) + (0 until (indices?.length() ?: 0)).map { indices!!.getJSONObject(it) }
                statements.forEach { database.execSQL(it.getString("createSql").replace("\${TABLE_NAME}", table.getString("tableName"))) }
            }
            val setup = schema.getJSONArray("setupQueries")
            (0 until setup.length()).forEach { database.execSQL(setup.getString(it)) }
            database.execSQL("INSERT INTO daily_activities VALUES ('GARMIN', '$day', 8123, 55)")
            listOf("ACTIVITY", "SLEEP").forEach {
                database.execSQL("INSERT INTO sync_states VALUES ('GARMIN', '$it', 1000, 1000, '$day', NULL)")
            }
            database.version = 1
        }
        val database = Room.databaseBuilder(context, SyncedDatabase::class.java, "synced.db").build()
        val repository = RoomSyncedRepository(database.synced())
        assertEquals(Sourced(Source.GARMIN, 8_123), repository.day(day).first().steps)
        assertEquals(null, repository.day(day).first().burned)
        assertEquals(
            mapOf(Dataset.ACTIVITY to null, Dataset.SLEEP to day),
            repository.statuses(Source.GARMIN).first().mapValues { it.value.syncedThrough },
        )
        database.close()
    }
}
