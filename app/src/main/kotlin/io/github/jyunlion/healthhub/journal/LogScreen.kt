package io.github.jyunlion.healthhub.journal

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.journal.Entry
import io.github.jyunlion.healthhub.core.journal.EntryDetail
import io.github.jyunlion.healthhub.core.journal.EntryKind
import io.github.jyunlion.healthhub.ui.Fact
import io.github.jyunlion.healthhub.ui.FactCards
import io.github.jyunlion.healthhub.ui.Muted
import io.github.jyunlion.healthhub.ui.columnsForFont
import io.github.jyunlion.healthhub.ui.skyScene
import java.time.LocalTime

private const val VEIL = 0.94f
private val UNIT_SIZE = 0.65.em
private val SIDE = 20.dp
private val ARC = 132.dp

@Composable
fun LogScreen(
    state: TodayState?,
    numbers: HomeNumbers,
    meals: List<EntryDetail.Meal>,
    onLog: (EntryKind) -> Unit,
    onLogAgain: (EntryDetail.Meal) -> Unit,
    onEstimatePhoto: (() -> Unit)?,
    onScan: () -> Unit,
    onFindMeal: () -> Unit,
    onOpen: (Entry) -> Unit,
    onAddWeight: () -> Unit,
    time: LocalTime,
    padding: PaddingValues,
) {
    val entries = state?.entries.orEmpty()
    val list = rememberLazyListState()
    val background = MaterialTheme.colorScheme.background
    val sides = Modifier.padding(horizontal = SIDE)
    Box(Modifier.fillMaxSize()) {
        LazyColumn(state = list, contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 24.dp)) {
            item(key = "sky") { SkyHeader(state, numbers, time, padding.calculateTopPadding()) }
            item {
                if (numbers.energy) {
                    Heading(stringResource(R.string.log_title), sides.padding(bottom = 10.dp))
                }
                KindButtons(onLog, sides)
                MealButtons(onEstimatePhoto, onScan, onFindMeal, sides)
                if (meals.isNotEmpty()) MealShortcuts(meals, onLogAgain, sides)
                Spacer(Modifier.height(28.dp))
            }
            if (state != null) {
                item { Today(state, numbers, onAddWeight, sides) }
                items(entries, key = Entry::id) { entry ->
                    EntryLine(entry, onOpen, Modifier.animateItem(), showsEnergy = numbers.energy)
                }
            }
        }
        Spacer(
            Modifier
                .fillMaxWidth()
                .height(padding.calculateTopPadding())
                .drawBehind {
                    val scrolled = if (list.firstVisibleItemIndex > 0) 1f else list.firstVisibleItemScrollOffset / 32.dp.toPx()
                    drawRect(background, alpha = scrolled.coerceAtMost(1f) * VEIL)
                },
        )
    }
}

@Composable
private fun SkyHeader(state: TodayState?, numbers: HomeNumbers, time: LocalTime, statusBar: Dp) {
    Column {
        Box(
            Modifier
                .fillMaxWidth()
                .skyScene(time, MaterialTheme.colorScheme.background, SIDE, ARC),
        ) {
            val place = Modifier.padding(start = SIDE, end = SIDE, top = statusBar + 12.dp, bottom = ARC)
            if (numbers.energy) {
                EnergyInSky(mainEnergyFacts(state, numbers), place)
            } else {
                Text(
                    text = stringResource(R.string.log_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = place.semantics { heading() },
                )
            }
        }
        DayStrip(state?.entries.orEmpty(), Modifier.padding(horizontal = SIDE))
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun EnergyInSky(facts: List<Fact>, modifier: Modifier) {
    Column(modifier) {
        Heading(stringResource(R.string.energy_today))
        Spacer(Modifier.height(8.dp))
        facts.chunked(columnsForFont()).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                row.forEach { fact ->
                    Column(
                        Modifier
                            .weight(1f)
                            .semantics(mergeDescendants = true) {},
                    ) {
                        Text(fact.label, style = MaterialTheme.typography.bodyMedium)
                        BigValue(fact.value)
                        fact.note?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    }
                }
            }
        }
    }
}

@Composable
private fun BigValue(value: String) {
    val digitsEnd = value.indexOfLast(Char::isDigit) + 1
    Text(
        text = buildAnnotatedString {
            append(value)
            if (digitsEnd > 0) addStyle(SpanStyle(fontSize = UNIT_SIZE), digitsEnd, value.length)
        },
        style = MaterialTheme.typography.headlineSmall,
        maxLines = 1,
        softWrap = false,
        autoSize = TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = MaterialTheme.typography.headlineSmall.fontSize),
    )
}

