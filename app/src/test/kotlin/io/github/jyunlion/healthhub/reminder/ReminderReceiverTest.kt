package io.github.jyunlion.healthhub.reminder

import android.app.NotificationManager
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jyunlion.healthhub.HealthHubApp
import io.github.jyunlion.healthhub.core.journal.EntryKind
import io.github.jyunlion.healthhub.core.journal.EntryRules
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class ReminderReceiverTest {
    private val app = ApplicationProvider.getApplicationContext<HealthHubApp>()
    private val notifications = shadowOf(app.getSystemService(NotificationManager::class.java))

    private fun fire() {
        app.sendBroadcast(Intent(app, ReminderReceiver::class.java).setAction(ReminderReceiver.REMIND))
        shadowOf(Looper.getMainLooper()).idle()
        repeat(50) { if (notifications.size() == 0) Thread.sleep(20) }
    }

    private fun log(kind: EntryKind) = runBlocking {
        app.journalRepository.save(EntryRules.quickEntry(kind.name, kind, Instant.now(), ZoneId.systemDefault()))
    }

    @Test
    fun `reminds when no meal was logged today, without health details`() {
        log(EntryKind.DISCOMFORT)
        app.eveningReminder.setTime(LocalTime.MIN)
        fire()
        val shown = notifications.allNotifications.single()
        assertEquals("要補上今天的紀錄嗎？", shown.extras.getString("android.title"))
        assertEquals(null, shown.extras.getString("android.text"))
    }

    @Test
    fun `a reminder after midnight sees the meal of the evening before`() = runBlocking {
        val midnight = LocalDate.of(2026, 3, 10).atStartOfDay(ZoneId.systemDefault())
        app.eveningReminder.setTime(LocalTime.of(0, 30))
        val evening = midnight.minusMinutes(30).toInstant()
        app.journalRepository.save(EntryRules.quickEntry("late", EntryKind.MEAL, evening, midnight.zone))
        remindIfNeeded(app, midnight.plusMinutes(30))
        assertEquals(0, notifications.size())
        remindIfNeeded(app, midnight.plusDays(1).plusMinutes(30))
        assertEquals(1, notifications.size())
    }

    @Test
    fun `stays quiet after a meal was logged or when switched off`() {
        fire()
        assertEquals(0, notifications.size())
        log(EntryKind.MEAL)
        app.eveningReminder.setTime(LocalTime.MIN)
        fire()
        assertEquals(0, notifications.size())
    }
}
