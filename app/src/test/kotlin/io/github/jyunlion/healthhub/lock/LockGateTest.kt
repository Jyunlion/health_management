package io.github.jyunlion.healthhub.lock

import android.content.Context
import android.view.WindowManager
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jyunlion.healthhub.MainActivity
import io.github.jyunlion.healthhub.estimate.estimatesWith
import io.github.jyunlion.healthhub.journal.FakeJournalRepository
import io.github.jyunlion.healthhub.journal.HomeDisplay
import io.github.jyunlion.healthhub.journal.JournalApp
import io.github.jyunlion.healthhub.journal.JournalViewModel
import io.github.jyunlion.healthhub.pattern.PatternViewModel
import io.github.jyunlion.healthhub.product.scansWith
import io.github.jyunlion.healthhub.review.ReviewViewModel
import io.github.jyunlion.healthhub.synced.FakeSyncedRepository
import io.github.jyunlion.healthhub.trend.TrendViewModel
import io.github.jyunlion.healthhub.ui.HealthHubTheme
import io.github.jyunlion.healthhub.weight.FakeWeightRepository
import io.github.jyunlion.healthhub.weight.WeightViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class LockGateTest {
    @get:Rule
    val compose = createComposeRule()

    private var elapsed = 0L
    private val authenticator = FakeAuthenticator()

    private fun launch(lock: AppLock) {
        val weights = FakeWeightRepository()
        val entries = FakeJournalRepository()
        val synced = FakeSyncedRepository()
        val journal = JournalViewModel(entries, synced, weights)
        val trends = TrendViewModel(entries, synced, weights)
        val reviews = ReviewViewModel(entries, synced, weights)
        val patterns = PatternViewModel(entries, synced)
        val weightModel = WeightViewModel(weights)
        compose.setContent {
            HealthHubTheme { LockGate(lock, authenticator) { JournalApp(journal, weightModel, trends, patterns, reviews, HomeDisplay(ApplicationProvider.getApplicationContext()), estimatesWith(), scansWith(), {}, {}, {}) {} } }
        }
    }

    @Test
    fun `asks once and shows nothing until unlocked`() {
        launch(AppLock(FakeLockSetting(enabled = true)) { elapsed })
        compose.onNodeWithText("健康紀錄已鎖定").assertIsDisplayed()
        compose.onAllNodesWithText("現在怎麼了？").assertCountEquals(0)
        assertEquals(1, authenticator.requests)
        authenticator.succeed()
        compose.onNodeWithText("現在怎麼了？").assertIsDisplayed()
    }

    @Test
    fun `an open editor is hidden while locked and keeps its draft`() {
        val lock = AppLock(FakeLockSetting(enabled = true)) { elapsed }
        lock.unlock()
        launch(lock)
        compose.onNodeWithText("記錄體重").performClick()
        compose.onNodeWithText("體重（公斤）").performTextReplacement("60")
        lock.left()
        elapsed += 61_000
        lock.returned()
        compose.waitForIdle()
        compose.onAllNodesWithText("體重（公斤）").assertCountEquals(0)
        authenticator.succeed()
        compose.waitForIdle()
        compose.onNodeWithText("60").assertIsDisplayed()
    }

    @Test
    fun `a phone whose screen lock was removed can still be entered`() {
        authenticator.available = false
        launch(AppLock(FakeLockSetting(enabled = true)) { elapsed })
        assertEquals(0, authenticator.requests)
        compose.onNodeWithText("直接進入").performClick()
        compose.onNodeWithText("現在怎麼了？").assertIsDisplayed()
    }

    @Test
    fun `the window is hidden from recents and screenshots while enabled`() {
        StoredLockSetting(ApplicationProvider.getApplicationContext<Context>()).enabled = true
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val flags = activity.window.attributes.flags
                assertNotEquals(0, flags and WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }
}
