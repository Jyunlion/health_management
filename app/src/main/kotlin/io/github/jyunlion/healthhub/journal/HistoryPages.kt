package io.github.jyunlion.healthhub.journal

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jyunlion.healthhub.pattern.PatternScreen
import io.github.jyunlion.healthhub.pattern.PatternViewModel
import io.github.jyunlion.healthhub.trend.TrendScreen
import io.github.jyunlion.healthhub.trend.TrendViewModel
import io.github.jyunlion.healthhub.weight.WeightViewModel
import java.time.LocalDate

private enum class HistoryPage { LIST, TRENDS, PATTERNS }

@Composable
fun HistoryPages(
    journal: JournalViewModel,
    weights: WeightViewModel,
    trends: TrendViewModel,
    patterns: PatternViewModel,
    modifier: Modifier = Modifier,
) {
    var page by rememberSaveable { mutableStateOf(HistoryPage.LIST) }
    var openedDay by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    val pages = rememberSaveableStateHolder()
    val today by journal.today.collectAsStateWithLifecycle()

    val date = openedDay
    if (date != null) {
        val day by journal.day.collectAsStateWithLifecycle()
        LaunchedEffect(date) { journal.openDay(date) }
        BackHandler { openedDay = null }
        DayScreen(date, day, today?.date, journal::edit, weights::edit, { openedDay = null }, modifier)
        return
    }

    fun back() {
        pages.removeState(page)
        page = HistoryPage.LIST
    }
    BackHandler(enabled = page != HistoryPage.LIST, onBack = ::back)
    pages.SaveableStateProvider(page) {
        when (page) {
            HistoryPage.LIST -> {
                val history by journal.history.collectAsStateWithLifecycle()
                HistoryScreen(
                    state = history,
                    today = today?.date,
                    onOpen = journal::edit,
                    onOpenWeight = weights::edit,
                    onFilter = journal::filterHistory,
                    onSearch = journal::searchHistory,
                    onMore = journal::showMoreHistory,
                    onTrends = {
                        trends.refreshDate()
                        page = HistoryPage.TRENDS
                    },
                    onPatterns = {
                        patterns.refreshDate()
                        page = HistoryPage.PATTERNS
                    },
                    modifier = modifier,
                )
            }
            HistoryPage.TRENDS -> TrendScreen(trends, ::back, { openedDay = it }, modifier)
            HistoryPage.PATTERNS -> PatternScreen(patterns, ::back, { openedDay = it }, modifier)
        }
    }
}
