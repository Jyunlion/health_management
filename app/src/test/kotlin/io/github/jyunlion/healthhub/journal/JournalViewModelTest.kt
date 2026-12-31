package io.github.jyunlion.healthhub.journal

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jyunlion.healthhub.core.journal.Energy
import io.github.jyunlion.healthhub.core.journal.EnergyBasis
import io.github.jyunlion.healthhub.core.journal.EntryDetail
import io.github.jyunlion.healthhub.core.journal.EntryKind
import io.github.jyunlion.healthhub.core.journal.EntryProblem
import io.github.jyunlion.healthhub.core.journal.EntryRules
import io.github.jyunlion.healthhub.core.journal.MealSlot
import io.github.jyunlion.healthhub.core.journal.Nutrients
import io.github.jyunlion.healthhub.core.journal.SavedMeal
import io.github.jyunlion.healthhub.estimate.MealEstimate
import io.github.jyunlion.healthhub.synced.FakeSyncedRepository
import io.github.jyunlion.healthhub.synced.sampleDay
import io.github.jyunlion.healthhub.weight.FakeWeightRepository
import io.github.jyunlion.healthhub.weight.weightAt
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class JournalViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val zone = ZoneId.of("Asia/Taipei")
    private val repository = FakeJournalRepository()
    private val synced = FakeSyncedRepository()
    private val weights = FakeWeightRepository()
    private var now = Instant.parse("2026-03-10T04:00:00Z")
    private var nextId = 0

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = JournalViewModel(repository, synced, weights, { now }, { zone }, { "id-${nextId++}" })

    private fun TestScope.started(): JournalViewModel = viewModel().also { model ->
        backgroundScope.launch(dispatcher) { model.today.collect {} }
        backgroundScope.launch(dispatcher) { model.history.collect {} }
    }

    @Test
    fun `one tap stores an entry at the current time`() = runTest(dispatcher) {
        val model = started()
        model.log(EntryKind.CRAVING)

        val entry = repository.stored.value.values.single()
        assertEquals(now, entry.occurredAt)
        assertEquals(EntryDetail.Craving(), entry.detail)
        assertEquals(JournalMessage.Logged(entry), model.message.value)
        assertEquals(listOf(entry), model.today.value?.entries)
    }

    @Test
    fun `double tap stores once and a later tap stores again`() = runTest(dispatcher) {
        val model = started()
        model.log(EntryKind.HUNGER)
        now = now.plusMillis(300)
        model.log(EntryKind.HUNGER)
        assertEquals(1, repository.stored.value.size)
        now = now.plusSeconds(2)
        model.log(EntryKind.HUNGER)
        assertEquals(2, repository.stored.value.size)
    }

    @Test
    fun `undo removes the logged entry and allows logging again at once`() = runTest(dispatcher) {
        val model = started()
        model.log(EntryKind.HUNGER)
        model.undo()
        assertEquals(0, repository.stored.value.size)
        assertNull(model.message.value)
        model.log(EntryKind.HUNGER)
        assertEquals(1, repository.stored.value.size)
    }

    @Test
    fun `undo takes back what the logged meals changed in the library`() = runTest(dispatcher) {
        val rice = SavedMeal("飯", Energy(280, EnergyBasis.LABEL), Nutrients(), now.minusSeconds(60))
        repository.keepMeal(rice)
        val model = started()
        model.review(MealEstimate("飯", 2_800, null, Nutrients(), ""))
        model.saveEdit()
        assertEquals(2_800, repository.meals.value["飯"]?.energy?.kcal)
        model.undo()
        assertEquals(mapOf("飯" to rice), repository.meals.value)
        model.logNamed("便噹")
        model.undo()
        assertEquals(mapOf("飯" to rice), repository.meals.value)
        model.logSaved(listOf(rice, SavedMeal("湯", null, Nutrients(), now)))
        model.undo()
        assertEquals(mapOf("飯" to rice), repository.meals.value)
        assertEquals(0, repository.stored.value.size)
    }

    @Test
    fun `failed write tells the user and can be retried at once`() = runTest(dispatcher) {
        val model = started()
        repository.failing = true
        model.log(EntryKind.MEAL)
        assertEquals(JournalMessage.Failed, model.message.value)
        repository.failing = false
        model.log(EntryKind.MEAL)
        assertEquals(1, repository.stored.value.size)
    }

    @Test
    fun `saving an edit keeps identity and creation time`() = runTest(dispatcher) {
        val model = started()
        model.log(EntryKind.MEAL)
        val original = repository.stored.value.values.single()
        now = now.plusSeconds(600)
        model.edit(original)
        val detail = EntryDetail.Meal(MealSlot.LUNCH, "便當", Energy(700, EnergyBasis.ESTIMATE))
        model.change(original.copy(detail = detail))
        model.saveEdit()

        assertEquals(original.copy(detail = detail, updatedAt = now), repository.stored.value.values.single())
        assertNull(model.editor.value)
        assertEquals(700, model.today.value?.energy?.kcal)
    }

    @Test
    fun `invalid edit stays open and clears its error once fixed`() = runTest(dispatcher) {
        val model = started()
        model.log(EntryKind.HUNGER)
        val original = repository.stored.value.values.single()
        model.edit(original)
        model.change(original.copy(occurredAt = now.plusSeconds(3600)))
        model.saveEdit()
        assertEquals(setOf(EntryProblem.TIME_IN_FUTURE), model.editor.value?.problems)
        assertEquals(original, repository.stored.value.values.single())
        model.change(original.copy(occurredAt = now.minusSeconds(3600)))
        assertEquals(emptySet<EntryProblem>(), model.editor.value?.problems)
    }

    @Test
    fun `failed edit keeps the draft open`() = runTest(dispatcher) {
        val model = started()
        model.log(EntryKind.HUNGER)
        val original = repository.stored.value.values.single()
        model.edit(original)
        model.change(original.copy(note = "x"))
        repository.failing = true
        model.saveEdit()
        assertEquals("x", model.editor.value?.draft?.note)
        assertEquals(JournalMessage.Failed, model.message.value)
    }

    @Test
    fun `dismissed changes can be resumed`() = runTest(dispatcher) {
        val model = started()
        model.log(EntryKind.HUNGER)
        val original = repository.stored.value.values.single()
        model.edit(original)
        model.change(original.copy(note = "x"))
        model.dismissEdit()
        assertNull(model.editor.value)
        model.undo()
        assertEquals("x", model.editor.value?.draft?.note)
    }

    @Test
    fun `deleted entry can be restored`() = runTest(dispatcher) {
        val model = started()
        model.log(EntryKind.DISCOMFORT)
        val original = repository.stored.value.values.single()
        model.edit(original)
        model.deleteEdited()
        assertEquals(0, repository.stored.value.size)
        model.undo()
        assertEquals(original, repository.stored.value.values.single())
    }

    @Test
    fun `today moves on after midnight`() = runTest(dispatcher) {
        val model = started()
        model.log(EntryKind.HUNGER)
        now = Instant.parse("2026-03-10T16:01:00Z")
        model.refreshDate()
        assertEquals(LocalDate.of(2026, 3, 11), model.today.value?.date)
        assertEquals(0, model.today.value?.entries?.size)
    }

    @Test
    fun `history loads thirty days at a time`() = runTest(dispatcher) {
        repeat(31) { day ->
            repository.save(
                EntryRules.quickEntry("old-$day", EntryKind.HUNGER, now.minusSeconds(86_400L * day), zone),
            )
        }
        val model = started()
        assertEquals(30, model.history.value?.days?.size)
        assertEquals(true, model.history.value?.hasMore)
        model.showMoreHistory()
        val state = model.history.first { it?.hasMore == false }
        assertEquals(31, state?.days?.size)
    }

    @Test
    fun `history merges synced days with logged days`() = runTest(dispatcher) {
        val today = LocalDate.of(2026, 3, 10)
        synced.days.value = (0L..30L).map(today::minusDays).associateWith(::sampleDay)
        val model = started()
        model.log(EntryKind.HUNGER)
        val state = model.history.value
        assertEquals(30, state?.days?.size)
        assertEquals(true, state?.hasMore)
        assertEquals(1, state?.days?.first()?.entries?.size)
        assertEquals(sampleDay(today), state?.days?.first()?.synced)
        assertEquals(0, state?.days?.last()?.entries?.size)
    }

    @Test
    fun `today shows the newest weight of any source`() = runTest(dispatcher) {
        val model = started()
        assertNull(model.today.value?.weight)
        val yesterday = sampleDay(LocalDate.of(2026, 3, 9))
        synced.days.value = mapOf(yesterday.date to yesterday)
        assertEquals(LocalDate.of(2026, 3, 9), (model.today.value?.weight as ShownWeight.Synced).date)
        val manual = weightAt(now, 61.0)
        weights.save(manual)
        assertEquals(ShownWeight.Manual(manual), model.today.value?.weight)
        assertEquals(listOf(listOf(manual), emptyList()), model.history.value?.days?.map { it.weights })
    }
}
