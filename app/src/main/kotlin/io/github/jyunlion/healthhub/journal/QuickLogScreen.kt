package io.github.jyunlion.healthhub.journal

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first

@Composable
fun QuickLogScreen(viewModel: JournalViewModel, onDone: () -> Unit) {
    val message by viewModel.message.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.message.dropWhile { it == null }.first { it == null }
        onDone()
    }
    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(viewModel) {
                detectTapGestures { viewModel.message.value?.let(viewModel::clearMessage) }
            }
            .safeDrawingPadding(),
    ) {
        message?.let { shown ->
            JournalMessageBar(shown, viewModel::undo, onDetail = null) { viewModel.clearMessage(shown) }
        }
    }
}
