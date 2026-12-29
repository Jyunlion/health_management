package io.github.jyunlion.healthhub

import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager.LayoutParams
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.jyunlion.healthhub.garmin.GarminViewModel
import io.github.jyunlion.healthhub.healthconnect.HealthConnectViewModel
import io.github.jyunlion.healthhub.journal.JournalApp
import io.github.jyunlion.healthhub.journal.JournalViewModel
import io.github.jyunlion.healthhub.lock.LockGate
import io.github.jyunlion.healthhub.lock.SystemDeviceAuthenticator
import io.github.jyunlion.healthhub.settings.SettingsScreen
import io.github.jyunlion.healthhub.trend.TrendViewModel
import io.github.jyunlion.healthhub.ui.HealthHubTheme
import io.github.jyunlion.healthhub.weight.WeightViewModel
import kotlinx.coroutines.launch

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

    private val trends: TrendViewModel by viewModels {
        viewModelFactory {
            initializer {
                val app = application as HealthHubApp
                TrendViewModel(app.journalRepository, app.syncedRepository, app.weightRepository)
            }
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

    private val lock by lazy { (application as HealthHubApp).appLock }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        val authenticator = SystemDeviceAuthenticator(this)
        lifecycleScope.launch {
            lock.enabled.collect { enabled ->
                window.setFlags(if (enabled) LayoutParams.FLAG_SECURE else 0, LayoutParams.FLAG_SECURE)
            }
        }
        setContent {
            HealthHubTheme {
                LockGate(lock, authenticator) {
                    JournalApp(journal, weights, trends) { modifier ->
                        SettingsScreen(garmin, healthConnect, lock, authenticator, modifier)
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        lock.returned()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) lock.left()
    }

    override fun onResume() {
        super.onResume()
        journal.refreshDate()
        garmin.syncIfStale()
        healthConnect.syncIfStale()
    }
}
