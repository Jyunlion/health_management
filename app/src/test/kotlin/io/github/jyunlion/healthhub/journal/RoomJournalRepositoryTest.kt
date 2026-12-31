package io.github.jyunlion.healthhub.journal

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jyunlion.healthhub.core.journal.Energy
import io.github.jyunlion.healthhub.core.journal.EnergyBasis
import io.github.jyunlion.healthhub.core.journal.Entry
import io.github.jyunlion.healthhub.core.journal.EntryDetail
import io.github.jyunlion.healthhub.core.journal.EntryKind
import io.github.jyunlion.healthhub.core.journal.MealSlot
import io.github.jyunlion.healthhub.core.journal.Symptom
import io.github.jyunlion.healthhub.core.journal.Trigger
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomJournalRepositoryTest {
    private val database = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        JournalDatabase::class.java,
    ).build()
    private val repository = RoomJournalRepository(database.entries())
    private val taipei = ZoneId.of("Asia/Taipei")
    private val noon = Instant.parse("2026-03-10T04:00:00Z")

    @After
    fun tearDown() = database.close()

    private fun entry(id: String, detail: EntryDetail, at: Instant = noon, zone: ZoneId = taipei) =
        Entry(id, at, zone, detail, "note $id", at, at)

    @Test
    fun `every detail survives a round trip`() = runTest {
        val entries = listOf(
            entry("1", EntryDetail.Meal(MealSlot.LUNCH, "便當", Energy(700, EnergyBasis.LABEL))),
            entry("2", EntryDetail.Meal(MealSlot.SNACK)),
            entry("3", EntryDetail.Hunger(3)),
            entry("4", EntryDetail.Hunger()),
            entry("5", EntryDetail.Craving(2, setOf(Trigger.BORED, Trigger.SAW_FOOD))),
            entry("6", EntryDetail.Discomfort(null, setOf(Symptom.OTHER))),
        )
        entries.forEach { repository.save(it) }
        assertEquals(entries.toSet(), repository.entriesOn(LocalDate.of(2026, 3, 10)).first().toSet())
    }

    @Test
    fun `a named meal enters the library and can be removed without touching entries`() = runTest {
        val eaten = entry("1", EntryDetail.Meal(MealSlot.LUNCH, "便當", Energy(700, EnergyBasis.AI)))
        repository.save(eaten)
        repository.save(entry("2", EntryDetail.Meal(MealSlot.LUNCH)))
        val saved = repository.savedMeals().first().single()
        assertEquals("便當" to 700, saved.name to saved.energy?.kcal)
        repository.forgetMeal("便當")
        assertEquals(0, repository.savedMeals().first().size)
        assertEquals(2, repository.recentDays(1).first().size)
        repository.keepMeal(saved)
        assertEquals(listOf(saved), repository.savedMeals().first())
    }

    @Test
    fun `saving the same id twice does not duplicate`() = runTest {
        repository.save(entry("1", EntryDetail.Hunger()))
        repository.save(entry("1", EntryDetail.Hunger(5)))
        assertEquals(listOf(entry("1", EntryDetail.Hunger(5))), repository.recentDays(1).first())
    }

    @Test
    fun `day follows the zone in which the entry was made`() = runTest {
        val instant = Instant.parse("2026-03-10T16:30:00Z")
        repository.save(entry("taipei", EntryDetail.Hunger(), instant))
        repository.save(entry("utc", EntryDetail.Hunger(), instant, ZoneId.of("UTC")))
        assertEquals(listOf("taipei"), repository.entriesOn(LocalDate.of(2026, 3, 11)).first().map(Entry::id))
        assertEquals(listOf("utc"), repository.entriesOn(LocalDate.of(2026, 3, 10)).first().map(Entry::id))
    }

    @Test
    fun `recent days of one kind skip days without it`() = runTest {
        val day = 86_400L
        repository.save(entry("old", EntryDetail.Craving(), noon.minusSeconds(9 * day)))
        repository.save(entry("other", EntryDetail.Hunger(), noon.minusSeconds(5 * day)))
        repository.save(entry("new", EntryDetail.Craving(), noon))
        repository.save(entry("same day", EntryDetail.Hunger(), noon))
        assertEquals(listOf("new", "old"), repository.recentDaysOf(EntryKind.CRAVING, 2).first().map(Entry::id))
    }

    @Test
    fun `recent days counts days with entries and returns whole days newest first`() = runTest {
        val day = 86_400L
        repository.save(entry("old", EntryDetail.Hunger(), noon.minusSeconds(9 * day)))
        repository.save(entry("mid", EntryDetail.Hunger(), noon.minusSeconds(5 * day)))
        repository.save(entry("new-1", EntryDetail.Hunger(), noon))
        repository.save(entry("new-2", EntryDetail.Hunger(), noon.plusSeconds(60)))
        assertEquals(listOf("new-2", "new-1", "mid"), repository.recentDays(2).first().map(Entry::id))
    }

    @Test
    fun `deleted entry is gone`() = runTest {
        repository.save(entry("1", EntryDetail.Hunger()))
        repository.delete("1")
        assertEquals(emptyList<Entry>(), repository.recentDays(1).first())
    }

    @Test
    fun `counts entries by day and kind within a range`() = runTest {
        repository.save(entry("1", EntryDetail.Hunger()))
        repository.save(entry("2", EntryDetail.Hunger()))
        repository.save(entry("3", EntryDetail.Craving()))
        repository.save(entry("old", EntryDetail.Hunger(), noon.minusSeconds(86_400)))
        val day = LocalDate.of(2026, 3, 10)
        assertEquals(
            setOf(KindCount(day, EntryKind.HUNGER, 2), KindCount(day, EntryKind.CRAVING, 1)),
            repository.countsBetween(day..day).first().toSet(),
        )
    }

    @Test
    fun `renaming a saved meal leaves one row and a later look at the old entry keeps the correction`() = runTest {
        val eaten = entry("1", EntryDetail.Meal(MealSlot.LUNCH, "便當", Energy(700, EnergyBasis.AI)))
        repository.save(eaten)
        val saved = repository.savedMeals().first().single()
        val corrected = saved.copy(energy = Energy(800, EnergyBasis.LABEL), lastEatenAt = noon.plusSeconds(60))
        repository.replaceMeal("便當", corrected)
        repository.save(eaten.copy(note = "changed"))
        assertEquals(listOf(corrected), repository.savedMeals().first())
        repository.replaceMeal("便當", corrected.copy(name = "雞腿便當"))
        assertEquals(listOf("雞腿便當"), repository.savedMeals().first().map { it.name })
    }

    @Test
    fun `entries between dates leave out other days`() = runTest {
        repository.save(entry("in", EntryDetail.Meal(MealSlot.LUNCH)))
        repository.save(entry("other", EntryDetail.Hunger()))
        repository.save(entry("before", EntryDetail.Meal(MealSlot.LUNCH), noon.minusSeconds(86_400)))
        val day = LocalDate.of(2026, 3, 10)
        assertEquals(setOf("in", "other"), repository.entriesBetween(day..day).first().map { it.id }.toSet())
    }

    @Test
    fun `several entries are saved and removed together`() = runTest {
        repository.save(entry("kept", EntryDetail.Hunger()))
        val meals = listOf("便當", "豆漿").map { entry(it, EntryDetail.Meal(MealSlot.LUNCH, it)) }
        val before = repository.saveAll(meals + entry("again", meals.first().detail))
        assertEquals(4, repository.recentDays(1).first().size)
        assertEquals(setOf("便當", "豆漿"), repository.savedMeals().first().map { it.name }.toSet())
        repository.undoSave(meals.map { it.id } + "again", before)
        assertEquals("kept", repository.recentDays(1).first().single().id)
        assertEquals(0, repository.savedMeals().first().size)
    }

    @Test
    fun `undoing a save puts the library and its barcodes back`() = runTest {
        val code = "4006381333931"
        fun product(id: String, name: String, kcal: Int) =
            entry(id, EntryDetail.Meal(MealSlot.LUNCH, name, Energy(kcal, EnergyBasis.LABEL)), noon.plusSeconds(kcal.toLong()))
        repository.saveProduct(product("1", "餅乾", 135), code)
        repository.save(product("2", "便當", 700))
        val library = repository.savedMeals().first()
        val typo = repository.save(product("3", "便當", 7_000))
        repository.undoSave(listOf("3"), typo)
        assertEquals(library, repository.savedMeals().first())
        val relinked = repository.saveProduct(product("4", "便當", 800), code)
        assertEquals("便當", repository.mealWithBarcode(code)?.name)
        repository.undoSave(listOf("4"), relinked)
        assertEquals(library, repository.savedMeals().first())
        assertEquals(2, repository.recentDays(1).first().size)
    }

    @Test
    fun `a name in another case or width is the same saved meal`() = runTest {
        fun latte(id: String, name: String, kcal: Int) =
            entry(id, EntryDetail.Meal(MealSlot.LUNCH, name, Energy(kcal, EnergyBasis.LABEL)), noon.plusSeconds(kcal.toLong()))
        repository.save(latte("1", "Latte", 100))
        repository.save(latte("2", "ｌatte", 120))
        repository.saveProduct(latte("3", "LATTE", 130), "4006381333931")
        val saved = repository.savedMeals().first().single()
        assertEquals("Latte" to 130, saved.name to saved.energy?.kcal)
        assertEquals("4006381333931", saved.barcode)
    }

    @Test
    fun `a barcode follows its meal through logging, renaming and relinking`() = runTest {
        val code = "4006381333931"
        repository.saveProduct(entry("1", EntryDetail.Meal(MealSlot.LUNCH, " 餅乾 ", Energy(135, EnergyBasis.LABEL))), code)
        assertEquals("餅乾", repository.mealWithBarcode(code)?.name)
        repository.save(entry("2", EntryDetail.Meal(MealSlot.LUNCH, "餅乾", Energy(140, EnergyBasis.LABEL)), noon.plusSeconds(60)))
        val eaten = checkNotNull(repository.mealWithBarcode(code))
        assertEquals(140, eaten.energy?.kcal)
        repository.replaceMeal("餅乾", eaten.copy(name = "燕麥餅乾"))
        assertEquals("燕麥餅乾", repository.mealWithBarcode(code)?.name)
        repository.saveProduct(entry("3", EntryDetail.Meal(MealSlot.LUNCH, "新包裝", Energy(150, EnergyBasis.LABEL))), code)
        assertEquals("新包裝", repository.mealWithBarcode(code)?.name)
        assertEquals(listOf(code), repository.savedMeals().first().mapNotNull { it.barcode })
        repository.forgetMeal("新包裝")
        assertEquals(null, repository.mealWithBarcode(code))
    }
}
