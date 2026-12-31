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
    fun `stays quiet after a meal was logged or when switched off`() {
        fire()
        assertEquals(0, notifications.size())
        log(EntryKind.MEAL)
        app.eveningReminder.setTime(LocalTime.MIN)
        fire()
        assertEquals(0, notifications.size())
    }
}
