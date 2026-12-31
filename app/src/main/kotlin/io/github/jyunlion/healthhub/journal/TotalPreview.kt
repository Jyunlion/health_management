package io.github.jyunlion.healthhub.journal

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.journal.Energy
import io.github.jyunlion.healthhub.core.journal.dayEnergyAfter
import io.github.jyunlion.healthhub.ui.Muted
import java.time.Instant

data class PlannedMeals(val added: List<Energy?>, val at: Instant? = null, val replacing: String? = null)

typealias TotalPreview = @Composable (PlannedMeals) -> Unit

@Composable
fun DayTotalPreview(viewModel: JournalViewModel, today: TodayState?, numbers: HomeNumbers, planned: PlannedMeals) {
    if (!numbers.energy) return
    val now = viewModel.clock()
    val date = planned.at?.atZone(now.zone)?.toLocalDate() ?: now.toLocalDate()
    val isToday = date == now.toLocalDate()
    val entries by remember(viewModel, date) { viewModel.entriesOn(date) }.collectAsStateWithLifecycle(null)
    val total = entries?.let { dayEnergyAfter(it, planned.added, planned.replacing) } ?: return
    val kcal = total.kcal ?: return
    val moment = stringResource(
        when {
            planned.replacing != null -> R.string.preview_after_saving
            planned.added.size > 1 -> R.string.preview_with_these
            else -> R.string.preview_with_this
        },
    )
    val day = if (isToday) stringResource(R.string.preview_today) else date.dateText(now.toLocalDate())
    val reference = if (isToday && numbers.comparison) today?.referenceKcal(numbers.reference) else null
    Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
        Text(
            text = stringResource(R.string.preview_total, moment, day, energyText(kcal, total.includesEstimate)),
            style = MaterialTheme.typography.titleMedium,
        )
        reference?.let { Muted(stringResource(R.string.preview_reference, stringResource(R.string.energy_value, it))) }
        total.mealsWithoutEnergy.takeIf { it > 0 }?.let { Muted(stringResource(R.string.energy_missing_more, it)) }
    }
}
