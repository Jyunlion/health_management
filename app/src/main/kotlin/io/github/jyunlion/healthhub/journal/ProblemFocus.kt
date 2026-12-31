package io.github.jyunlion.healthhub.journal

import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.github.jyunlion.healthhub.core.journal.EntryProblem

private val problemsFromTop = listOf(
    EntryProblem.TIME_IN_FUTURE,
    EntryProblem.NAME_MISSING,
    EntryProblem.NAME_TAKEN,
    EntryProblem.NAME_TOO_LONG,
    EntryProblem.ENERGY_OUT_OF_RANGE,
    EntryProblem.NUTRIENT_OUT_OF_RANGE,
    EntryProblem.LEVEL_OUT_OF_RANGE,
    EntryProblem.NOTE_TOO_LONG,
)

internal class ProblemFocus {
    var isWaiting by mutableStateOf(false)
    var problems by mutableStateOf(emptySet<EntryProblem>())
    val first: EntryProblem? get() = problemsFromTop.firstOrNull(problems::contains)
}

internal val LocalProblemFocus = compositionLocalOf<ProblemFocus?> { null }

@Composable
internal fun Modifier.shownWhenWrong(vararg problems: EntryProblem): Modifier {
    val focus = LocalProblemFocus.current ?: return this
    val requester = remember { BringIntoViewRequester() }
    val isWanted = focus.isWaiting && focus.first in problems
    LaunchedEffect(isWanted) {
        if (isWanted) {
            requester.bringIntoView()
            focus.isWaiting = false
        }
    }
    return bringIntoViewRequester(requester)
}
