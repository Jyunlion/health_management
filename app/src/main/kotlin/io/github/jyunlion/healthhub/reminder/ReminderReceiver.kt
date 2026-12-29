package io.github.jyunlion.healthhub.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteException
import io.github.jyunlion.healthhub.HealthHubApp
import io.github.jyunlion.healthhub.core.journal.EntryKind
import io.github.jyunlion.healthhub.core.reminder.isReminderDue
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as HealthHubApp
        app.eveningReminder.schedule()
        if (intent.action != REMIND) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                remindIfNeeded(app)
            } catch (_: SQLiteException) {
                return@launch
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun remindIfNeeded(app: HealthHubApp) {
        val time = app.eveningReminder.time.value ?: return
        val now = ZonedDateTime.now()
        if (!isReminderDue(now, time)) return
        val today = app.journalRepository.entriesOn(now.toLocalDate()).first()
        if (today.none { it.detail.kind == EntryKind.MEAL }) showReminder(app)
    }

    companion object {
        const val REMIND = "io.github.jyunlion.healthhub.REMIND"
    }
}
