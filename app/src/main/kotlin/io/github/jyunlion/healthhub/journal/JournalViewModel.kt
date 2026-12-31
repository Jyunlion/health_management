package io.github.jyunlion.healthhub.journal

import android.database.sqlite.SQLiteException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.jyunlion.healthhub.core.food.Food
import io.github.jyunlion.healthhub.core.food.followingWeight
import io.github.jyunlion.healthhub.core.food.hasNumbersOf
import io.github.jyunlion.healthhub.core.food.weighed
import io.github.jyunlion.healthhub.core.journal.DayEnergy
import io.github.jyunlion.healthhub.core.journal.DayNutrients
import io.github.jyunlion.healthhub.core.journal.Energy
import io.github.jyunlion.healthhub.core.journal.EnergyBasis
import io.github.jyunlion.healthhub.core.journal.Entry
import io.github.jyunlion.healthhub.core.journal.EntryDetail
import io.github.jyunlion.healthhub.core.journal.EntryKind
import io.github.jyunlion.healthhub.core.journal.EntryProblem
import io.github.jyunlion.healthhub.core.journal.EntryRules
import io.github.jyunlion.healthhub.core.journal.MealSet
import io.github.jyunlion.healthhub.core.journal.MealSlot
import io.github.jyunlion.healthhub.core.journal.Nutrients
import io.github.jyunlion.healthhub.core.journal.SavedMeal
import io.github.jyunlion.healthhub.core.journal.dayEnergy
import io.github.jyunlion.healthhub.core.journal.dayNutrients
import io.github.jyunlion.healthhub.core.journal.eaten
import io.github.jyunlion.healthhub.core.journal.frequentMeals
import io.github.jyunlion.healthhub.core.journal.hasKeywords
import io.github.jyunlion.healthhub.core.journal.named
import io.github.jyunlion.healthhub.core.journal.serving
import io.github.jyunlion.healthhub.core.journal.usualSets
import io.github.jyunlion.healthhub.core.product.ScannedProduct
import io.github.jyunlion.healthhub.core.review.PeriodFacts
import io.github.jyunlion.healthhub.core.review.periodFacts
import io.github.jyunlion.healthhub.core.review.recentDates
import io.github.jyunlion.healthhub.core.synced.EnergyGoal
import io.github.jyunlion.healthhub.core.synced.Source
import io.github.jyunlion.healthhub.core.synced.Sourced
import io.github.jyunlion.healthhub.core.synced.SyncedDay
import io.github.jyunlion.healthhub.core.synced.WeightReading
import io.github.jyunlion.healthhub.core.weight.WeekWeight
import io.github.jyunlion.healthhub.core.weight.Weight
import io.github.jyunlion.healthhub.core.weight.dailyWeights
import io.github.jyunlion.healthhub.core.weight.weekWeight
import io.github.jyunlion.healthhub.core.weight.weightDates
import io.github.jyunlion.healthhub.estimate.MealEstimate
import io.github.jyunlion.healthhub.food.FoodTable
import io.github.jyunlion.healthhub.garmin.isNearExpiry
import io.github.jyunlion.healthhub.synced.SyncError
import io.github.jyunlion.healthhub.synced.SyncedRepository
import io.github.jyunlion.healthhub.weight.WeightRepository
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SourceUpdate(val source: Source, val updatedAt: Instant?, val hasProblem: Boolean)

data class SyncedSummary(
    val day: SyncedDay,
    val updates: List<SourceUpdate>,
    val garminKeyEnds: LocalDate? = null,
)

sealed interface ShownWeight {
    val kilograms: Double
    val date: LocalDate

    data class Manual(val weight: Weight) : ShownWeight {
        override val kilograms get() = weight.kilograms
        override val date get() = weight.date
    }

    data class Synced(val reading: Sourced<WeightReading>) : ShownWeight {
        override val kilograms get() = reading.value.kilograms
        override val date get() = reading.value.date
    }
}

data class TodayState(
    val date: LocalDate,
    val entries: List<Entry>,
    val energy: DayEnergy,
    val nutrients: DayNutrients?,
    val weight: ShownWeight?,
    val synced: SyncedSummary?,
    val energyGoal: Sourced<EnergyGoal>? = null,
    val recent: PeriodFacts? = null,
    val weekWeight: WeekWeight? = null,
)

