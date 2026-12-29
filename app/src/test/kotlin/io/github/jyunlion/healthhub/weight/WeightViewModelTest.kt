package io.github.jyunlion.healthhub.weight

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jyunlion.healthhub.core.weight.WeightProblem
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class WeightViewModelTest {
    private val repository = FakeWeightRepository()
    private val now = Instant.parse("2026-03-10T04:00:00Z")
    private val model by lazy { WeightViewModel(repository, { now }, { ZoneId.of("Asia/Taipei") }, { "id" }) }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun type(text: String) = model.change(checkNotNull(model.draft.value).copy(text = text))

    @Test
    fun `invalid input stays and its error clears once fixed`() {
        model.add()
        type("6")
        model.save()
        assertEquals("6", model.draft.value?.text)
        assertEquals(setOf(WeightProblem.INVALID_VALUE), model.draft.value?.problems)
        type("60")
        assertEquals(emptySet<WeightProblem>(), model.draft.value?.problems)
        model.save()
        assertNull(model.draft.value)
        assertEquals(60.0, repository.stored.value.getValue("id").kilograms, 0.0)
    }

    @Test
    fun `an added weight can be undone`() {
        model.add()
        type("60")
        model.save()
        model.undo()
        assertEquals(0, repository.stored.value.size)
    }

    @Test
    fun `failed save and failed delete keep the editor open`() {
        model.add()
        type("60")
        repository.failing = true
        model.save()
        assertEquals("60", model.draft.value?.text)
        assertEquals(WeightMessage.Failed, model.message.value)
        repository.failing = false
        model.save()
        model.edit(repository.stored.value.values.single())
        repository.failing = true
        model.deleteEdited()
        assertEquals("60.0", model.draft.value?.text)
    }

    @Test
    fun `only changed input can be resumed after closing`() {
        model.add()
        model.dismiss()
        assertNull(model.message.value)
        model.add()
        type("60")
        model.dismiss()
        model.undo()
        assertEquals("60", model.draft.value?.text)
    }
}
