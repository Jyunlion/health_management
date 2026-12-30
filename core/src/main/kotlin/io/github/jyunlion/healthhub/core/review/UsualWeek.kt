package io.github.jyunlion.healthhub.core.review

import io.github.jyunlion.healthhub.core.journal.EntryKind
import java.time.LocalDate

const val USUAL_WEEKS = 13
const val MIN_USUAL_WEEKS = 4

data class UsualWeek(val weeks: Int, val facts: PeriodFacts) {
    val loggedDays: Double get() = facts.loggedDays.toDouble() / weeks

    fun count(kind: EntryKind): Double = (facts.counts[kind] ?: 0).toDouble() / weeks
}

fun usualDates(week: ClosedRange<LocalDate>): ClosedRange<LocalDate> =
    week.start.minusWeeks(USUAL_WEEKS.toLong())..week.start.minusDays(1)

fun usualWeek(facts: PeriodFacts, loggedDates: Collection<LocalDate>): UsualWeek? {
    val weeks = loggedDates.filter { it in facts.dates }.distinctBy { weekOf(it).start }.size
    return if (weeks < MIN_USUAL_WEEKS) null else UsualWeek(weeks, facts)
}
