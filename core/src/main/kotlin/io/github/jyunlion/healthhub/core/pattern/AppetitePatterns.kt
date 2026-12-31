package io.github.jyunlion.healthhub.core.pattern

import io.github.jyunlion.healthhub.core.journal.Entry
import io.github.jyunlion.healthhub.core.journal.EntryDetail
import io.github.jyunlion.healthhub.core.journal.EntryKind
import java.time.Duration
import java.time.LocalDate

private val SHORT_GAP: Duration = Duration.ofHours(2)
private val LONG_GAP: Duration = Duration.ofHours(4)

enum class Appetite(val kind: EntryKind) { HUNGER(EntryKind.HUNGER), CRAVING(EntryKind.CRAVING) }

enum class DayPart(val from: Int, val until: Int) {
    NIGHT(0, 5),
    MORNING(5, 11),
    NOON(11, 14),
    AFTERNOON(14, 17),
    EVENING(17, 21),
    LATE(21, 24),
}

enum class MealGap { SHORT, MEDIUM, LONG, NONE }

data class PartCount(val part: DayPart, val times: Int)

data class GapCount(val gap: MealGap, val times: Int)

data class AppetiteEpisode(val entry: Entry, val mealsBefore: List<Entry>, val sleepBefore: Duration?)

data class AppetitePatterns(
    val appetite: Appetite,
    val episodes: List<AppetiteEpisode>,
    val parts: List<PartCount>,
    val gaps: List<GapCount>,
    val nightsWith: NightAverage?,
    val nightsWithout: NightAverage?,
)

fun appetitePatterns(
    entries: List<Entry>,
    sleep: Map<LocalDate, Duration>,
    today: LocalDate,
    appetite: Appetite,
): AppetitePatterns {
    val meals = entries.filter { it.detail is EntryDetail.Meal }.sortedBy(Entry::occurredAt)
    val episodes = entries
        .filter { it.detail.kind == appetite.kind }
        .sortedByDescending(Entry::occurredAt)
        .map { entry -> AppetiteEpisode(entry, meals.filter { it.isShortlyBefore(entry) }, sleep[entry.loggedDay]) }
    val days = entries.map(Entry::loggedDay).filter { it < today }.toSet()
    val daysWith = episodes.map { it.entry.loggedDay }.toSet()
    return AppetitePatterns(
        appetite = appetite,
        episodes = episodes,
        parts = episodes.groupingBy { it.entry.dayPart }.eachCount()
            .map { (part, times) -> PartCount(part, times) }
            .sortedWith(compareByDescending(PartCount::times).thenBy(PartCount::part)),
        gaps = episodes.groupingBy(AppetiteEpisode::gap).eachCount()
            .map { (gap, times) -> GapCount(gap, times) }
            .sortedBy(GapCount::gap),
        nightsWith = nightAverage(days.filter { it in daysWith }.mapNotNull(sleep::get)),
        nightsWithout = nightAverage(days.filter { it !in daysWith }.mapNotNull(sleep::get)),
    )
}

private val Entry.dayPart: DayPart
    get() = occurredAt.atZone(zone).hour.let { hour -> DayPart.entries.first { hour < it.until } }

private val AppetiteEpisode.gap: MealGap
    get() {
        val last = mealsBefore.lastOrNull() ?: return MealGap.NONE
        val passed = Duration.between(last.occurredAt, entry.occurredAt)
        return when {
            passed < SHORT_GAP -> MealGap.SHORT
            passed < LONG_GAP -> MealGap.MEDIUM
            else -> MealGap.LONG
        }
    }
