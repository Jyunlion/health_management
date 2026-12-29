package io.github.jyunlion.healthhub.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import androidx.core.content.getSystemService
import io.github.jyunlion.healthhub.core.reminder.nextReminder
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class EveningReminder(private val context: Context, private val now: () -> ZonedDateTime = ZonedDateTime::now) {
    private val stored = context.getSharedPreferences("reminder", Context.MODE_PRIVATE)

    private val _time = MutableStateFlow((stored.all[MINUTE] as? Int)?.let { LocalTime.MIN.plusMinutes(it.toLong()) })
    val time: StateFlow<LocalTime?> = _time.asStateFlow()

    fun setTime(time: LocalTime?) {
        _time.value = time
        stored.edit(commit = true) {
            if (time == null) remove(MINUTE) else putInt(MINUTE, time.hour * MINUTES_PER_HOUR + time.minute)
        }
        schedule()
    }

    fun schedule() {
        val alarms = context.getSystemService<AlarmManager>() ?: return
        val time = _time.value
        if (time == null) {
            alarms.cancel(alarm())
        } else {
            val at = nextReminder(now(), time).toInstant().toEpochMilli()
            alarms.setWindow(AlarmManager.RTC_WAKEUP, at, WINDOW_MILLIS, alarm())
        }
    }

    private fun alarm(): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.REMIND),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        val DEFAULT_TIME: LocalTime = LocalTime.of(21, 0)
        private const val MINUTE = "minute"
        private const val MINUTES_PER_HOUR = 60
        private const val WINDOW_MILLIS = 10 * 60 * 1000L
    }
}
