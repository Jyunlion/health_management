package io.github.jyunlion.healthhub

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.jyunlion.healthhub.garmin.GarminViewModel
import io.github.jyunlion.healthhub.healthconnect.HealthConnectViewModel
import io.github.jyunlion.healthhub.journal.JournalApp
import io.github.jyunlion.healthhub.journal.JournalViewModel
import io.github.jyunlion.healthhub.settings.SettingsScreen
import io.github.jyunlion.healthhub.ui.HealthHubTheme
import io.github.jyunlion.healthhub.weight.WeightViewModel

class MainActivity : ComponentActivity() {
    private val journal: JournalViewModel by viewModels {
        viewModelFactory {
            initializer {
                val app = application as HealthHubApp
                JournalViewModel(app.journalRepository, app.syncedRepository, app.weightRepository)
            }
        }
    }

    private val weights: WeightViewModel by viewModels {
        viewModelFactory {
            initializer { WeightViewModel((application as HealthHubApp).weightRepository) }
        }
    }

    private val garmin: GarminViewModel by viewModels {
        viewModelFactory {
            initializer {
                val app = application as HealthHubApp
                GarminViewModel(app.garminSync, app.syncedRepository)
            }
        }
    }

    private val healthConnect: HealthConnectViewModel by viewModels {
        viewModelFactory {
            initializer {
                val app = application as HealthHubApp
                HealthConnectViewModel(app.healthConnectSync, app.syncedRepository)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            HealthHubTheme {
                JournalApp(journal, weights) { modifier -> SettingsScreen(garmin, healthConnect, modifier) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        journal.refreshDate()
        garmin.syncIfStale()
        healthConnect.syncIfStale()
    }
}
