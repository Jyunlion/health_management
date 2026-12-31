package io.github.jyunlion.healthhub.journal

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.journal.Entry
import io.github.jyunlion.healthhub.core.product.ProductOrigin
import io.github.jyunlion.healthhub.core.product.ScannedProduct
import io.github.jyunlion.healthhub.estimate.EstimateDialog
import io.github.jyunlion.healthhub.estimate.EstimateStep
import io.github.jyunlion.healthhub.estimate.EstimateViewModel
import io.github.jyunlion.healthhub.pattern.PatternViewModel
import io.github.jyunlion.healthhub.product.ScanDialog
import io.github.jyunlion.healthhub.product.ScanStep
import io.github.jyunlion.healthhub.product.ScanViewModel
import io.github.jyunlion.healthhub.review.ReviewViewModel
import io.github.jyunlion.healthhub.trend.TrendViewModel
import io.github.jyunlion.healthhub.ui.rememberTime
import io.github.jyunlion.healthhub.ui.skyGlow
import io.github.jyunlion.healthhub.weight.WeightEditor
import io.github.jyunlion.healthhub.weight.WeightMessage
import io.github.jyunlion.healthhub.weight.WeightViewModel
import kotlinx.coroutines.delay

private const val MESSAGE_MILLIS = 8_000L

private enum class Tab(@param:StringRes val label: Int, @param:DrawableRes val icon: Int) {
    LOG(R.string.tab_log, R.drawable.ic_log),
    HISTORY(R.string.tab_history, R.drawable.ic_history),
    SETTINGS(R.string.tab_settings, R.drawable.ic_settings),
}