data class HistoryDay(val date: LocalDate, val entries: List<Entry>, val weights: List<Weight>, val synced: SyncedDay?) {
    val records: List<HistoryRecord>
        get() = (entries.map(HistoryRecord::Logged) + weights.map(HistoryRecord::Weighed)).sortedByDescending(HistoryRecord::at)
}

sealed interface HistoryRecord {
    val id: String
    val at: Instant

    data class Logged(val entry: Entry) : HistoryRecord {
        override val id get() = entry.id
        override val at: Instant get() = entry.occurredAt
    }

    data class Weighed(val weight: Weight) : HistoryRecord {
        override val id get() = weight.id
        override val at: Instant get() = weight.measuredAt
    }
}

sealed interface HistoryFilter {
    data class Kind(val kind: EntryKind) : HistoryFilter
    data object Weight : HistoryFilter
}

data class MealSearch(val keywords: String = "", val withoutEnergy: Boolean = false)

data class HistoryState(
    val days: List<HistoryDay>,
    val hasMore: Boolean,
    val filter: HistoryFilter? = null,
    val search: MealSearch = MealSearch(),
)

data class EditorState(
    val original: Entry,
    val draft: Entry,
    val problems: Set<EntryProblem> = emptySet(),
    val isNew: Boolean = false,
    val estimate: MealEstimate? = null,
    val product: ScannedProduct? = null,
    val serving: EntryDetail.Meal? = draft.detail as? EntryDetail.Meal,
    val weighed: EntryDetail.Meal? = serving?.weighed(),
)

data class MealEditorState(
    val original: SavedMeal?,
    val opened: SavedMeal,
    val draft: SavedMeal = opened,
    val weighed: EntryDetail.Meal? = opened.toDetail(MealSlot.SNACK).weighed(),
    val problems: Set<EntryProblem> = emptySet(),
)

sealed interface JournalMessage {
    data class Logged(val entry: Entry, val isToday: Boolean = true) : JournalMessage
    data class LoggedMeals(val entries: List<Entry>, val isToday: Boolean = true) : JournalMessage
    data class Deleted(val entry: Entry) : JournalMessage
    data class Saved(val entry: Entry, val isToday: Boolean) : JournalMessage
    data class MealSaved(val meal: SavedMeal) : JournalMessage
    data class MealDiscarded(val editor: MealEditorState) : JournalMessage
    data class MealForgotten(val meal: SavedMeal) : JournalMessage
    data class Discarded(val editor: EditorState) : JournalMessage
    data object Failed : JournalMessage
}

