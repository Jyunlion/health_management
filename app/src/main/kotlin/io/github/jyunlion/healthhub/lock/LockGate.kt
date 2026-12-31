package io.github.jyunlion.healthhub.lock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.withResumed
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.ui.rememberTime
import io.github.jyunlion.healthhub.ui.skyGlow
import java.time.LocalTime

@Composable
fun LockGate(lock: AppLock, authenticator: DeviceAuthenticator, content: @Composable () -> Unit) {
    val locked by lock.locked.collectAsStateWithLifecycle()
    val holder = rememberSaveableStateHolder()
    if (locked) {
        LockScreen(authenticator, lock::unlock)
    } else {
        holder.SaveableStateProvider("content", content)
    }
}

@Composable
private fun LockScreen(authenticator: DeviceAuthenticator, onUnlock: () -> Unit) {
    val owner = LocalLifecycleOwner.current
    var available by remember { mutableStateOf(authenticator.isAvailable()) }
    LifecycleResumeEffect(authenticator) {
        available = authenticator.isAvailable()
        onPauseOrDispose {}
    }
    LaunchedEffect(authenticator) {
        owner.withResumed { if (authenticator.isAvailable()) authenticator.authenticate(onUnlock) }
    }
    val time = rememberTime(LocalTime::now)
    Surface(Modifier.fillMaxSize()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .skyGlow(time, MaterialTheme.colorScheme.background)
                .safeDrawingPadding()
                .padding(32.dp),
        ) {
            Text(
                text = stringResource(R.string.lock_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            if (available) {
                Button(onClick = { authenticator.authenticate(onUnlock) }) {
                    Text(stringResource(R.string.lock_unlock))
                }
            } else {
                Text(
                    text = stringResource(R.string.lock_no_screen_lock),
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                )
                Button(onClick = onUnlock) { Text(stringResource(R.string.lock_continue)) }
            }
        }
    }
}
