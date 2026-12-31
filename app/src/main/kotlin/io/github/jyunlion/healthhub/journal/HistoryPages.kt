package io.github.jyunlion.healthhub.journal

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.pattern.AppetiteScreen
import io.github.jyunlion.healthhub.pattern.PatternScreen
import io.github.jyunlion.healthhub.pattern.PatternViewModel
import io.github.jyunlion.healthhub.review.ReviewViewModel
import io.github.jyunlion.healthhub.review.SummaryScreen
import io.github.jyunlion.healthhub.review.WeekScreen
import io.github.jyunlion.healthhub.trend.TrendScreen
import io.github.jyunlion.healthhub.trend.TrendViewModel
import io.github.jyunlion.healthhub.weight.WeightViewModel
import java.time.LocalDate

enum class HistoryPage(@get:StringRes val title: Int?) {
    LIST(null),
    WEEK(R.string.week_title),
    TRENDS(R.string.trend_title),
    PATTERNS(R.string.pattern_title),
    APPETITE(R.string.appetite_title),
    SUMMARY(R.string.summary_title),
}

@Composable
fun HistoryPages(
    journal: JournalViewModel,
    weights: WeightViewModel,
    trends: TrendViewModel,
    patterns: PatternViewModel,
    reviews: ReviewViewModel,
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
                    onOpenPage = { opened ->
                        when (opened) {
                            HistoryPage.LIST -> Unit
                            HistoryPage.WEEK -> reviews.openWeek()
                            HistoryPage.TRENDS -> trends.refreshDate()
                            HistoryPage.PATTERNS, HistoryPage.APPETITE -> patterns.refreshDate()
                            HistoryPage.SUMMARY -> reviews.openSummary()
                        }
                        page = opened
                    },
                    modifier = modifier,
                )
            }
            HistoryPage.WEEK -> WeekScreen(reviews, ::back, modifier)
            HistoryPage.TRENDS -> TrendScreen(trends, ::back, { openedDay = it }, modifier)
            HistoryPage.PATTERNS -> PatternScreen(patterns, ::back, { openedDay = it }, modifier)
            HistoryPage.APPETITE -> AppetiteScreen(patterns, ::back, { openedDay = it }, modifier)
            HistoryPage.SUMMARY -> SummaryScreen(reviews, ::back, modifier)
        }
    }
}
