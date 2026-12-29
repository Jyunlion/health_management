package io.github.jyunlion.healthhub.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jyunlion.healthhub.garmin.FakeApiKeyStore
import io.github.jyunlion.healthhub.garmin.FakeGarmin
import io.github.jyunlion.healthhub.garmin.GarminClient
import io.github.jyunlion.healthhub.garmin.GarminSync
import io.github.jyunlion.healthhub.garmin.GarminViewModel
import io.github.jyunlion.healthhub.garmin.HttpAnswer
import io.github.jyunlion.healthhub.healthconnect.Availability
import io.github.jyunlion.healthhub.healthconnect.FakeHealthConnectLink
import io.github.jyunlion.healthhub.healthconnect.FakeHealthConnectReader
import io.github.jyunlion.healthhub.healthconnect.HealthConnectPermissions
import io.github.jyunlion.healthhub.healthconnect.HealthConnectSync
import io.github.jyunlion.healthhub.healthconnect.HealthConnectViewModel
import io.github.jyunlion.healthhub.lock.AppLock
import io.github.jyunlion.healthhub.lock.FakeAuthenticator
import io.github.jyunlion.healthhub.lock.FakeLockSetting
import io.github.jyunlion.healthhub.synced.FakeSyncedRepository
import io.github.jyunlion.healthhub.ui.HealthHubTheme
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class SettingsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val garmin = FakeGarmin()
    private val keys = FakeApiKeyStore()
    private val authenticator = FakeAuthenticator()
    private val lock = AppLock(FakeLockSetting()) { 0 }
    private val reader = FakeHealthConnectReader()
    private val link = FakeHealthConnectLink()
    private val repository = FakeSyncedRepository()

    private fun launch() {
        val sync = GarminSync(GarminClient(garmin, Dispatchers.Unconfined), keys, repository)
        val model = GarminViewModel(sync, repository)
        model.syncIfStale()
        val healthConnect = HealthConnectViewModel(HealthConnectSync(reader, link, repository), repository)
        healthConnect.syncIfStale()
        compose.setContent { HealthHubTheme { SettingsScreen(model, healthConnect, lock, authenticator) } }
    }

    private fun tap(text: String) = compose.onNode(hasText(text) and hasClickAction()).performClick()

    @Test
    fun `connect after a mistyped key then disconnect`() {
        launch()
        compose.onNode(hasSetTextAction()).performTextReplacement("bad")
        tap("連結")
        compose.onNodeWithText("Garmin 不接受這組金鑰，可能貼錯或已過期，請重新建立").assertIsDisplayed()

        compose.onNode(hasSetTextAction()).performTextReplacement(" good ")
        tap("連結")
        compose.waitForIdle()
        assertEquals("good", keys.stored)
        assertEquals(4, repository.batches.size)
        compose.onNodeWithText("立即同步").assertIsDisplayed()

        tap("解除連結")
        tap("一併刪除資料")
        compose.waitForIdle()
        assertNull(keys.stored)
        assertEquals(0, repository.states.value.size)
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
    }

    @Test
    fun `one failing kind of data is explained next to it`() {
        keys.stored = "good"
        garmin.answers["weight-service"] = { HttpAnswer(403, "") }
        launch()
        compose.onNodeWithText("這組金鑰沒有讀取這項資料的權限", substring = true).assertIsDisplayed()
        compose.onAllNodesWithText("沒有資料", substring = true).fetchSemanticsNodes().let { assertEquals(4, it.size) }
    }

    @Test
    fun `an expired key asks for a new one`() {
        keys.stored = "old"
        launch()
        compose.onNodeWithText("Garmin 不接受這組金鑰，可能貼錯或已過期，請重新建立").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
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
}