@Composable
fun JournalApp(
    viewModel: JournalViewModel,
    weights: WeightViewModel,
    trends: TrendViewModel,
    patterns: PatternViewModel,
    reviews: ReviewViewModel,
    home: HomeDisplay,
    estimates: EstimateViewModel,
    scans: ScanViewModel,
    onScan: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickPhoto: () -> Unit,
    settings: @Composable (Modifier) -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(Tab.LOG) }
    val today by viewModel.today.collectAsStateWithLifecycle()
    val numbers by home.numbers.collectAsStateWithLifecycle()
    val meals by viewModel.frequentMeals.collectAsStateWithLifecycle()
    val savedMeals by viewModel.savedMeals.collectAsStateWithLifecycle()
    val usualSets by viewModel.usualSets.collectAsStateWithLifecycle()
    val foods by viewModel.foods.collectAsStateWithLifecycle()
    var findingMeal by rememberSaveable { mutableStateOf(false) }
    val editor by viewModel.editor.collectAsStateWithLifecycle()
    val mealEditor by viewModel.mealEditor.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val estimateSetup by estimates.setup.collectAsStateWithLifecycle()
    val estimateStep by estimates.step.collectAsStateWithLifecycle()
    val scanStep by scans.step.collectAsStateWithLifecycle()
    val weightDraft by weights.draft.collectAsStateWithLifecycle()
    val weightMessage by weights.message.collectAsStateWithLifecycle()

    val canEstimate = estimateSetup.ready == true
    LaunchedEffect(estimateStep) {
        when (val step = estimateStep) {
            is EstimateStep.Done -> viewModel.review(step.estimate)
            is EstimateStep.LabelRead -> viewModel.review(step.product)
            else -> return@LaunchedEffect
        }
        estimates.cancel()
    }
    val isEditing = editor != null
    LaunchedEffect(isEditing) { if (!isEditing) estimates.forget() }
    LaunchedEffect(scanStep) {
        val done = scanStep as? ScanStep.Done ?: return@LaunchedEffect
        viewModel.review(done.product)
        scans.close()
    }

    val time = rememberTime { viewModel.clock().toLocalTime() }
    val glow = Modifier.skyGlow(time, MaterialTheme.colorScheme.background)

    Scaffold(
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { item ->
                    NavigationBarItem(
                        selected = tab == item,
                        onClick = { tab = item },
                        icon = { Icon(painterResource(item.icon), contentDescription = null) },
                        label = { Text(stringResource(item.label)) },
                    )
                }
            }
        },
        snackbarHost = {
            val shown = message
            val shownWeight = weightMessage
            if (shownWeight != null) {
                WeightMessageBar(shownWeight, weights::undo) { weights.clearMessage(shownWeight) }
            } else if (shown != null) {
                JournalMessageBar(shown, viewModel::undo, viewModel::edit, numbers.energy) { viewModel.clearMessage(shown) }
            }
        },
    ) { padding: PaddingValues ->
        when (tab) {
            Tab.LOG -> LogScreen(
                state = today,
                numbers = numbers,
                meals = meals,
                onLog = viewModel::log,
                onLogAgain = viewModel::logAgain,
                onEstimatePhoto = onTakePhoto.takeIf { canEstimate },
                onScan = onScan,
                onFindMeal = { findingMeal = true },
                onOpen = viewModel::edit,
                onAddWeight = weights::add,
                time = time,
                padding = padding,
            )
            Tab.HISTORY -> HistoryPages(viewModel, weights, trends, patterns, reviews, glow.padding(padding))
            Tab.SETTINGS -> settings(glow.padding(padding))
        }
    }

    val preview: TotalPreview = { DayTotalPreview(viewModel, today, numbers, it) }

    if (findingMeal) {
        fun close(action: () -> Unit) {
            findingMeal = false
            action()
        }
        LaunchedEffect(Unit) { viewModel.findFoods() }
        MealSearchSheet(
            meals = savedMeals,
            foods = foods,
            sets = usualSets,
            now = viewModel.clock(),
            onLog = { meal, at -> close { viewModel.logSaved(meal, at) } },
            onLogSeveral = { meals, at -> close { viewModel.logSaved(meals, at) } },
            onLogFood = { food, name, grams, at -> close { viewModel.logFood(food, name, grams, at) } },
            onLogNamed = { name, at -> close { viewModel.logNamed(name, at) } },
            onEstimate = if (canEstimate) { text -> close { estimates.describe(text) } } else null,
            preview = preview,
            onAdd = { close { viewModel.addMeal(it) } },
            onEdit = { close { viewModel.editMeal(it) } },
            onDismiss = { findingMeal = false },
        )
    }
    mealEditor?.let { state ->
        SavedMealEditor(
            state = state,
            saveFailed = message == JournalMessage.Failed,
            onChange = viewModel::changeMeal,
            onSave = viewModel::saveMeal,
            onForget = viewModel::forgetMeal,
            onDismiss = viewModel::dismissMeal,
        )
    }
    editor?.let { state ->
        EntryEditor(
            state = state,
            meals = meals,
            savedMeals = savedMeals,
            foods = foods,
            saveFailed = message == JournalMessage.Failed,
            onEstimate = if (canEstimate) estimates::describe else null,
            onRefine = if (canEstimate) estimates::refine else null,
            preview = preview,
            onChange = viewModel::change,
            onServing = viewModel::changeServing,
            onSave = viewModel::saveEdit,
            onDelete = viewModel::deleteEdited,
            onDismiss = viewModel::dismissEdit,
        )
    }
    estimateStep?.let { step ->
        EstimateDialog(
            step = step,
            onEstimate = estimates::estimateText,
            onTakePhoto = { text ->
                estimates.describe(text)
                onTakePhoto()
            },
            onPickPhoto = { text ->
                estimates.describe(text)
                onPickPhoto()
            },
            onRetry = estimates::retry,
            onCancel = estimates::cancel,
        )
    }
    scanStep?.let { step ->
        fun readLabel(missing: ScanStep.Missing, getPhoto: () -> Unit) {
            scans.close()
            estimates.expectLabel(missing.barcode, missing.name)
            getPhoto()
        }
        ScanDialog(
            step = step,
            canReadLabel = canEstimate,
            onType = scans::scanned,
            onAnswer = scans::answer,
            onRetry = scans::retry,
            onTakeLabel = { readLabel(it, onTakePhoto) },
            onPickLabel = { readLabel(it, onPickPhoto) },
            onFillIn = {
                scans.close()
                viewModel.review(ScannedProduct(it.barcode, it.name, ProductOrigin.TYPED))
            },
            onLog = { meal, portion ->
                scans.close()
                viewModel.logSaved(meal, portion)
            },
            preview = preview,
            onChange = scans::change,
            onClose = scans::close,
        )
    }
    weightDraft?.let { draft ->
        WeightEditor(
            draft = draft,
            saveFailed = weightMessage == WeightMessage.Failed,
            onChange = weights::change,
            onSave = weights::save,
            onDelete = weights::deleteEdited,
            onDismiss = weights::dismiss,
        )
    }
}

