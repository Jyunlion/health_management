package io.github.jyunlion.healthhub.journal

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jyunlion.healthhub.core.journal.EntryDetail
import io.github.jyunlion.healthhub.ui.HealthHubTheme
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class JournalAppTest {
    @get:Rule
    val compose = createComposeRule()

    private val repository = FakeJournalRepository()
    private val now = Instant.parse("2026-03-10T04:00:00Z")

    private fun launch() {
        val model = JournalViewModel(repository, { now }, { ZoneId.of("Asia/Taipei") })
        compose.setContent { HealthHubTheme { JournalApp(model) } }
    }

    private fun tap(text: String) = compose.onNode(hasText(text) and hasClickAction()).performClick()

    @Test
    fun `log a meal then add details then find it in history`() {
        launch()
        compose.onNodeWithText("今天還沒有紀錄").assertIsDisplayed()

        tap("吃了東西")
        compose.onNodeWithText("記下了「吃了東西」").assertIsDisplayed()

        tap("補充")
        compose.onNodeWithText("吃了什麼").performTextInput("便當")
        compose.onNodeWithText("熱量（大卡）").performTextInput("700")
        compose.onNode(hasText("儲存") and hasClickAction()).performScrollTo().performClick()
        compose.waitForIdle()

        compose.onNodeWithText("便當").assertIsDisplayed()
        assertEquals("便當", (repository.stored.value.values.single().detail as EntryDetail.Meal).name)

        tap("歷史")
        compose.onNodeWithText("便當").assertIsDisplayed()
        compose.onNodeWithText("午餐、約 700 大卡").assertIsDisplayed()
    }

    @Test
    fun `undo from the message removes the entry`() {
        launch()
        tap("嘴饞")
        tap("復原")
        compose.waitForIdle()
        assertEquals(0, repository.stored.value.size)
        compose.onNodeWithText("今天還沒有紀錄").assertIsDisplayed()
    }
}
