package io.github.jyunlion.healthhub.journal

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jyunlion.healthhub.core.journal.Energy
import io.github.jyunlion.healthhub.core.journal.EnergyBasis
import io.github.jyunlion.healthhub.core.journal.EntryDetail
import io.github.jyunlion.healthhub.core.journal.MealSlot
import io.github.jyunlion.healthhub.core.journal.Nutrients
import io.github.jyunlion.healthhub.core.journal.SavedMeal
import io.github.jyunlion.healthhub.core.journal.Trigger
import io.github.jyunlion.healthhub.weight.RoomWeightRepository
import io.github.jyunlion.healthhub.weight.weightAt
import java.io.File
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JournalMigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val noon = Instant.parse("2026-03-10T04:00:00Z")

    private fun createVersionOne() {
        val schema = JSONObject(File("schemas/${JournalDatabase::class.java.name}/1.json").readText())
            .getJSONObject("database")
        val table = schema.getJSONArray("entities").getJSONObject(0)
        val name = table.getString("tableName")
        val index = table.getJSONArray("indices").getJSONObject(0)
        val file = context.getDatabasePath("journal.db").apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { database ->
            listOf(table.getString("createSql"), index.getString("createSql"))
                .forEach { database.execSQL(it.replace("\${TABLE_NAME}", name)) }
            val setup = schema.getJSONArray("setupQueries")
            (0 until setup.length()).forEach { database.execSQL(setup.getString(it)) }
            val at = noon.toEpochMilli()
            database.execSQL(
                "INSERT INTO entries VALUES ('meal', 'MEAL', $at, 'Asia/Taipei', '2026-03-10', 'LUNCH', '便當', " +
                    "700, 'LABEL', NULL, NULL, 'note', $at, $at)",
            )
            database.execSQL(
                "INSERT INTO entries VALUES ('craving', 'CRAVING', ${at - 1}, 'Asia/Taipei', '2026-03-10', NULL, " +
                    "NULL, NULL, NULL, 3, 'BORED,TIRED', '', $at, $at)",
            )
            database.version = 1
        }
    }

    @Test
    fun `meals eaten before become the library`() = runTest {
        createVersionOne()
        val file = context.getDatabasePath("journal.db")
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { database ->
            val later = noon.toEpochMilli() + 1_000
            listOf("'便當 ', NULL, NULL" to "again", "'', NULL, NULL" to "blank", "'湯', NULL, NULL" to "soup").forEach { (values, id) ->
                database.execSQL(
                    "INSERT INTO entries VALUES ('$id', 'MEAL', $later, 'Asia/Taipei', '2026-03-10', 'LUNCH', $values, " +
                        "NULL, NULL, '', $later, $later)",
                )
            }
        }
        val database = Room.databaseBuilder(context, JournalDatabase::class.java, "journal.db").build()
        val later = noon.plusSeconds(1)
        assertEquals(
            setOf(
                SavedMeal("便當", Energy(700, EnergyBasis.LABEL), Nutrients(), later),
                SavedMeal("湯", null, Nutrients(), later),
            ),
            RoomJournalRepository(database.entries()).savedMeals().first().toSet(),
        )
        database.close()
    }

    @Test
    fun `version one keeps every entry and gains weights`() = runTest {
        createVersionOne()
        val database = Room.databaseBuilder(context, JournalDatabase::class.java, "journal.db").build()
        val entries = RoomJournalRepository(database.entries()).recentDays(5).first()
        assertEquals(listOf("meal", "craving"), entries.map { it.id })
        assertEquals(
            listOf(
                EntryDetail.Meal(MealSlot.LUNCH, "便當", Energy(700, EnergyBasis.LABEL)),
                EntryDetail.Craving(3, setOf(Trigger.BORED, Trigger.TIRED)),
            ),
            entries.map { it.detail },
        )
        assertEquals("note", entries.first().note)
        val withNutrients = entries.first().copy(
            detail = EntryDetail.Meal(MealSlot.LUNCH, "便當", nutrients = Nutrients(protein = 20.5, fat = 0.0), portion = 1.5),
        )
        RoomJournalRepository(database.entries()).save(withNutrients)
        assertEquals(withNutrients, RoomJournalRepository(database.entries()).recentDays(5).first().first())

        val weights = RoomWeightRepository(database.weights())
        val older = weightAt(noon.minusSeconds(86_400L * 3), 61.2)
        val newer = weightAt(noon, 60.5)
        weights.save(newer)
        weights.save(older)
        assertEquals(newer, weights.latest().first())
        assertEquals(listOf(newer, older), weights.recentDays(5).first())
        assertEquals(listOf(newer), weights.recentDays(1).first())
        weights.delete(newer.id)
        assertEquals(older, weights.latest().first())
        database.close()
    }
}