@Composable
internal fun JournalMessageBar(
    message: JournalMessage,
    onUndo: () -> Unit,
    onDetail: ((Entry) -> Unit)?,
    showsEnergy: Boolean = false,
    onTimeout: () -> Unit,
) {
    val text = when (message) {
        is JournalMessage.Logged -> listOf(
            if (message.isToday) {
                stringResource(R.string.message_logged, message.entry.loggedName())
            } else {
                stringResource(R.string.message_logged_on, message.entry.loggedName(), message.entry.date.dateText())
            },
            message.entry.loggedNumbers(showsEnergy),
        ).filter(String::isNotEmpty).joinToString("：")
        is JournalMessage.LoggedMeals -> if (message.isToday) {
            stringResource(R.string.message_logged_meals, message.entries.size)
        } else {
            stringResource(R.string.message_logged_meals_on, message.entries.size, message.entries.first().date.dateText())
        }
        is JournalMessage.Deleted -> stringResource(R.string.message_deleted, message.entry.title())
        is JournalMessage.Saved -> if (message.isToday) {
            stringResource(R.string.message_saved)
        } else {
            stringResource(R.string.message_saved_on, message.entry.date.dateText())
        }
        is JournalMessage.MealSaved -> stringResource(R.string.message_meal_saved, message.meal.name)
        is JournalMessage.MealForgotten -> stringResource(R.string.message_meal_forgotten, message.meal.name)
        is JournalMessage.Discarded, is JournalMessage.MealDiscarded -> stringResource(R.string.message_discarded)
        JournalMessage.Failed -> stringResource(R.string.message_failed)
    }
    MessageBar(message, text, onTimeout) {
        when (message) {
            is JournalMessage.Logged -> {
                MessageAction(R.string.action_undo, onUndo)
                if (onDetail != null) MessageAction(R.string.action_detail) { onDetail(message.entry) }
            }
            is JournalMessage.LoggedMeals,
            is JournalMessage.Deleted,
            is JournalMessage.MealForgotten,
            -> MessageAction(R.string.action_undo, onUndo)
            is JournalMessage.Discarded, is JournalMessage.MealDiscarded -> MessageAction(R.string.action_resume, onUndo)
            is JournalMessage.Saved, is JournalMessage.MealSaved, JournalMessage.Failed -> Unit
        }
    }
}

@Composable
private fun WeightMessageBar(message: WeightMessage, onUndo: () -> Unit, onTimeout: () -> Unit) {
    val name = stringResource(R.string.weight_label)
    val text = when (message) {
        is WeightMessage.Added -> stringResource(R.string.message_logged, name)
        is WeightMessage.Deleted -> stringResource(R.string.message_deleted, name)
        is WeightMessage.Discarded -> stringResource(R.string.message_discarded)
        WeightMessage.Failed -> stringResource(R.string.message_failed)
    }
    MessageBar(message, text, onTimeout) {
        when (message) {
            is WeightMessage.Added, is WeightMessage.Deleted -> MessageAction(R.string.action_undo, onUndo)
            is WeightMessage.Discarded -> MessageAction(R.string.action_resume, onUndo)
            WeightMessage.Failed -> Unit
        }
    }
}

@Composable
private fun MessageBar(key: Any, text: String, onTimeout: () -> Unit, actions: @Composable RowScope.() -> Unit) {
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(key) {
        delay(
            accessibility?.calculateRecommendedTimeoutMillis(
                originalTimeoutMillis = MESSAGE_MILLIS,
                containsText = true,
                containsControls = true,
            ) ?: MESSAGE_MILLIS,
        )
        onTimeout()
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 12.dp),
            )
            actions()
        }
    }
}

@Composable
private fun MessageAction(@StringRes label: Int, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary),
    ) {
        Text(stringResource(label))
    }
}
