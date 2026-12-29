package io.github.jyunlion.healthhub.journal

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.jyunlion.healthhub.HealthHubApp
import io.github.jyunlion.healthhub.core.journal.EntryKind
import io.github.jyunlion.healthhub.ui.HealthHubTheme

class QuickLogActivity : ComponentActivity() {
    private val journal: JournalViewModel by viewModels {
        viewModelFactory {
            initializer {
                val app = application as HealthHubApp
                JournalViewModel(app.journalRepository, app.syncedRepository, app.weightRepository)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        val kind = EntryKind.entries.find { it.name == intent.getStringExtra(KIND) }
        if (kind == null) {
            finish()
            return
        }
        if (savedInstanceState == null) journal.log(kind)
        setContent { HealthHubTheme { QuickLogScreen(journal, ::finish) } }
    }

    companion object {
        const val KIND = "kind"
    }
}
