package io.github.jyunlion.healthhub.journal

import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jyunlion.healthhub.HealthHubApp
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.journal.EntryKind
import io.github.jyunlion.healthhub.synced.FakeSyncedRepository
import io.github.jyunlion.healthhub.ui.HealthHubTheme
import io.github.jyunlion.healthhub.weight.FakeWeightRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.xmlpull.v1.XmlPullParser

@RunWith(AndroidJUnit4::class)
class QuickLogTest {
    @get:Rule
    val compose = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<HealthHubApp>()

    @Test
    fun `the confirmation offers undo and closes afterwards`() {
        val repository = FakeJournalRepository()
        val model = JournalViewModel(repository, FakeSyncedRepository(), FakeWeightRepository())
        var closed = 0
        model.log(EntryKind.CRAVING)
        compose.setContent { HealthHubTheme { QuickLogScreen(model) { closed++ } } }
        compose.onNodeWithText("記下了「嘴饞」").assertIsDisplayed()
        compose.onNodeWithText("補充").assertDoesNotExist()
        assertEquals(1, repository.stored.value.size)
        assertEquals(0, closed)
        compose.onNodeWithText("復原").performClick()
        compose.waitForIdle()
        assertEquals(0, repository.stored.value.size)
        assertEquals(1, closed)
    }

    @Test
    fun `every shortcut opens the quick log with its own kind`() {
        val attributes = mutableListOf<Pair<String, String>>()
        app.resources.getXml(R.xml.shortcuts).use { xml ->
            while (xml.next() != XmlPullParser.END_DOCUMENT) {
                if (xml.eventType != XmlPullParser.START_TAG) continue
                repeat(xml.attributeCount) { attributes += xml.getAttributeName(it) to xml.getAttributeValue(it) }
            }
        }
        fun values(name: String) = attributes.filter { it.first == name }.map { it.second }
        assertEquals(EntryKind.entries.map(EntryKind::name), values("value"))
        assertEquals(QuickLogActivity.KIND, values("name").distinct().single())
        assertEquals(QuickLogActivity::class.java.name, values("targetClass").distinct().single())
        assertEquals(app.packageName, values("targetPackage").distinct().single())
    }

    @Test
    fun `recreating the activity does not log twice`() {
        val intent = Intent(app, QuickLogActivity::class.java).putExtra(QuickLogActivity.KIND, "HUNGER")
        fun logged() = runBlocking {
            withTimeout(SAVE_TIMEOUT_MILLIS) { app.journalRepository.recentDays(1).first { it.isNotEmpty() } }
        }
        ActivityScenario.launch<QuickLogActivity>(intent).use {
            assertEquals(listOf(EntryKind.HUNGER), logged().map { entry -> entry.detail.kind })
            it.recreate()
            assertEquals(1, logged().size)
        }
    }

    private companion object {
        const val SAVE_TIMEOUT_MILLIS = 10_000L
    }
}