@Composable
private fun Heading(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = modifier.semantics { heading() })
}

@Composable
private fun Today(state: TodayState, numbers: HomeNumbers, onAddWeight: () -> Unit, modifier: Modifier) {
    Column(modifier) {
        Heading(state.date.dateText(), Modifier.padding(bottom = 10.dp))
        FactCards(
            listOfNotNull(
                if (numbers.weight) weightFact(state, onAddWeight) else null,
                *(if (numbers.energy) energyFacts(state, numbers) else emptyList()).toTypedArray(),
                *state.synced?.let { syncedFacts(it) }.orEmpty().toTypedArray(),
            ),
        )
        if (!numbers.weight) TextButton(onClick = onAddWeight) { Text(stringResource(R.string.weight_add)) }
        state.synced?.let { SyncedNotes(it) }
        if (state.entries.isEmpty()) {
            Text(
                text = stringResource(R.string.today_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp),
            )
        } else {
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun KindButtons(onLog: (EntryKind) -> Unit, modifier: Modifier = Modifier) {
    val columns = columnsForFont()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        EntryKind.entries.chunked(columns).forEach { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.height(IntrinsicSize.Min),
            ) {
                row.forEach { kind ->
                    KindButton(
                        kind = kind,
                        onClick = { onLog(kind) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }
        }
    }
}

@Composable
private fun MealButtons(
    onEstimatePhoto: (() -> Unit)?,
    onScan: () -> Unit,
    onFindMeal: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier.padding(top = 12.dp)) {
        OutlinedButton(onClick = onFindMeal) { Text(stringResource(R.string.meals_find)) }
        OutlinedButton(onClick = onScan) { Text(stringResource(R.string.scan_button)) }
        if (onEstimatePhoto != null) {
            OutlinedButton(onClick = onEstimatePhoto) { Text(stringResource(R.string.estimate_by_photo)) }
        }
    }
}

@Composable
private fun MealShortcuts(
    meals: List<EntryDetail.Meal>,
    onLogAgain: (EntryDetail.Meal) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    Column(modifier.padding(top = 16.dp)) {
        Text(
            text = stringResource(R.string.meals_again),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), maxLines = 2) {
            meals.forEach { meal ->
                AssistChip(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        onLogAgain(meal)
                    },
                    label = { Text(meal.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
            }
        }
    }
}

@Composable
private fun KindButton(kind: EntryKind, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    Surface(
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            onClick()
        },
        color = Color.Transparent,
        contentColor = Color.White,
        shape = RoundedCornerShape(22.dp),
        modifier = modifier.semantics { role = Role.Button },
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .background(kind.fill),
        ) {
            Icon(
                painter = painterResource(kind.icon),
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.2f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 14.dp, y = (-10).dp)
                    .requiredSize(108.dp),
            )
            Column(
                verticalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxHeight()
                    .heightIn(min = 108.dp)
                    .padding(16.dp),
            ) {
                Icon(painterResource(kind.icon), contentDescription = null, modifier = Modifier.size(30.dp))
                Text(stringResource(kind.label), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
fun EntryLine(
    entry: Entry,
    onOpen: (Entry) -> Unit,
    modifier: Modifier = Modifier,
    showsEnergy: Boolean = true,
) {
    RecordLine(
        time = entry.occurredAt.timeText(entry.zone),
        icon = entry.detail.kind.icon,
        color = entry.detail.kind.color,
        title = entry.title(),
        summary = entry.summary(showsEnergy),
        onOpen = { onOpen(entry) },
        modifier = modifier,
        iconDescription = if (entry.detail is EntryDetail.Meal) stringResource(R.string.kind_meal) else null,
    )
}

@Composable
internal fun RecordLine(
    time: String,
    @DrawableRes icon: Int,
    color: Color,
    title: String,
    summary: String,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    iconDescription: String? = null,
) {
    Surface(onClick = onOpen, color = Color.Transparent, modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Text(time, style = MaterialTheme.typography.bodyLarge)
            Icon(
                painter = painterResource(icon),
                contentDescription = iconDescription,
                tint = color,
                modifier = Modifier
                    .background(color.copy(alpha = 0.18f), CircleShape)
                    .padding(8.dp)
                    .size(20.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                if (summary.isNotEmpty()) Muted(summary)
            }
            Icon(
                painter = painterResource(R.drawable.ic_chevron),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
