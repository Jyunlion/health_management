package io.github.jyunlion.healthhub.journal

import android.net.Uri
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jyunlion.healthhub.core.journal.Energy
import io.github.jyunlion.healthhub.core.journal.EnergyBasis
import io.github.jyunlion.healthhub.core.journal.EntryDetail
import io.github.jyunlion.healthhub.core.journal.EntryKind
import io.github.jyunlion.healthhub.core.journal.EntryRules
import io.github.jyunlion.healthhub.core.journal.MealSlot
import io.github.jyunlion.healthhub.core.journal.Nutrients
import io.github.jyunlion.healthhub.core.synced.Source
import io.github.jyunlion.healthhub.core.synced.Sourced
import io.github.jyunlion.healthhub.estimate.EstimateError
import io.github.jyunlion.healthhub.estimate.EstimateResult
import io.github.jyunlion.healthhub.estimate.FakeEstimator
import io.github.jyunlion.healthhub.estimate.estimatesWith
import io.github.jyunlion.healthhub.estimate.sampleEstimate
import io.github.jyunlion.healthhub.garmin.FakeApiKeyStore
import io.github.jyunlion.healthhub.synced.Dataset
import io.github.jyunlion.healthhub.synced.DatasetStatus
import io.github.jyunlion.healthhub.synced.FakeSyncedRepository
import io.github.jyunlion.healthhub.synced.SyncError
import io.github.jyunlion.healthhub.synced.sampleDay
import io.github.jyunlion.healthhub.trend.TrendViewModel
import io.github.jyunlion.healthhub.ui.HealthHubTheme
import io.github.jyunlion.healthhub.weight.FakeWeightRepository
import io.github.jyunlion.healthhub.weight.WeightViewModel
import io.github.jyunlion.healthhub.weight.weightAt
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class JournalAppTest {
    @get:Rule
    val compose = createComposeRule()

    private val repository = FakeJournalRepository()
    private val synced = FakeSyncedRepository()
    private val weights = FakeWeightRepository()
    private val now = Instant.parse("2026-03-10T04:00:00Z")

    private val home by lazy { HomeDisplay(ApplicationProvider.getApplicationContext()) }
    private val estimator = FakeEstimator()
    private var estimates = estimatesWith()

    private fun launch() {
        val model = JournalViewModel(repository, synced, weights, { now }, { ZoneId.of("Asia/Taipei") })
        val weightModel = WeightViewModel(weights, { now }, { ZoneId.of("Asia/Taipei") })
        val trends = TrendViewModel(repository, synced, weights, { LocalDate.of(2026, 3, 10) }, Dispatchers.Unconfined)
        compose.setContent { HealthHubTheme { JournalApp(model, weightModel, trends, home, estimates, {}, {}) {} } }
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

        compose.onNode(hasText("便當") and hasText("午餐、約 700 大卡")).assertIsDisplayed()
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

    @Test
    fun `synced data shows on home and in history with its source`() {
        val today = LocalDate.of(2026, 3, 10)
        val yesterday = sampleDay(today.minusDays(1))
        synced.days.value = mapOf(
            today to sampleDay(today).copy(weight = null, workouts = emptyList()),
            yesterday.date to yesterday,
        )
        synced.states.value = mapOf(
            Dataset.SLEEP to DatasetStatus(now, now, today, null, today),
            Dataset.WEIGHT to DatasetStatus(now, null, null, SyncError.SERVER, null),
        )
        launch()
        compose.onNodeWithText("7 小時 12 分").assertIsDisplayed()
        compose.onNodeWithText("8,123 步").assertIsDisplayed()
        compose.onNode(hasText("60.5 公斤") and hasText("3 月 9 日（一）測量、Garmin Connect")).assertIsDisplayed()
        compose.onNodeWithText("沒有資料").assertIsDisplayed()
        compose.onNodeWithText("來源：Garmin", substring = true).assertIsDisplayed()
        compose.onNodeWithText("有資料沒更新成功", substring = true).assertIsDisplayed()

        tap("歷史")
        compose.onNodeWithText("跑步　5.2 公里　32 分").assertIsDisplayed()
    }

    @Test
    fun `home stays quiet when nothing was ever synced`() {
        launch()
        compose.onAllNodesWithText("沒有資料").assertCountEquals(0)
    }

    @Test
    fun `with two sources every value names its own`() {
        val today = LocalDate.of(2026, 3, 10)
        val status = mapOf(Dataset.SLEEP to DatasetStatus(now, now, today, null, today))
        synced.days.value = mapOf(today to sampleDay(today).copy(steps = Sourced(Source.HEALTH_CONNECT, 7_900)))
        synced.states.value = status
        synced.otherStates.value = status
        launch()
        compose.onNode(hasText("7,900 步") and hasText("Health Connect")).assertIsDisplayed()
        compose.onNodeWithText("來源：Garmin Connect", substring = true).assertIsDisplayed()
        compose.onNodeWithText("來源：Health Connect", substring = true).assertIsDisplayed()
    }

    @Test
    fun `record a weight, correct it in history, delete and restore it`() {
        launch()
        tap("記錄體重")
        compose.onNodeWithText("體重（公斤）").performTextInput("6")
        tap("儲存")
        compose.onNodeWithText("請輸入 20 到 400 之間的數字，例如 60.5").assertIsDisplayed()
        compose.onNodeWithText("體重（公斤）").performTextReplacement("60,5")
        tap("儲存")
        compose.waitForIdle()
        compose.onNode(hasText("60.5 公斤") and hasText("自己記錄")).assertIsDisplayed()

        tap("歷史")
        tap("60.5 公斤")
        compose.onNodeWithText("體重（公斤）").performTextReplacement("61")
        tap("儲存")
        compose.waitForIdle()
        tap("61.0 公斤")
        tap("刪除")
        compose.waitForIdle()
        assertEquals(0, weights.stored.value.size)
        tap("復原")
        compose.waitForIdle()
        assertEquals(61.0, weights.stored.value.values.single().kilograms, 0.0)
    }

    @Test
    fun `long term changes show averages, gaps and sources`() {
        val today = LocalDate.of(2026, 3, 10)
        synced.days.value = mapOf(
            today to sampleDay(today),
            today.minusDays(2) to sampleDay(today.minusDays(2)).copy(steps = Sourced(Source.HEALTH_CONNECT, 4_123)),
        )
        launch()
        tap("歷史")
        tap("看長期變化")
        compose.onNodeWithText("這段期間沒有資料").assertIsDisplayed()
        tap("睡眠")
        compose.onNodeWithText("平均 7 小時 12 分").assertIsDisplayed()
        tap("步數")
        compose.onNodeWithText("平均 6,123 步").assertIsDisplayed()
        compose.onNodeWithText("30 天中有 2 天有資料").assertIsDisplayed()
        compose.onNodeWithText("來源：Garmin Connect、Health Connect").assertIsDisplayed()
        compose.onNode(hasText("3 月 9 日（一）") and hasText("沒有資料")).performScrollTo().assertIsDisplayed()
        tap("嘴饞")
        compose.onNodeWithText("這段期間沒有資料").assertIsDisplayed()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithText("看長期變化").assertIsDisplayed()
    }

    @Test
    fun `a day with only other kinds counts as not recorded, not as zero times`() {
        val zone = ZoneId.of("Asia/Taipei")
        runBlocking {
            repository.save(EntryRules.quickEntry("today", EntryKind.DISCOMFORT, now, zone))
            repository.save(EntryRules.quickEntry("before", EntryKind.MEAL, now.minusSeconds(86_400), zone))
        }
        launch()
        tap("歷史")
        tap("看長期變化")
        tap("不舒服")
        compose.onNodeWithText("30 天中有 1 天有記錄", substring = true).assertIsDisplayed()
        compose.onNode(hasText("3 月 9 日（一）") and hasText("沒有資料")).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("0 次", substring = true).assertDoesNotExist()
    }

    @Test
    fun `history can be narrowed to one kind and back`() {
        launch()
        tap("嘴饞")
        tap("肚子餓")
        compose.waitForIdle()
        tap("歷史")
        compose.onNode(hasText("嘴饞") and isSelectable()).performClick()
        compose.waitForIdle()
        compose.onAllNodesWithText("嘴饞").assertCountEquals(2)
        compose.onAllNodesWithText("肚子餓").assertCountEquals(1)
        compose.onNode(hasText("不舒服") and isSelectable()).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("還沒有「不舒服」的紀錄").assertIsDisplayed()
        tap("全部")
        compose.waitForIdle()
        compose.onAllNodesWithText("肚子餓").assertCountEquals(2)
    }

    @Test
    fun `hidden numbers stay off home but remain in history`() {
        HomeDisplay(ApplicationProvider.getApplicationContext()).apply {
            showWeight(false)
            showEnergy(false)
        }
        runBlocking {
            weights.save(weightAt(now, 60.5))
            val meal = EntryRules.quickEntry("meal", EntryKind.MEAL, now, ZoneId.of("Asia/Taipei"))
            repository.save(meal.copy(detail = EntryDetail.Meal(MealSlot.LUNCH, "便當", Energy(700, EnergyBasis.ESTIMATE))))
        }
        launch()
        compose.onNode(hasText("便當") and hasText("午餐")).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("記錄體重").assertExists()
        compose.onNodeWithText("60.5", substring = true).assertDoesNotExist()
        compose.onNodeWithText("700", substring = true).assertDoesNotExist()
        tap("歷史")
        compose.onNodeWithText("午餐、約 700 大卡").assertIsDisplayed()
        compose.onNodeWithText("60.5 公斤", substring = true).assertIsDisplayed()
    }

    @Test
    fun `a meal eaten before is logged again with its numbers in one tap`() {
        val eaten = EntryDetail.Meal(
            MealSlot.DINNER,
            "便當",
            Energy(700, EnergyBasis.LABEL),
            Nutrients(protein = 30.0, carbs = 90.0),
        )
        runBlocking {
            repository.save(EntryRules.entryNow("old", eaten, now.minusSeconds(86_400), ZoneId.of("Asia/Taipei")))
        }
        launch()
        tap("便當")
        compose.waitForIdle()
        compose.onNodeWithText("記下了「便當」").assertIsDisplayed()
        val again = repository.stored.value.values.single { it.id != "old" }
        assertEquals(eaten.copy(slot = MealSlot.LUNCH), again.detail)
        compose.onNodeWithText("1 餐的營養素：蛋白質 30、碳水 90 克", substring = true).assertExists()
    }

    @Test
    fun `nutrients can be typed with decimals`() {
        launch()
        tap("吃了東西")
        tap("補充")
        tap("加上蛋白質、碳水、脂肪")
        compose.onNodeWithText("蛋白質").performScrollTo().performTextInput("12.5")
        compose.onNodeWithText("脂肪").performTextInput("2000")
        compose.onNode(hasText("儲存") and hasClickAction()).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("請輸入 0 到 1000 克之間的數字").assertExists()
        compose.onNodeWithText("脂肪").performTextReplacement("")
        compose.onNode(hasText("儲存") and hasClickAction()).performScrollTo().performClick()
        compose.waitForIdle()
        val meal = repository.stored.value.values.single().detail as EntryDetail.Meal
        assertEquals(Nutrients(protein = 12.5), meal.nutrients)
    }

    @Test
    fun `an estimate is saved only after it is confirmed`() {
        estimates = estimatesWith(estimator, FakeApiKeyStore("good"))
        launch()
        repeat(2) { estimator.results += EstimateResult.Estimated(sampleEstimate) }
        tap("找餐點")
        tap("用 AI 估算")
        compose.onNodeWithText("餐點與份量").performTextInput("一碗牛肉麵")
        tap("估算")
        compose.waitForIdle()
        assertEquals("一碗牛肉麵", estimator.inputs.single().text)
        compose.onNodeWithText("AI 估計：大約 500 到 800 大卡").assertIsDisplayed()
        compose.onNode(hasText("不儲存") and hasClickAction()).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(0, repository.stored.value.size)

        compose.runOnIdle { estimates.estimatePhoto(Uri.parse("content://photos/ok")) }
        compose.waitForIdle()
        compose.onNode(hasText("儲存") and hasClickAction()).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(
            EntryDetail.Meal(MealSlot.LUNCH, "牛肉麵", Energy(650, EnergyBasis.AI), sampleEstimate.nutrients),
            repository.stored.value.values.single().detail,
        )
        compose.onNodeWithText("記下了「牛肉麵」").assertIsDisplayed()
    }

    @Test
    fun `an estimate fills a meal that is being edited and typing over it makes it your own`() {
        estimates = estimatesWith(estimator, FakeApiKeyStore("good"))
        launch()
        estimator.results += EstimateResult.Failed(EstimateError.OFFLINE)
        estimator.results += EstimateResult.Estimated(sampleEstimate)
        tap("吃了東西")
        tap("補充")
        compose.onNodeWithText("吃了什麼").performTextInput("自己取的名字")
        compose.onNode(hasText("用 AI 估算") and hasClickAction()).performScrollTo().performClick()
        tap("估算")
        compose.waitForIdle()
        compose.onNodeWithText("連不上 Claude，請檢查網路後再試一次").assertIsDisplayed()
        tap("再試一次")
        compose.waitForIdle()
        compose.onNodeWithText("650").performScrollTo().performTextReplacement("700")
        compose.onNode(hasText("儲存") and hasClickAction()).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(
            EntryDetail.Meal(
                MealSlot.LUNCH,
                "自己取的名字",
                Energy(700, EnergyBasis.ESTIMATE),
                sampleEstimate.nutrients,
            ),
            repository.stored.value.values.single().detail,
        )
    }

    @Test
    fun `without a key nothing about estimating is on home`() {
        launch()
        compose.onNodeWithText("拍照估算").assertDoesNotExist()
        tap("吃了東西")
        tap("補充")
        compose.onNodeWithText("用 AI 估算").assertDoesNotExist()
    }

    @Test
    fun `a keyword brings back a saved meal with its numbers`() {
        val eaten = EntryDetail.Meal(MealSlot.LUNCH, "紅燒牛肉麵", Energy(650, EnergyBasis.AI), Nutrients(protein = 30.0))
        runBlocking {
            repository.save(EntryRules.entryNow("old", eaten, now.minusSeconds(86_400L * 200), ZoneId.of("Asia/Taipei")))
        }
        launch()
        tap("找餐點")
        compose.onNode(hasSetTextAction()).performTextInput("牛肉")
        compose.onNodeWithText("約 650 大卡、蛋白質 30 克").assertExists()
        tap("紅燒牛肉麵")
        compose.waitForIdle()
        assertEquals(eaten, repository.stored.value.values.single { it.id != "old" }.detail)
    }

    @Test
    fun `a meal can leave the library and come back`() {
        runBlocking {
            val eaten = EntryDetail.Meal(MealSlot.LUNCH, "便當", Energy(700, EnergyBasis.LABEL))
            repository.save(EntryRules.entryNow("old", eaten, now.minusSeconds(86_400), ZoneId.of("Asia/Taipei")))
        }
        launch()
        tap("找餐點")
        compose.onNodeWithContentDescription("從餐點庫移除「便當」").performClick()
        compose.waitForIdle()
        assertEquals(0, repository.meals.value.size)
        assertEquals(1, repository.stored.value.size)
        tap("復原")
        compose.waitForIdle()
        assertEquals(700, repository.meals.value.getValue("便當").energy?.kcal)
    }

    @Test
    fun `an unknown meal can be logged by name only`() {
        launch()
        tap("找餐點")
        compose.onNodeWithText("記過名稱的餐點會存在這裡", substring = true).assertExists()
        compose.onNode(hasSetTextAction()).performTextInput("壽司")
        tap("只記下「壽司」")
        compose.waitForIdle()
        assertEquals(EntryDetail.Meal(MealSlot.LUNCH, "壽司"), repository.stored.value.values.single().detail)
    }

    @Test
    fun `typing a name in the editor offers saved meals`() {
        runBlocking {
            val eaten = EntryDetail.Meal(MealSlot.DINNER, "紅燒牛肉麵", Energy(650, EnergyBasis.ESTIMATE))
            repository.save(EntryRules.entryNow("old", eaten, now.minusSeconds(86_400), ZoneId.of("Asia/Taipei")))
        }
        launch()
        tap("吃了東西")
        tap("補充")
        compose.onNodeWithText("吃了什麼").performTextInput("牛")
        compose.onAllNodes(hasText("紅燒牛肉麵") and hasClickAction()).onLast().performScrollTo().performClick()
        compose.onNode(hasText("儲存") and hasClickAction()).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("已儲存").assertIsDisplayed()
        assertEquals(
            EntryDetail.Meal(MealSlot.LUNCH, "紅燒牛肉麵", Energy(650, EnergyBasis.ESTIMATE)),
            repository.stored.value.values.single { it.id != "old" }.detail,
        )
    }

    @Test
    fun `half a portion is recorded without changing the saved meal`() {
        runBlocking {
            val eaten = EntryDetail.Meal(MealSlot.LUNCH, "便當", Energy(700, EnergyBasis.LABEL))
            repository.save(EntryRules.entryNow("old", eaten, now.minusSeconds(86_400), ZoneId.of("Asia/Taipei")))
        }
        launch()
        tap("便當")
        tap("補充")
        compose.onNode(hasText("半份") and hasClickAction()).performScrollTo().performClick()
        compose.onNode(hasText("儲存") and hasClickAction()).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("午餐、350 大卡、半份").assertExists()
        assertEquals(700, repository.meals.value.getValue("便當").energy?.kcal)
    }

    @Test
    fun `history can show only weights`() {
        val today = LocalDate.of(2026, 3, 10)
        synced.days.value = mapOf(today.minusDays(1) to sampleDay(today.minusDays(1)))
        runBlocking { weights.save(weightAt(now, 61.0)) }
        launch()
        tap("嘴饞")
        tap("歷史")
        compose.onNode(hasText("體重") and isSelectable()).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("61.0 公斤", substring = true).assertIsDisplayed()
        compose.onNodeWithText("60.5 公斤", substring = true).assertIsDisplayed()
        compose.onNodeWithText("睡眠").assertDoesNotExist()
        compose.onAllNodesWithText("嘴饞").assertCountEquals(1)
    }
}
