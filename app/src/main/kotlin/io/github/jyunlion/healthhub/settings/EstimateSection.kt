package io.github.jyunlion.healthhub.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.estimate.EstimateSetup
import io.github.jyunlion.healthhub.estimate.EstimateViewModel
import io.github.jyunlion.healthhub.estimate.label

private const val KEY_PAGE = "https://platform.claude.com/settings/keys"
private const val RETENTION_PAGE = "https://privacy.claude.com/en/articles/7996866-how-long-do-you-store-my-api-data"

@Composable
fun EstimateSection(estimates: EstimateViewModel) {
    val setup by estimates.setup.collectAsStateWithLifecycle()
    var opened by rememberSaveable { mutableStateOf(false) }
    val links = LocalUriHandler.current

    Secondary(stringResource(R.string.estimate_intro))
    when (setup.ready) {
        null -> Unit
        true -> {
            Text(stringResource(R.string.estimate_on))
            OutlinedButton(onClick = {
                opened = false
                estimates.stop()
            }) { Text(stringResource(R.string.estimate_stop)) }
        }
        false -> if (opened) {
            Secondary(stringResource(R.string.estimate_data))
            TextButton(onClick = { links.open(RETENTION_PAGE) }) {
                Text(stringResource(R.string.estimate_retention_page))
            }
            KeyForm(setup, { links.open(KEY_PAGE) }, estimates::start)
        } else {
            OutlinedButton(onClick = { opened = true }) { Text(stringResource(R.string.estimate_set_up)) }
        }
    }
}

@Composable
private fun KeyForm(setup: EstimateSetup, onOpenPage: () -> Unit, onStart: (String) -> Unit) {
    val key = remember { TextFieldState() }
    Secondary(stringResource(R.string.estimate_steps))
    OutlinedButton(onClick = onOpenPage) { Text(stringResource(R.string.estimate_open_page)) }
    OutlinedSecureTextField(
        state = key,
        label = { Text(stringResource(R.string.estimate_key)) },
        supportingText = { Text(stringResource(setup.error?.label() ?: R.string.garmin_key_storage)) },
        isError = setup.error != null,
        enabled = !setup.checking,
        modifier = Modifier.fillMaxWidth(),
    )
    Button(onClick = { onStart(key.text.toString()) }, enabled = key.text.isNotBlank() && !setup.checking) {
        Text(stringResource(if (setup.checking) R.string.estimate_checking else R.string.estimate_start))
    }
}
