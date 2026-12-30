package io.github.jyunlion.healthhub.settings

import android.app.AlarmManager
import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jyunlion.healthhub.backup.BackupArchive
import io.github.jyunlion.healthhub.backup.BackupFiles
import io.github.jyunlion.healthhub.backup.BackupStep
import io.github.jyunlion.healthhub.backup.BackupStore
import io.github.jyunlion.healthhub.backup.BackupViewModel
import io.github.jyunlion.healthhub.backup.ExportLog
import io.github.jyunlion.healthhub.backup.FakeBackupDocuments
import io.github.jyunlion.healthhub.backup.RestartNotice
import io.github.jyunlion.healthhub.estimate.estimatesWith
import io.github.jyunlion.healthhub.garmin.FakeApiKeyStore
import io.github.jyunlion.healthhub.garmin.FakeGarmin
import io.github.jyunlion.healthhub.garmin.GarminClient
import io.github.jyunlion.healthhub.garmin.GarminSync
import io.github.jyunlion.healthhub.garmin.GarminViewModel
import io.github.jyunlion.healthhub.garmin.KeyExpiry
import io.github.jyunlion.healthhub.healthconnect.Availability
import io.github.jyunlion.healthhub.healthconnect.FakeHealthConnectLink
import io.github.jyunlion.healthhub.healthconnect.FakeHealthConnectReader
import io.github.jyunlion.healthhub.healthconnect.HealthConnectPermissions
import io.github.jyunlion.healthhub.healthconnect.HealthConnectSync
import io.github.jyunlion.healthhub.healthconnect.HealthConnectViewModel
import io.github.jyunlion.healthhub.journal.HomeDisplay
import io.github.jyunlion.healthhub.journal.HomeNumbers
import io.github.jyunlion.healthhub.lock.AppLock
import io.github.jyunlion.healthhub.lock.FakeAuthenticator
import io.github.jyunlion.healthhub.lock.FakeLockSetting
import io.github.jyunlion.healthhub.product.productSettings
import io.github.jyunlion.healthhub.reminder.EveningReminder
import io.github.jyunlion.healthhub.remote.HttpAnswer
import io.github.jyunlion.healthhub.synced.FakeSyncedRepository
import io.github.jyunlion.healthhub.ui.HealthHubTheme
import java.time.Instant
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class SettingsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val garmin = FakeGarmin()
    private val keys = FakeApiKeyStore()
    private val claudeKeys = FakeApiKeyStore()
    private val authenticator = FakeAuthenticator()
    private val lock = AppLock(FakeLockSetting()) { 0 }
    private val documents = FakeBackupDocuments()
    private lateinit var home: HomeDisplay
    private lateinit var exports: ExportLog
    private lateinit var reminder: EveningReminder
    private lateinit var backup: BackupViewModel
    private var forgotten = 0
    private val reader = FakeHealthConnectReader()
    private val link = FakeHealthConnectLink()
    private val repository = FakeSyncedRepository()

    private fun launch() {
        val sync = GarminSync(GarminClient(garmin, Dispatchers.Unconfined), keys, repository, KeyExpiry(ApplicationProvider.getApplicationContext()))
        val model = GarminViewModel(sync, repository)
        model.syncIfStale()
        val healthConnect = HealthConnectViewModel(HealthConnectSync(reader, link, repository), repository)
        healthConnect.syncIfStale()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = BackupStore(BackupFiles(context), emptyList(), 1, BackupArchive(1_000), { Instant.EPOCH }, Dispatchers.Unconfined)
        exports = ExportLog(context)
        backup = BackupViewModel(store, documents, exports) { forgotten++ }
        home = HomeDisplay(context)
        reminder = EveningReminder(context) { ZonedDateTime.parse("2026-03-10T20:00+08:00[Asia/Taipei]") }
        compose.setContent { HealthHubTheme { SettingsScreen(model, healthConnect, estimatesWith(keys = claudeKeys), productSettings(), home, reminder, lock, authenticator, backup, {}) } }
    }

    private fun tap(text: String) = compose.onNode(hasText(text) and hasClickAction()).performClick()

    private fun garminKey() = compose.onNode(hasText("Garmin 金鑰") and hasSetTextAction())

    @Test
    fun `connect after a mistyped key then disconnect`() {
        launch()
        garminKey().performScrollTo().performTextReplacement("bad")
        compose.onNode(hasText("連結") and hasClickAction()).performScrollTo().performClick()
        compose.onNodeWithText("Garmin 不接受這組金鑰，可能貼錯或已過期，請重新建立").performScrollTo().assertIsDisplayed()

        garminKey().performScrollTo().performTextReplacement(" good ")
        compose.onNode(hasText("90 天") and hasClickAction()).performScrollTo().performClick()
        compose.onNode(hasText("連結") and hasClickAction()).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals("good", keys.stored)
        compose.onNodeWithText("金鑰大約在", substring = true).performScrollTo().assertIsDisplayed()
        assertEquals(5, repository.batches.size)
        compose.onNodeWithText("立即同步").performScrollTo().assertIsDisplayed()

        compose.onNode(hasText("解除連結") and hasClickAction()).performScrollTo().performClick()
        tap("一併刪除資料")
        compose.waitForIdle()
        assertNull(keys.stored)
        assertEquals(0, repository.states.value.size)
        garminKey().performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `one failing kind of data is explained next to it`() {
        keys.stored = "good"
        garmin.answers["weight-service"] = { HttpAnswer(403, "") }
        launch()
        compose.onNodeWithText("這組金鑰沒有讀取這項資料的權限", substring = true).performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText("沒有資料", substring = true).fetchSemanticsNodes().let { assertEquals(5, it.size) }
    }

    @Test
    fun `an expired key asks for a new one`() {
        keys.stored = "old"
        launch()
        compose.onNodeWithText("Garmin 不接受這組金鑰，可能貼錯或已過期，請重新建立").assertIsDisplayed()
        garminKey().performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `partly allowed Health Connect explains what is missing`() {
        link.connected = true
        reader.granted = setOf(HealthConnectPermissions.steps)
        launch()
        compose.onNodeWithText("調整讀取權限").performScrollTo().assertIsDisplayed()
        assertEquals(3, compose.onAllNodesWithText("還沒允許讀取這項資料", substring = true).fetchSemanticsNodes().size)
    }

    @Test
    fun `a phone without Health Connect is told what to do`() {
        reader.availability = Availability.NEEDS_UPDATE
        launch()
        compose.onNodeWithText("到 Play 商店更新").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `the lock changes only after the owner is verified`() {
        launch()
        val setting = compose.onNode(hasText("開啟 APP 時需要解鎖", substring = true) and hasClickAction())
        setting.performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(false, lock.enabled.value)
        authenticator.succeed()
        compose.waitForIdle()
        assertEquals(true, lock.enabled.value)
        assertEquals(false, lock.locked.value)
        setting.performClick()
        assertEquals(true, lock.enabled.value)
        authenticator.succeed()
        assertEquals(false, lock.enabled.value)
    }

    @Test
    fun `without a screen lock the setting explains what is needed`() {
        authenticator.available = false
        launch()
        compose.onNodeWithText("要先在手機設定螢幕鎖，才能使用這項功能。").performScrollTo().assertIsDisplayed()
    }

    private fun type(label: String, text: String) =
        compose.onNode(hasText(label) and hasSetTextAction()).performTextReplacement(text)

    @Test
    fun `export needs the same long password twice and restore checks it`() {
        launch()
        compose.onNodeWithText("匯出備份檔").performScrollTo().performClick()
        type("密碼", "short")
        type("再輸入一次", "short")
        compose.onNodeWithText("選擇存放位置").assertIsNotEnabled()
        type("密碼", "long enough")
        compose.onNodeWithText("兩次輸入的密碼不一樣").assertIsDisplayed()
        type("再輸入一次", "long enough")
        tap("選擇存放位置")
        compose.waitForIdle()
        assertEquals(BackupStep.ChoosingPlace(requested = false), backup.step.value)
        val document = Uri.parse("content://synthetic/backup")
        backup.exportTo(document)
        compose.waitForIdle()
        compose.onNodeWithText("上次匯出：", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("備份檔已經存好").performScrollTo().assertIsDisplayed()

        backup.restoreFrom(document)
        type("密碼", "wrong password")
        tap("檢查備份檔")
        compose.waitForIdle()
        compose.onNodeWithText("密碼不對，或檔案已經損壞").assertIsDisplayed()
        type("密碼", "long enough")
        tap("檢查備份檔")
        compose.waitForIdle()
        compose.onNodeWithText("用備份取代目前資料？").assertIsDisplayed()
        tap("取消")
        assertEquals(BackupStep.Idle, backup.step.value)
    }

    @Test
    fun `deleting everything needs an explicit confirmation`() {
        launch()
        compose.onNodeWithText("刪除全部資料").performScrollTo().performClick()
        compose.waitForIdle()
        val confirm = compose.onAllNodesWithText("刪除全部資料")[1]
        confirm.assertIsNotEnabled()
        tap("我了解刪除後無法復原")
        confirm.performClick()
        compose.waitForIdle()
        assertEquals(1, forgotten)
        assertEquals(BackupStep.Restarting(RestartNotice.DELETED), backup.step.value)
    }

    @Test
    fun `home numbers can be hidden one by one and the choice is kept`() {
        launch()
        compose.onNodeWithText("顯示體重").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(HomeNumbers(weight = false, energy = true), HomeDisplay(ApplicationProvider.getApplicationContext()).numbers.value)
        home.reset()
        assertEquals(HomeNumbers(), HomeDisplay(ApplicationProvider.getApplicationContext()).numbers.value)
    }

    @Test
    fun `an own reference is kept, checked and can be removed`() {
        launch()
        fun stored() = HomeDisplay(ApplicationProvider.getApplicationContext()).numbers.value.reference
        fun type(text: String) = compose.onNode(hasText("每日參考熱量", substring = true) and hasSetTextAction()).performScrollTo().performTextReplacement(text)
        fun save() = compose.onNodeWithText("套用參考熱量").performScrollTo().performClick()
        type("900")
        save()
        compose.onNodeWithText("請輸入 1200 到 6000", substring = true).assertExists()
        assertNull(stored())
        type("2000")
        save()
        compose.waitForIdle()
        assertEquals(2_000, stored())
        type("")
        save()
        compose.waitForIdle()
        assertNull(stored())
    }

    @Test
    fun `estimating starts only with a working key and stopping deletes it`() {
        launch()
        fun press(text: String) {
            compose.onNode(hasText(text) and hasClickAction()).performScrollTo().performClick()
            compose.waitForIdle()
        }
        press("設定 AI 估算")
        compose.onNodeWithText("只有你按下估算時", substring = true).assertExists()
        type("Claude API 金鑰", "bad")
        press("開始使用")
        compose.onNodeWithText("Claude 不接受這組金鑰，請到設定重新輸入").assertExists()
        assertNull(claudeKeys.stored)
        type("Claude API 金鑰", " good ")
        press("開始使用")
        assertEquals("good", claudeKeys.stored)
        press("停用並刪除金鑰")
        assertNull(claudeKeys.stored)
        compose.onNodeWithText("設定 AI 估算").assertExists()
    }

    @Test
    fun `the evening reminder is off until switched on and leaves no alarm when off again`() {
        val alarms = shadowOf(ApplicationProvider.getApplicationContext<Context>().getSystemService(AlarmManager::class.java))
        launch()
        compose.onNodeWithText("時間：", substring = true).assertDoesNotExist()
        assertEquals(0, alarms.scheduledAlarms.size)
        compose.onNodeWithText("晚上提醒補記").performScrollTo().performClick()
        compose.onNodeWithText("時間：21:00").performScrollTo().assertIsDisplayed()
        assertEquals(Instant.parse("2026-03-10T13:00:00Z").toEpochMilli(), alarms.scheduledAlarms.single().triggerAtMs)
        assertEquals(10 * 60 * 1000L, alarms.scheduledAlarms.single().windowLengthMs)
        compose.onNodeWithText("晚上提醒補記").performScrollTo().performClick()
        assertEquals(0, alarms.scheduledAlarms.size)
        assertEquals(null, reminder.time.value)
    }
}