@OptIn(ExperimentalCoroutinesApi::class)
class JournalViewModel(
    private val repository: JournalRepository,
    private val syncedRepository: SyncedRepository,
    private val weightRepository: WeightRepository,
    private val now: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val newId: () -> String = { UUID.randomUUID().toString() },
    private val foodTable: FoodTable = FoodTable { emptyList() },
    private val garminKeyEnds: Flow<LocalDate?> = flowOf(null),
) : ViewModel() {
    private val date = MutableStateFlow(currentDate())
    private val slot = MutableStateFlow(currentSlot())
    private val historyDays = MutableStateFlow(HISTORY_PAGE)
    private val historyFilter = MutableStateFlow<HistoryFilter?>(null)
    private val historySearch = MutableStateFlow(MealSearch())
    private var lastLogged: Entry? = null
    private var mealsBeforeLog: MealsBefore = emptyMap()

    private val _editor = MutableStateFlow<EditorState?>(null)
    val editor: StateFlow<EditorState?> = _editor.asStateFlow()

    private val _mealEditor = MutableStateFlow<MealEditorState?>(null)
    val mealEditor: StateFlow<MealEditorState?> = _mealEditor.asStateFlow()

    private val _foods = MutableStateFlow<List<Food>>(emptyList())
    val foods: StateFlow<List<Food>> = _foods.asStateFlow()

    private val _message = MutableStateFlow<JournalMessage?>(null)
    val message: StateFlow<JournalMessage?> = _message.asStateFlow()

    val today: StateFlow<TodayState?> = date
        .flatMapLatest { day ->
            combine(
                repository.entriesOn(day),
                shownWeights(day),
                syncedSummary(day),
                syncedRepository.energyGoal(),
                recentFacts(day),
            ) { entries, (latest, week), synced, goal, recent ->
                TodayState(day, entries, dayEnergy(entries), dayNutrients(entries), latest, synced, goal, recent, week)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    val history: StateFlow<HistoryState?> = combine(historyFilter, historyDays, historySearch, ::Triple)
        .flatMapLatest { (filter, days, search) -> 
            when (filter) {
                null -> allHistory(days)
                is HistoryFilter.Kind -> if (search == MealSearch()) {
                    historyOf(filter, days)
                } else {
                    mealHistory(filter, days, search)
                }
                HistoryFilter.Weight -> weightHistory(days)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    private val openedDay = MutableStateFlow<LocalDate?>(null)

    val day: StateFlow<HistoryDay?> = openedDay
        .flatMapLatest { date -> if (date == null) flowOf(null) else dayOn(date) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    val frequentMeals: StateFlow<List<EntryDetail.Meal>> = date
        .flatMapLatest { day -> repository.namedMealsSince(day.minusDays(FREQUENT_MEAL_DAYS)) }
        .combine(repository.savedMeals(), ::Pair)
        .combine(slot) { (eaten, saved), current -> frequentMeals(eaten, saved, current, FREQUENT_MEALS) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), emptyList())

    val savedMeals: StateFlow<List<SavedMeal>> = repository.savedMeals()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), emptyList())

    val usualSets: StateFlow<List<MealSet>> = date
        .flatMapLatest { day -> repository.namedMealsSince(day.minusDays(FREQUENT_MEAL_DAYS)) }
        .combine(repository.savedMeals(), ::Pair)
        .combine(slot) { (eaten, saved), current -> usualSets(eaten, saved, current, USUAL_SETS) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), emptyList())

    fun refreshDate() {
        date.value = currentDate()
        slot.value = currentSlot()
    }

    fun openDay(date: LocalDate) {
        openedDay.value = date
    }

    fun showMoreHistory() {
        historyDays.update { it + HISTORY_PAGE }
    }

    fun filterHistory(filter: HistoryFilter?) {
        historyDays.value = HISTORY_PAGE
        historySearch.value = MealSearch()
        historyFilter.value = filter
    }

    fun searchHistory(search: MealSearch) {
        historyDays.value = HISTORY_PAGE
        historySearch.value = search.copy(keywords = search.keywords.trim())
    }

    fun log(kind: EntryKind) {
        log(EntryRules.quickEntry(newId(), kind, now(), zone()))
    }

    fun logAgain(meal: EntryDetail.Meal) {
        log(EntryRules.entryNow(newId(), meal.copy(slot = currentSlot()), now(), zone()))
    }

    fun logSaved(meal: SavedMeal, at: Instant? = null) = log(mealAt(at, meal::toDetail))

    fun logSaved(meal: SavedMeal, portion: Double) =
        log(mealAt(null) { meal.toDetail(it).copy(portion = portion).eaten() })

    fun logSaved(meals: List<SavedMeal>, at: Instant? = null) {
        val eatenAt = at ?: now()
        val entries = meals.map { mealAt(eatenAt, it::toDetail) }
        lastLogged = null
        refreshDate()
        write(JournalMessage.LoggedMeals(entries, isToday = entries.all { it.date == currentDate() })) {
            mealsBeforeLog = repository.saveAll(entries)
        }
    }

    fun findFoods() {
        viewModelScope.launch { _foods.value = foodTable.read() }
    }

    fun logFood(food: Food, name: String, grams: Int, at: Instant? = null) =
        log(mealAt(at) { food.eaten(grams, it, name.take(EntryRules.MAX_NAME_LENGTH)) })

    fun logNamed(name: String, at: Instant? = null) =
        log(mealAt(at) { EntryDetail.Meal(it, name.trim().take(EntryRules.MAX_NAME_LENGTH)) })

    fun entriesOn(date: LocalDate): Flow<List<Entry>> = repository.entriesOn(date)

    fun clock(): ZonedDateTime = now().atZone(zone())

    private fun mealAt(at: Instant?, detail: (MealSlot) -> EntryDetail.Meal): Entry {
        val created = clock()
        val eaten = at?.atZone(created.zone) ?: created
        return EntryRules.entryNow(newId(), detail(EntryRules.mealSlotAt(eaten.toLocalTime())), created.toInstant(), created.zone)
            .copy(occurredAt = eaten.toInstant())
    }

    fun addMeal(name: String) {
        _message.value = null
        val named = SavedMeal(name.trim().take(EntryRules.MAX_NAME_LENGTH), null, Nutrients(), now())
        _mealEditor.value = MealEditorState(original = null, opened = named)
    }

    fun editMeal(meal: SavedMeal) {
        _message.value = null
        findFoods()
        _mealEditor.value = MealEditorState(original = meal, opened = meal)
    }

    fun changeMeal(changed: SavedMeal) {
        _mealEditor.update { editor ->
            if (editor == null) return@update null
            val before = editor.draft.toDetail(MealSlot.SNACK)
            val numbers = changed.toDetail(MealSlot.SNACK).followingWeight(before, editor.weighed, foods.value)
            val draft = changed.copy(energy = numbers.energy, nutrients = numbers.nutrients)
            editor.copy(
                draft = draft,
                weighed = if (changed.toDetail(MealSlot.SNACK).hasNumbersOf(before)) editor.weighed else numbers.weighed(),
                problems = if (editor.problems.isEmpty()) emptySet() else editor.copy(draft = draft).findProblems(),
            )
        }
    }

    fun saveMeal() {
        val editor = _mealEditor.value ?: return
        val problems = editor.findProblems()
        if (problems.isNotEmpty()) {
            _mealEditor.value = editor.copy(problems = problems)
            return
        }
        if (editor.original != null && editor.draft == editor.original) {
            _mealEditor.value = null
            return
        }
        val meal = editor.draft.copy(name = editor.draft.name.trim(), lastEatenAt = now())
        write(JournalMessage.MealSaved(meal), onSaved = { _mealEditor.value = null }) {
            repository.replaceMeal(editor.original?.name, meal)
        }
    }

    fun dismissMeal() {
        val editor = _mealEditor.value ?: return
        _mealEditor.value = null
        if (editor.draft != editor.opened) _message.value = JournalMessage.MealDiscarded(editor)
    }

    private fun MealEditorState.findProblems() = EntryRules.problems(draft, original, savedMeals.value)

    fun forgetMeal(meal: SavedMeal) {
        _mealEditor.value = null
        write(JournalMessage.MealForgotten(meal)) { repository.forgetMeal(meal.name) }
    }

    private fun log(entry: Entry) {
        if (EntryRules.isAccidentalRepeat(lastLogged, entry)) return
        lastLogged = entry
        refreshDate()
        write(JournalMessage.Logged(entry, isToday = entry.date == currentDate()), onFailed = { lastLogged = null }) {
            mealsBeforeLog = repository.save(entry)
        }
    }

    fun edit(entry: Entry) {
        _message.value = null
        val meal = entry.detail as? EntryDetail.Meal
        if (meal != null) findFoods()
        _editor.value = EditorState(entry, entry, serving = meal?.serving(savedMeals.value.named(meal.name)))
    }

    fun review(estimate: MealEstimate) {
        val editor = _editor.value?.takeIf { it.draft.detail is EntryDetail.Meal }
            ?: newMeal().let { EditorState(it, it, isNew = true) }
        val meal = editor.draft.detail as EntryDetail.Meal
        val estimated = meal.copy(
            name = meal.name.ifBlank { estimate.name },
            energy = Energy(estimate.kcal, EnergyBasis.AI),
            nutrients = estimate.nutrients,
            portion = 1.0,
        )
        _message.value = null
        _editor.value = editor.copy(draft = editor.draft.copy(detail = estimated), estimate = estimate, serving = estimated)
    }

    fun review(product: ScannedProduct) {
        val amount = product.amounts.firstOrNull()
        val meal = newMeal()
        val detail = (meal.detail as EntryDetail.Meal)
            .copy(name = product.name, energy = amount?.energy, nutrients = amount?.nutrients ?: Nutrients())
        val draft = meal.copy(detail = detail)
        _message.value = null
        _editor.value = EditorState(draft, draft, isNew = true, product = product)
    }

    private fun EditorState.findProblems(): Set<EntryProblem> {
        val found = EntryRules.problems(draft, now())
        val unnamed = product != null && (draft.detail as? EntryDetail.Meal)?.name.isNullOrBlank()
        return if (unnamed) found + EntryProblem.NAME_MISSING else found
    }

    private fun newMeal(): Entry = EntryRules.quickEntry(newId(), EntryKind.MEAL, now(), zone())

    fun change(draft: Entry) = updateEditor { editor ->
        val slot = (draft.detail as? EntryDetail.Meal)?.slot
        editor.copy(draft = draft, serving = editor.serving?.let { it.copy(slot = slot ?: it.slot) })
    }

    fun changeServing(changed: EntryDetail.Meal) = updateEditor { editor ->
        val meal = editor.draft.detail as? EntryDetail.Meal
        val before = editor.serving
        val serving = before?.let { changed.followingWeight(it, editor.weighed, foods.value) } ?: changed
        val weighed = if (before != null && changed.hasNumbersOf(before)) editor.weighed else serving.weighed()
        val keepsNumbers = meal != null && before != null &&
            before.copy(slot = serving.slot, name = serving.name) == serving
        val eaten = if (keepsNumbers) meal.copy(slot = serving.slot, name = serving.name) else serving.eaten()
        editor.copy(draft = editor.draft.copy(detail = eaten), serving = serving, weighed = weighed)
    }

    private fun updateEditor(change: (EditorState) -> EditorState) = _editor.update { editor ->
        editor?.let(change)?.let { if (it.problems.isEmpty()) it else it.copy(problems = it.findProblems()) }
    }

    fun saveEdit() {
        val editor = _editor.value ?: return
        val problems = editor.findProblems()
        if (problems.isNotEmpty()) {
            _editor.value = editor.copy(problems = problems)
            return
        }
        if (!editor.isNew && editor.draft == editor.original) {
            _editor.value = null
            return
        }
        val saved = editor.draft.copy(updatedAt = now())
        refreshDate()
        val message = if (editor.isNew) {
            JournalMessage.Logged(saved, isToday = saved.date == currentDate())
        } else {
            JournalMessage.Saved(saved, isToday = saved.date == currentDate())
        }
        write(message, onSaved = { _editor.value = null }) {
            mealsBeforeLog = if (editor.product == null) {
                repository.save(saved, editor.serving)
            } else {
                repository.saveProduct(saved, editor.product.barcode, editor.serving)
            }
        }
    }

    fun dismissEdit() {
        val editor = _editor.value ?: return
        _editor.value = null
        if (editor.draft != editor.original) _message.value = JournalMessage.Discarded(editor)
    }

    fun deleteEdited() {
        val editor = _editor.value ?: return
        val entry = editor.original
        _editor.value = null
        if (editor.isNew) return
        write(JournalMessage.Deleted(entry)) { repository.delete(entry.id) }
    }

    fun undo() {
        when (val message = _message.value) {
            is JournalMessage.Logged -> {
                lastLogged = null
                write(null) { repository.undoSave(listOf(message.entry.id), mealsBeforeLog) }
            }
            is JournalMessage.LoggedMeals -> write(null) {
                repository.undoSave(message.entries.map(Entry::id), mealsBeforeLog)
            }
            is JournalMessage.Deleted -> write(null) { repository.save(message.entry) }
            is JournalMessage.MealForgotten -> write(null) { repository.keepMeal(message.meal) }
            is JournalMessage.Discarded -> {
                _message.value = null
                _editor.value = message.editor
            }
            is JournalMessage.MealDiscarded -> {
                _message.value = null
                _mealEditor.value = message.editor
            }
            is JournalMessage.Saved, is JournalMessage.MealSaved, JournalMessage.Failed, null -> Unit
        }
    }

    fun clearMessage(shown: JournalMessage) {
        _message.update { if (it == shown) null else it }
    }

    private fun write(
        success: JournalMessage?,
        onSaved: () -> Unit = {},
        onFailed: () -> Unit = {},
        block: suspend () -> Unit,
    ) {
        viewModelScope.launch {
            try {
                block()
                _message.value = success
                onSaved()
            } catch (_: SQLiteException) {
                _message.value = JournalMessage.Failed
                onFailed()
            }
        }
    }

    private fun dayOn(date: LocalDate): Flow<HistoryDay> = combine(
        repository.entriesOn(date),
        weightRepository.between(date..date),
        syncedRepository.day(date),
    ) { entries, weights, synced -> HistoryDay(date, entries, weights, synced) }

    private fun allHistory(days: Int): Flow<HistoryState> = combine(
        repository.recentDays(days + 1),
        weightRepository.recentDays(days + 1),
        syncedRepository.recentDays(days + 1),
    ) { entries, weights, synced ->
        val entriesByDate = entries.groupBy(Entry::date)
        val weightsByDate = weights.groupBy(Weight::date)
        val syncedByDate = synced.associateBy(SyncedDay::date)
        val dates = (entriesByDate.keys + weightsByDate.keys + syncedByDate.keys).sortedDescending()
        HistoryState(
            days = dates.take(days).map {
                HistoryDay(it, entriesByDate[it].orEmpty(), weightsByDate[it].orEmpty(), syncedByDate[it])
            },
            hasMore = dates.size > days,
        )
    }

    private fun historyOf(filter: HistoryFilter.Kind, days: Int): Flow<HistoryState> =
        repository.recentDaysOf(filter.kind, days + 1).map { entriesByDay(it, days, filter) }

    private fun mealHistory(filter: HistoryFilter.Kind, days: Int, search: MealSearch): Flow<HistoryState> =
        repository.recentDaysOf(EntryKind.MEAL, Int.MAX_VALUE).map { entries ->
            val found = entries.filter { entry ->
                val meal = entry.detail as EntryDetail.Meal
                hasKeywords(meal.name, search.keywords) && !(search.withoutEnergy && meal.energy != null)
            }
            entriesByDay(found, days, filter).copy(search = search)
        }

    private fun entriesByDay(entries: List<Entry>, days: Int, filter: HistoryFilter): HistoryState {
        val byDate = entries.groupBy(Entry::date)
        val dates = byDate.keys.sortedDescending()
        return HistoryState(
            days = dates.take(days).map { HistoryDay(it, byDate.getValue(it), emptyList(), null) },
            hasMore = dates.size > days,
            filter = filter,
        )
    }

    private fun weightHistory(days: Int): Flow<HistoryState> = combine(
        weightRepository.recentDays(days + 1),
        syncedRepository.recentWeightDays(days + 1),
    ) { weights, synced ->
        val weightsByDate = weights.groupBy(Weight::date)
        val syncedByDate = synced.associateBy(SyncedDay::date)
        val dates = (weightsByDate.keys + syncedByDate.keys).sortedDescending()
        HistoryState(
            days = dates.take(days).map {
                HistoryDay(it, emptyList(), weightsByDate[it].orEmpty(), syncedByDate[it])
            },
            hasMore = dates.size > days,
            filter = HistoryFilter.Weight,
        )
    }

    private fun syncedSummary(day: LocalDate): Flow<SyncedSummary?> = combine(
        syncedRepository.day(day),
        sourceUpdates(),
        garminKeyEnds,
    ) { synced, updates, keyEnds ->
        if (updates.isEmpty()) null else SyncedSummary(synced, updates, keyEnds?.takeIf { it.isNearExpiry(day) })
    }

    private fun recentFacts(day: LocalDate): Flow<PeriodFacts> {
        val dates = recentDates(day)
        return combine(repository.entriesBetween(dates), syncedRepository.between(dates)) { entries, days ->
            periodFacts(dates, day, entries, days, emptyList())
        }
    }

    private fun shownWeights(day: LocalDate): Flow<Pair<ShownWeight?, WeekWeight?>> {
        val dates = weightDates(day)
        return combine(latestWeight(), weightRepository.between(dates), syncedRepository.between(dates)) { latest, manual, days ->
            latest to weekWeight(day, dailyWeights(manual, days.mapNotNull(SyncedDay::weight)))
        }
    }

    private fun latestWeight(): Flow<ShownWeight?> = combine(
        weightRepository.latest(),
        syncedRepository.latestWeight(),
    ) { manual, synced ->
        when {
            manual == null -> synced?.let(ShownWeight::Synced)
            synced == null || manual.measuredAt >= synced.value.measuredAt -> ShownWeight.Manual(manual)
            else -> ShownWeight.Synced(synced)
        }
    }

    private fun sourceUpdates(): Flow<List<SourceUpdate>> =
        combine(Source.entries.map(syncedRepository::statuses)) { all ->
            Source.entries.zip(all).filter { (_, statuses) -> statuses.isNotEmpty() }.map { (source, statuses) ->
                SourceUpdate(
                    source = source,
                    updatedAt = statuses.values.mapNotNull { it.lastSuccessAt }.maxOrNull(),
                    hasProblem = statuses.values.any { it.error != null && it.error != SyncError.NOT_ALLOWED },
                )
            }
        }

    private fun currentDate(): LocalDate = now().atZone(zone()).toLocalDate()

    private fun currentSlot(): MealSlot = EntryRules.mealSlotAt(now().atZone(zone()).toLocalTime())

    private companion object {
        const val HISTORY_PAGE = 30
        const val FREQUENT_MEAL_DAYS = 60L
        const val FREQUENT_MEALS = 6
        const val USUAL_SETS = 3
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
