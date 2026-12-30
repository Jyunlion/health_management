package io.github.jyunlion.healthhub.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.backup.BackupViewModel
import io.github.jyunlion.healthhub.estimate.EstimateViewModel
import io.github.jyunlion.healthhub.garmin.GarminViewModel
import io.github.jyunlion.healthhub.healthconnect.HealthConnectViewModel
import io.github.jyunlion.healthhub.journal.HomeDisplay
import io.github.jyunlion.healthhub.lock.AppLock
import io.github.jyunlion.healthhub.lock.DeviceAuthenticator
import io.github.jyunlion.healthhub.product.ProductSettings
import io.github.jyunlion.healthhub.reminder.EveningReminder

@Composable
fun SettingsScreen(
    garmin: GarminViewModel,
    healthConnect: HealthConnectViewModel,
    estimates: EstimateViewModel,
    products: ProductSettings,
    home: HomeDisplay,
    reminder: EveningReminder,
    lock: AppLock,
    authenticator: DeviceAuthenticator,
    backup: BackupViewModel,
    onPickBackup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
    ) {
        Heading(R.string.tab_settings, MaterialTheme.typography.headlineSmall)
        Heading(R.string.reminder_title, MaterialTheme.typography.titleMedium)
        ReminderSection(reminder)
        Heading(R.string.home_title, MaterialTheme.typography.titleMedium, Modifier.padding(top = 16.dp))
        HomeSection(home)
        Heading(R.string.sources_title, MaterialTheme.typography.titleMedium, Modifier.padding(top = 16.dp))
        GarminSection(garmin)
        HealthConnectSection(healthConnect)
        Heading(R.string.estimate_heading, MaterialTheme.typography.titleMedium, Modifier.padding(top = 16.dp))
        EstimateSection(estimates)
        Heading(R.string.scan_heading, MaterialTheme.typography.titleMedium, Modifier.padding(top = 16.dp))
        ProductSection(products)
        Heading(R.string.privacy_title, MaterialTheme.typography.titleMedium, Modifier.padding(top = 16.dp))
        Secondary(stringResource(R.string.privacy_where))
        LockSection(lock, authenticator)
        BackupSection(backup, onPickBackup)
    }
}

@Composable
private fun Heading(@StringRes text: Int, style: TextStyle, modifier: Modifier = Modifier) {
    Text(stringResource(text), style = style, modifier = modifier.semantics { heading() })
}
