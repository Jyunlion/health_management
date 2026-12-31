package io.github.jyunlion.healthhub.journal

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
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
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jyunlion.healthhub.core.food.Food
import io.github.jyunlion.healthhub.core.food.parseFoods
import io.github.jyunlion.healthhub.core.journal.Energy
import io.github.jyunlion.healthhub.core.journal.EnergyBasis
import io.github.jyunlion.healthhub.core.journal.Entry
import io.github.jyunlion.healthhub.core.journal.EntryDetail
import io.github.jyunlion.healthhub.core.journal.EntryKind
import io.github.jyunlion.healthhub.core.journal.EntryRules
import io.github.jyunlion.healthhub.core.journal.MealSlot
import io.github.jyunlion.healthhub.core.journal.Nutrients
import io.github.jyunlion.healthhub.core.journal.Symptom
import io.github.jyunlion.healthhub.core.product.NutritionFacts
import io.github.jyunlion.healthhub.core.product.PackageLabel
import io.github.jyunlion.healthhub.core.product.ProductOrigin
import io.github.jyunlion.healthhub.core.product.ScannedProduct
import io.github.jyunlion.healthhub.core.synced.EnergyBurned
import io.github.jyunlion.healthhub.core.synced.EnergyGoal
import io.github.jyunlion.healthhub.core.synced.Source
import io.github.jyunlion.healthhub.core.synced.Sourced
import io.github.jyunlion.healthhub.core.synced.SyncedDay
import io.github.jyunlion.healthhub.estimate.EstimateError
import io.github.jyunlion.healthhub.estimate.EstimateResult
import io.github.jyunlion.healthhub.estimate.EstimateStep
import io.github.jyunlion.healthhub.estimate.FakeEstimator
import io.github.jyunlion.healthhub.estimate.estimatesWith
import io.github.jyunlion.healthhub.estimate.sampleEstimate
import io.github.jyunlion.healthhub.garmin.FakeApiKeyStore
import io.github.jyunlion.healthhub.pattern.PatternViewModel
import io.github.jyunlion.healthhub.product.FakeLookup
import io.github.jyunlion.healthhub.product.LookupResult
import io.github.jyunlion.healthhub.product.productSettings
import io.github.jyunlion.healthhub.product.scansWith
import io.github.jyunlion.healthhub.review.ReviewViewModel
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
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

    private val lookup = FakeLookup()
    private val products by lazy { productSettings() }
    private val scans by lazy { scansWith(repository, lookup, products) }
    private var barcode = "4006381333931"
    private var foods = emptyList<Food>()
    private val garminKeyEnds = MutableStateFlow<LocalDate?>(null)
    private var labelPhotos = 0

    private lateinit var journal: JournalViewModel

    private val rice = "白飯\t\t183\t3.1\t0.3\t41\t\tcooked\t碗:200\t0"

    private fun launch() {
        val model = JournalViewModel(repository, synced, weights, { now }, { ZoneId.of("Asia/Taipei") }, foodTable = { foods }, garminKeyEnds = garminKeyEnds)
        journal = model
        val weightModel = WeightViewModel(weights, { now }, { ZoneId.of("Asia/Taipei") })
        val trends = TrendViewModel(repository, synced, weights, { LocalDate.of(2026, 3, 10) }, Dispatchers.Unconfined)
        val patterns = PatternViewModel(repository, synced, { LocalDate.of(2026, 3, 10) }, Dispatchers.Unconfined)
        val reviews = ReviewViewModel(repository, synced, weights, { LocalDate.of(2026, 3, 10) }, Dispatchers.Unconfined)
        compose.setContent { HealthHubTheme { JournalApp(model, weightModel, trends, patterns, reviews, home, estimates, scans, { scans.scanned(barcode) }, { labelPhotos++ }, {}) {} } }
    }

    private fun scrollTo(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(matcher)
        return compose.onNode(matcher)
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
        compose.onNode(hasText("儲存") and hasClickAction()).performClick()
        compose.waitForIdle()

        scrollTo(hasText("便當") and hasText("午餐、約 700 大卡")).assertIsDisplayed()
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
        scrollTo(hasText("7 小時 12 分")).assertIsDisplayed()
        scrollTo(hasText("8,123 步")).assertIsDisplayed()
        scrollTo(hasText("60.5 公斤") and hasText("3 月 9 日（一）測量、Garmin Connect")).assertIsDisplayed()
        scrollTo(hasText("沒有資料")).assertIsDisplayed()
        scrollTo(hasText("來源：Garmin", substring = true)).assertIsDisplayed()
        compose.onNodeWithText("Garmin 金鑰大約在", substring = true).assertDoesNotExist()
        garminKeyEnds.value = LocalDate.of(2026, 3, 13)
        compose.onNodeWithText("Garmin 金鑰大約在 3 月 13 日（五）到期，請到「設定」換新的").assertExists()
        scrollTo(hasText("有資料沒更新成功", substring = true)).assertIsDisplayed()

        tap("歷史")
        scrollTo(hasText("跑步　5.2 公里　32 分")).assertIsDisplayed()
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
        scrollTo(hasText("7,900 步") and hasText("Health Connect")).assertIsDisplayed()
        scrollTo(hasText("來源：Garmin Connect", substring = true)).assertIsDisplayed()
        scrollTo(hasText("來源：Health Connect", substring = true)).assertIsDisplayed()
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
        tap("60.5 公斤、自己記錄")
        compose.onNodeWithText("體重（公斤）").performTextReplacement("61")
        tap("儲存")
        compose.waitForIdle()
        tap("61.0 公斤、自己記錄")
        tap("刪除")
        compose.waitForIdle()
        assertEquals(0, weights.stored.value.size)
        tap("復原")
        compose.waitForIdle()
        assertEquals(61.0, weights.stored.value.values.single().kilograms, 0.0)
    }

    @Test
    fun `calories come first on home and say when there is nothing yet`() {
        launch()
        fun top(text: String) = compose.onNode(hasText(text)).fetchSemanticsNode().boundsInRoot.top
        compose.onNode(hasText("已記錄熱量") and hasText("沒有記錄")).assertIsDisplayed()
        compose.onNode(hasText("參考熱量") and hasText("還沒有") and hasText("連結 Garmin 或到設定填寫")).assertIsDisplayed()
        assertTrue(top("已記錄熱量") < top("吃了東西"))
        compose.onNodeWithText("不舒服").assertIsDisplayed()
        compose.runOnIdle { home.showEnergy(false) }
        compose.onNodeWithText("已記錄熱量").assertDoesNotExist()
        compose.onNodeWithText("現在怎麼了？").assertIsDisplayed()
    }

    @Test
    fun `weight on home is a seven day average beside the latest measurement`() {
        runBlocking {
            listOf(0L to 60.0, 1L to 60.4, 2L to 60.5, 7L to 61.0, 8L to 61.0, 9L to 61.3).forEach { (days, kilograms) ->
                weights.save(weightAt(now.minusSeconds(days * 86_400), kilograms))
            }
        }
        launch()
        compose.onNode(
            hasText("體重（近 7 天平均）") and hasText("60.3 公斤") and
                hasText("3 天有測量、再前 7 天平均 61.1 公斤、相差 -0.8 公斤\n最近一次 60.0 公斤、自己記錄"),
        ).assertExists()
    }

    @Test
    fun `long term changes show averages, gaps and sources`() {
        val today = LocalDate.of(2026, 3, 10)
        synced.days.value = mapOf(
            today.minusDays(3) to sampleDay(today.minusDays(3)),
            today.minusDays(2) to sampleDay(today.minusDays(2)).copy(steps = Sourced(Source.HEALTH_CONNECT, 4_123)),
        )
        launch()
        tap("歷史")
        tap("長期變化")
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
        compose.onNodeWithText("長期變化").assertIsDisplayed()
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
        tap("長期變化")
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
    fun `an energy that cannot be saved leaves the total out and saving shows the wrong field`() {
        launch()
        tap("吃了東西")
        tap("補充")
        compose.onNodeWithText("熱量（大卡）").performScrollTo().performTextInput("700")
        compose.onNode(hasText("儲存後，今天合計 約 700 大卡")).assertIsDisplayed()
        compose.onNodeWithText("700").performTextReplacement("99999")
        compose.onNodeWithText("儲存後，今天合計", substring = true).assertDoesNotExist()
        compose.onNodeWithText("吃了什麼").performScrollTo().performTextInput("長".repeat(81))
        compose.onNodeWithText("備註").performScrollTo()
        tap("儲存")
        compose.waitForIdle()
        compose.onNodeWithText("最多 80 個字", substring = true).assertIsDisplayed()
    }

    @Test
    fun `history lists a weight among the entries by time`() {
        val zone = ZoneId.of("Asia/Taipei")
        runBlocking {
            repository.save(EntryRules.quickEntry("early", EntryKind.HUNGER, now.minusSeconds(7_200), zone))
            weights.save(weightAt(now.minusSeconds(3_600), 60.5))
            repository.save(EntryRules.quickEntry("late", EntryKind.CRAVING, now, zone))
        }
        launch()
        tap("歷史")
        fun top(text: String) = compose.onNode(hasText(text) and hasClickAction() and !isSelectable()).fetchSemanticsNode().boundsInRoot.top
        assertTrue(top("嘴饞") < top("60.5 公斤、自己記錄"))
        assertTrue(top("60.5 公斤、自己記錄") < top("肚子餓"))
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
        compose.onNodeWithText("記下了「便當」：700 大卡").assertIsDisplayed()
        val again = repository.stored.value.values.single { it.id != "old" }
        assertEquals(eaten.copy(slot = MealSlot.LUNCH), again.detail)
        compose.onNode(hasText("營養素（1 樣合計）") and hasText("蛋白質 30、碳水 90 克")).assertExists()
    }

    @Test
    fun `nutrients can be typed with decimals`() {
        launch()
        tap("吃了東西")
        tap("補充")
        tap("加上蛋白質、脂肪、碳水")
        compose.onNodeWithText("蛋白質").performScrollTo().performTextInput("12.5")
        compose.onNodeWithText("脂肪").performTextInput("2000")
        compose.onNode(hasText("儲存") and hasClickAction()).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("請輸入 0 到 1000 克之間的數字").assertExists()
        compose.onNodeWithText("脂肪").performTextReplacement("")
        compose.onNode(hasText("儲存") and hasClickAction()).performClick()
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
        compose.onNode(hasText("不儲存") and hasClickAction()).performClick()
        compose.waitForIdle()
        assertEquals(0, repository.stored.value.size)

        compose.runOnIdle { estimates.estimatePhoto(Uri.parse("content://photos/ok")) }
        compose.waitForIdle()
        compose.onNode(hasText("儲存") and hasClickAction()).performClick()
        compose.waitForIdle()
        assertEquals(
            EntryDetail.Meal(MealSlot.LUNCH, "牛肉麵", Energy(650, EnergyBasis.AI), sampleEstimate.nutrients),
            repository.stored.value.values.single().detail,
        )
        compose.onNodeWithText("記下了「牛肉麵」", substring = true).assertIsDisplayed()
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
        compose.onNode(hasText("儲存") and hasClickAction()).performClick()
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
        compose.onNodeWithText("約 650 大卡\n蛋白質 30 克").assertExists()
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
        compose.onNodeWithContentDescription("修改餐點庫的「便當」").performClick()
        compose.onNodeWithText("從餐點庫移除").performScrollTo().performClick()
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
        compose.onNode(hasText("儲存") and hasClickAction()).performClick()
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
        compose.onNode(hasText("儲存") and hasClickAction()).performClick()
        compose.waitForIdle()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("午餐、350 大卡、半份"))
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

    @Test
    fun `correcting a saved meal changes what is brought back, not past entries`() {
        runBlocking {
            listOf("便當" to 700, "牛肉麵" to 650).forEach { (name, kcal) ->
                val eaten = EntryDetail.Meal(MealSlot.LUNCH, name, Energy(kcal, EnergyBasis.ESTIMATE))
                repository.save(EntryRules.entryNow(name, eaten, now.minusSeconds(86_400), ZoneId.of("Asia/Taipei")))
            }
        }
        launch()
        tap("找餐點")
        compose.onNodeWithContentDescription("修改餐點庫的「便當」").performClick()
        compose.onNodeWithText("吃了什麼").performTextReplacement("牛肉麵")
        compose.onNode(hasText("儲存") and hasClickAction()).performClick()
        compose.onNodeWithText("餐點庫已經有同名的餐點").assertExists()
        compose.onNodeWithText("吃了什麼").performTextReplacement("雞腿便當")
        compose.onNodeWithText("熱量（大卡）").performTextReplacement("820")
        compose.onNode(hasText("儲存") and hasClickAction()).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("餐點庫已存好「雞腿便當」").assertIsDisplayed()
        assertEquals(setOf("雞腿便當", "牛肉麵"), repository.meals.value.keys)
        assertEquals(820, repository.meals.value.getValue("雞腿便當").energy?.kcal)
        assertEquals("便當", (repository.stored.value.getValue("便當").detail as EntryDetail.Meal).name)
    }

    @Test
    fun `a meal can be added to the library without logging it`() {
        launch()
        tap("找餐點")
        tap("新增到餐點庫")
        compose.onNode(hasText("儲存") and hasClickAction()).performClick()
        compose.onNodeWithText("請填餐點名稱").assertExists()
        compose.onNodeWithText("吃了什麼").performTextInput("豆漿")
        compose.onNodeWithText("熱量（大卡）").performTextInput("150")
        compose.onNode(hasText("儲存") and hasClickAction()).performClick()
        compose.waitForIdle()
        assertEquals(150, repository.meals.value.getValue("豆漿").energy?.kcal)
        assertEquals(0, repository.stored.value.size)
    }

    @Test
    fun `long term energy says how many meals have numbers`() {
        val zone = ZoneId.of("Asia/Taipei")
        val meals = listOf(
            EntryDetail.Meal(MealSlot.LUNCH, energy = Energy(700, EnergyBasis.ESTIMATE)),
            EntryDetail.Meal(MealSlot.DINNER, energy = Energy(500, EnergyBasis.LABEL), nutrients = Nutrients(protein = 20.0)),
            EntryDetail.Meal(MealSlot.SNACK),
        )
        runBlocking {
            meals.forEachIndexed { index, meal -> repository.save(EntryRules.entryNow("$index", meal, now.minusSeconds(86_400), zone)) }
        }
        launch()
        tap("歷史")
        tap("長期變化")
        tap("熱量")
        compose.onNodeWithText("平均每天 約 1,200 大卡").assertIsDisplayed()
        compose.onNodeWithText("記錄的 3 樣中有 2 樣填了數字", substring = true).assertIsDisplayed()
        compose.onNodeWithText("數字包含估計值", substring = true).assertIsDisplayed()
        tap("蛋白質")
        compose.onNodeWithText("平均每天 20 克").assertIsDisplayed()
        compose.onNodeWithText("數字包含估計值", substring = true).assertDoesNotExist()
    }

    @Test
    fun `an entry without a name of its own is read out once`() {
        launch()
        tap("嘴饞")
        tap("吃了東西")
        compose.waitForIdle()
        scrollTo(hasContentDescription("吃了東西")).assertExists()
        compose.onNodeWithContentDescription("嘴饞").assertDoesNotExist()
    }

    @Test
    fun `discomfort is put next to earlier meals and leads to the day`() {
        val zone = ZoneId.of("Asia/Taipei")
        val day = 86_400L
        runBlocking {
            (1..6).forEach { n ->
                val name = if (n <= 3) "奶茶" else "湯"
                val at = now.minusSeconds(n * day)
                repository.save(EntryRules.entryNow("meal$n", EntryDetail.Meal(MealSlot.LUNCH, name), at, zone))
                if (n <= 2) {
                    repository.save(EntryRules.entryNow("bad$n", EntryDetail.Discomfort(3), at.plusSeconds(7_200), zone))
                }
            }
        }
        launch()
        tap("歷史")
        tap("不舒服的前後")
        compose.onNodeWithText("最近一年", substring = true).assertDoesNotExist()
        runBlocking {
            repository.save(EntryRules.entryNow("old", EntryDetail.Discomfort(2), now.minusSeconds(200 * day), zone))
        }
        tap("一年")
        compose.waitForIdle()
        compose.onNodeWithText("最近一年記了 3 次").assertIsDisplayed()
        tap("3 個月")
        compose.waitForIdle()
        compose.onNodeWithText("最近 3 個月記了 2 次").assertIsDisplayed()
        compose.onNode(hasText("有吃") and hasText("3 天中有 2 天不舒服")).assertExists()
        tap("看隔天")
        compose.waitForIdle()
        compose.onNodeWithText("3 天中有 2 天不舒服").assertDoesNotExist()
        tap("看當天")
        compose.waitForIdle()
        compose.onNodeWithText("奶茶").assertExists()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("吃了 奶茶 12:00"))
        compose.onNode(hasText("3 月 9 日（一） 14:00") and hasClickAction()).performClick()
        compose.waitForIdle()
        compose.onNode(hasText("奶茶") and hasClickAction()).assertIsDisplayed()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNode(hasText("3 月 9 日（一） 14:00")).assertIsDisplayed()
    }

    @Test
    fun `hunger and cravings are listed with their usual times, meals and sleep before`() {
        val zone = ZoneId.of("Asia/Taipei")
        val today = LocalDate.of(2026, 3, 10)
        runBlocking {
            (1L..6).forEach { n ->
                val noon = now.minusSeconds(n * 86_400)
                repository.save(EntryRules.entryNow("meal$n", EntryDetail.Meal(MealSlot.LUNCH, "便當"), noon, zone))
                if (n <= 3) repository.save(EntryRules.entryNow("hungry$n", EntryDetail.Hunger(4), noon.plusSeconds(10_800), zone))
            }
        }
        synced.days.value = (1L..6).associate { today.minusDays(it) to sampleDay(today.minusDays(it)) }
        launch()
        tap("歷史")
        tap("肚子餓與嘴饞")
        compose.waitForIdle()
        compose.onNodeWithText("最近 3 個月記了 3 次").assertIsDisplayed()
        compose.onNode(hasText("下午（14–17 點）") and hasText("3 次")).assertIsDisplayed()
        compose.onNode(hasText("2 到 4 小時") and hasText("3 次")).assertIsDisplayed()
        compose.onNode(hasText("肚子餓") and hasText("平均睡 7 小時 12 分（3 晚）")).assertExists()
        scrollTo(hasText("3 月 9 日（一） 15:00") and hasText("吃了 便當 12:00") and hasText("前一晚睡 7 小時 12 分")).performClick()
        compose.waitForIdle()
        compose.onNode(hasText("便當") and hasClickAction()).assertIsDisplayed()
        compose.onNodeWithContentDescription("返回").performClick()
        scrollTo(hasText("嘴饞") and isSelectable()).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("最近 3 個月沒有嘴饞的紀錄").assertIsDisplayed()
    }

    @Test
    fun `an unfinished or partly filled day is marked in long term changes`() {
        val zone = ZoneId.of("Asia/Taipei")
        fun save(id: String, daysAgo: Long, kcal: Int?) = runBlocking {
            val meal = EntryDetail.Meal(MealSlot.LUNCH, energy = kcal?.let { Energy(it, EnergyBasis.LABEL) })
            repository.save(EntryRules.entryNow(id, meal, now.minusSeconds(daysAgo * 86_400), zone))
        }
        save("today", 0, 100)
        save("partly", 1, 400)
        save("unknown", 1, null)
        save("whole", 2, 1_000)
        launch()
        tap("歷史")
        tap("長期變化")
        tap("熱量")
        compose.onNodeWithText("平均每天 1,000 大卡").assertIsDisplayed()
        compose.onNodeWithText("只算每一樣都有填的 1 天。連沒填完的日子一起算是 700 大卡，會偏低").assertIsDisplayed()
        compose.onNode(hasText("今天還沒結束，不算進平均") and hasClickAction()).performScrollTo().assertExists()
        compose.onNode(hasText("1 樣沒填") and hasClickAction()).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("約 400 大卡", substring = true).assertDoesNotExist()
        compose.onNodeWithText("吃了 400 大卡、1 樣沒填熱量").assertIsDisplayed()
    }

    @Test
    fun `history can be searched by meal name`() {
        val zone = ZoneId.of("Asia/Taipei")
        runBlocking {
            listOf("紅燒牛肉麵", "便當", "").forEachIndexed { index, name ->
                val meal = EntryDetail.Meal(MealSlot.LUNCH, name)
                repository.save(EntryRules.entryNow("$index", meal, now.minusSeconds(index * 86_400L), zone))
            }
        }
        launch()
        tap("歷史")
        compose.onNodeWithText("餐點名稱", substring = true).assertDoesNotExist()
        compose.onNode(hasText("吃了東西") and isSelectable()).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("牛肉")
        compose.waitForIdle()
        compose.onNodeWithText("紅燒牛肉麵").assertIsDisplayed()
        compose.onNodeWithText("便當").assertDoesNotExist()
        compose.onNode(hasSetTextAction()).performTextReplacement("壽司")
        compose.waitForIdle()
        compose.onNodeWithText("沒有名稱符合「壽司」的紀錄").assertIsDisplayed()
        compose.onNode(hasText("全部") and isSelectable()).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("便當").assertIsDisplayed()
    }

    @Test
    fun `meals without energy can be found and filled in`() {
        val zone = ZoneId.of("Asia/Taipei")
        runBlocking {
            val known = EntryDetail.Meal(MealSlot.LUNCH, "便當", Energy(700, EnergyBasis.LABEL))
            repository.save(EntryRules.entryNow("known", known, now, zone))
            repository.save(EntryRules.entryNow("unknown", EntryDetail.Meal(MealSlot.DINNER), now.minusSeconds(86_400), zone))
        }
        launch()
        tap("歷史")
        compose.onNode(hasText("吃了東西") and isSelectable()).performClick()
        compose.waitForIdle()
        tap("只看沒填熱量")
        compose.waitForIdle()
        compose.onNodeWithText("便當").assertDoesNotExist()
        tap("晚餐")
        compose.onNodeWithText("熱量（大卡）").performTextInput("500")
        compose.onNode(hasText("儲存") and hasClickAction()).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("沒有符合的紀錄，或都已經填了熱量").assertIsDisplayed()
    }

    @Test
    fun `logged energy stands next to the reference, burned energy and the average without a verdict`() {
        val today = LocalDate.of(2026, 3, 10)
        val zone = ZoneId.of("Asia/Taipei")
        fun meal(name: String, kcal: Int?) = EntryDetail.Meal(MealSlot.LUNCH, name, kcal?.let { Energy(it, EnergyBasis.LABEL) })
        runBlocking {
            repository.save(EntryRules.entryNow("a", meal("便當", 2_600), now, zone))
            repository.save(EntryRules.entryNow("b", meal("湯", null), now, zone))
            repository.save(EntryRules.entryNow("c", meal("便當", 1_900), now.minusSeconds(86_400), zone))
        }
        fun burned(date: LocalDate, total: Int) = date to SyncedDay(date, burned = Sourced(Source.GARMIN, EnergyBurned(total, 300, 1_300)))
        synced.days.value = mapOf(burned(today, 1_600), burned(today.minusDays(1), 2_300), burned(today.minusDays(8), 9_000))
        synced.states.value = mapOf(Dataset.ACTIVITY to DatasetStatus(now, now, today, null, today))
        synced.goal.value = Sourced(Source.GARMIN, EnergyGoal(today, 2_000))
        launch()
        fun line(vararg texts: String) = compose.onNode(texts.map { hasText(it, substring = true) }.reduce { all, next -> all and next })
        line("已記錄熱量", "2,600 大卡", "1 樣沒填熱量，實際吃的可能更多").assertExists()
        line("參考熱量", "2,000 大卡", "Garmin Connect 的每日目標，不隨運動增減").assertExists()
        line("消耗熱量", "約 1,600 大卡", "活動 300、基礎代謝 1,300").assertExists()
        line("近 7 天平均", "記錄 1,900 大卡（1 天）", "消耗 約 2,300 大卡（1 天）").assertExists()
        listOf("超", "剩").forEach { compose.onAllNodesWithText(it, substring = true).assertCountEquals(0) }

        compose.runOnIdle { home.setReference(2_200) }
        line("參考熱量", "2,200 大卡", "自己填的").assertExists()
        compose.runOnIdle { home.showComparison(false) }
        compose.onNodeWithText("參考熱量").assertDoesNotExist()
        compose.onNodeWithText("消耗熱量").assertDoesNotExist()
        compose.onNodeWithText("近 7 天平均").assertDoesNotExist()
        line("已記錄熱量", "2,600 大卡").assertExists()
    }

    @Test
    fun `a week is compared with the week before and missing data is not zero`() {
        val zone = ZoneId.of("Asia/Taipei")
        runBlocking {
            val meal = EntryDetail.Meal(MealSlot.LUNCH, "便當", Energy(700, EnergyBasis.LABEL))
            repository.save(EntryRules.entryNow("this", meal, now.minusSeconds(86_400), zone))
            repository.save(EntryRules.entryNow("last", EntryDetail.Craving(), now.minusSeconds(7 * 86_400), zone))
        }
        launch()
        tap("歷史")
        tap("每週回顧")
        compose.waitForIdle()
        compose.onNodeWithText("3 月 2 日（一） 到 3 月 8 日（日）").assertIsDisplayed()
        compose.onNode(hasText("嘴饞") and hasText("1 次")).assertIsDisplayed()
        compose.onNodeWithText("這週還沒過完", substring = true).assertDoesNotExist()
        tap("看後一週")
        compose.waitForIdle()
        compose.onNodeWithText("3 月 9 日（一） 到 3 月 15 日（日）").assertIsDisplayed()
        compose.onNodeWithText("這週還沒過完", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("3 月 9 日（一），1 筆紀錄").assertExists()
        compose.onNodeWithContentDescription("3 月 10 日（二），沒有記錄").assertExists()
        compose.onNodeWithContentDescription("3 月 11 日（三），還沒到").assertExists()
        compose.onNode(hasText("嘴饞") and hasText("沒有記錄") and hasText("前一週：1 次")).assertIsDisplayed()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("平均每天，只算每一樣都有填的 1 天", substring = true))
        compose.onNode(hasText("熱量") and hasText("700 大卡") and hasText("平均每天，只算每一樣都有填的 1 天\n前一週：沒有資料")).assertIsDisplayed()
    }

    @Test
    fun `a week is also compared with usual weeks once there are enough`() {
        val zone = ZoneId.of("Asia/Taipei")
        fun cravings(weeksAgo: Long, count: Int) = runBlocking {
            repeat(count) { n ->
                repository.save(EntryRules.entryNow("$weeksAgo-$n", EntryDetail.Craving(), now.minusSeconds((weeksAgo * 7 - n) * 86_400), zone))
            }
        }
        (2L..4L).forEach { cravings(it, 1) }
        launch()
        tap("歷史")
        tap("每週回顧")
        compose.waitForIdle()
        compose.onNodeWithText("這週之前有 4 週以上的紀錄，才會和平常比較。").assertIsDisplayed()
        cravings(5, 3)
        compose.waitForIdle()
        compose.onNodeWithText("其中有記錄的 4 週", substring = true).assertIsDisplayed()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("平常：沒有記錄", substring = true))
        compose.onNode(hasText("嘴饞") and hasText("平常：每週 1.5 次", substring = true)).assertExists()
        compose.onNode(hasText("不舒服") and hasText("平常：沒有記錄", substring = true)).assertExists()
        val steps = { month: Int, count: Int ->
            (2..4).associate { day ->
                val date = LocalDate.of(2026, month, day)
                date to sampleDay(date).copy(steps = Sourced(Source.GARMIN, count))
            }
        }
        synced.days.value = steps(3, 8_040) + steps(2, 7_000)
        compose.waitForIdle()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("步數"))
        compose.onNode(hasText("步數") and hasText("比平常多 1,000 步", substring = true)).assertExists()
    }

    @Test
    fun `a week in long term changes opens into its days`() {
        val zone = ZoneId.of("Asia/Taipei")
        runBlocking {
            repository.save(EntryRules.entryNow("a", EntryDetail.Craving(), now.minusSeconds(86_400), zone))
        }
        launch()
        tap("歷史")
        tap("長期變化")
        tap("嘴饞")
        tap("3 個月")
        compose.waitForIdle()
        compose.onNodeWithText("3 月 9 日（一）").assertDoesNotExist()
        compose.onNode(hasText("3/4", substring = true) and hasText("1 次")).performScrollTo().performClick()
        compose.onNode(hasText("3 月 9 日（一）") and hasText("1 次")).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
        compose.onNode(hasText("3 月 9 日（一）") and hasText("1 次")).assertExists()
    }

    @Test
    fun `the visit summary shows chosen topics and leaves the phone only when shared`() {
        val zone = ZoneId.of("Asia/Taipei")
        val bloated = EntryDetail.Discomfort(3, setOf(Symptom.BLOATING))
        runBlocking {
            repository.save(EntryRules.entryNow("bloated", bloated, now, zone))
            repository.save(EntryRules.entryNow("bare", EntryDetail.Discomfort(), now.minusSeconds(3_600), zone))
        }
        launch()
        tap("歷史")
        tap("看診摘要")
        compose.waitForIdle()
        compose.onNodeWithText("・脹氣 1 次", substring = true).assertIsDisplayed()
        compose.onNodeWithText("・沒選症狀 1 次", substring = true).assertIsDisplayed()
        compose.onNodeWithText("11:00 沒有填細節", substring = true).assertIsDisplayed()
        compose.onNodeWithText("1 最輕、5 最強", substring = true).assertIsDisplayed()
        compose.onNodeWithText("睡眠（裝置同步）：沒有資料", substring = true).assertIsDisplayed()
        compose.onNode(hasText("睡眠") and isSelectable()).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("睡眠（裝置同步）", substring = true).assertDoesNotExist()
        val app = shadowOf(ApplicationProvider.getApplicationContext<Application>())
        assertEquals(null, app.nextStartedActivity)
        compose.onNodeWithText("分享文字").performScrollTo().performClick()
        val sent = app.nextStartedActivity.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        assertEquals(true, sent?.getStringExtra(Intent.EXTRA_TEXT)?.contains("3 月 10 日（二） 12:00 脹氣、程度 3／5"))
    }

    @Test
    fun `the day total is shown before a meal is saved and counts an edited meal once`() {
        val zone = ZoneId.of("Asia/Taipei")
        fun meal(name: String, kcal: Int?) = EntryDetail.Meal(MealSlot.LUNCH, name, kcal?.let { Energy(it, EnergyBasis.LABEL) })
        runBlocking {
            repository.save(EntryRules.entryNow("a", meal("便當", 700), now, zone))
            repository.save(EntryRules.entryNow("b", meal("湯", null), now, zone))
            repository.save(EntryRules.entryNow("c", meal("麵", 500), now.minusSeconds(86_400), zone))
        }
        synced.goal.value = Sourced(Source.GARMIN, EnergyGoal(LocalDate.of(2026, 3, 10), 1_000))
        launch()
        journal.edit(repository.stored.value.getValue("b"))
        compose.waitForIdle()
        compose.onNodeWithText("今天合計", substring = true).assertDoesNotExist()
        compose.onNodeWithText("熱量（大卡）").performScrollTo().performTextInput("120")
        compose.onNode(hasText("儲存後，今天合計 約 820 大卡") and hasText("參考 1,000 大卡")).assertIsDisplayed()
        compose.onNodeWithText("熱量（大卡）").performTextReplacement("400")
        compose.onNodeWithText("儲存後，今天合計 約 1,100 大卡").assertExists()
        listOf("超", "剩").forEach { compose.onAllNodesWithText(it, substring = true).assertCountEquals(0) }

        compose.runOnIdle { home.showComparison(false) }
        compose.onNodeWithText("參考 1,000 大卡").assertDoesNotExist()
        compose.runOnIdle { home.showEnergy(false) }
        compose.onNodeWithText("今天合計", substring = true).assertDoesNotExist()
        compose.runOnIdle { home.reset() }

        compose.runOnIdle { journal.edit(repository.stored.value.getValue("c")) }
        compose.onNodeWithText("儲存後，3 月 9 日（一）合計 500 大卡").assertExists()
        compose.onNodeWithText("參考 1,000 大卡").assertDoesNotExist()
        compose.runOnIdle { journal.edit(repository.stored.value.getValue("a")) }
        compose.onNode(hasText("儲存後，今天合計 700 大卡") and hasText("1 樣沒填熱量，實際吃的可能更多")).assertExists()
    }

    @Test
    fun `several saved meals are logged and undone together`() {
        val zone = ZoneId.of("Asia/Taipei")
        runBlocking {
            listOf("便當" to 700, "豆漿" to 130, "炒飯" to 720).forEach { (name, kcal) ->
                val eaten = EntryDetail.Meal(MealSlot.LUNCH, name, Energy(kcal, EnergyBasis.LABEL))
                repository.save(EntryRules.entryNow(name, eaten, now.minusSeconds(86_400), zone))
            }
        }
        launch()
        tap("找餐點")
        compose.onNodeWithContentDescription("一起記「便當」").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("豆漿")
        compose.onNodeWithContentDescription("一起記「豆漿」").performClick()
        compose.onNodeWithText("這次 830 大卡").assertExists()
        compose.onNodeWithText("加上這些，今天合計 830 大卡").assertIsDisplayed()
        tap("記下這 2 樣")
        compose.waitForIdle()
        val added = repository.stored.value.values.filter { it.occurredAt == now }.map { it.detail as EntryDetail.Meal }
        assertEquals(setOf("便當" to 700, "豆漿" to 130), added.map { it.name to it.energy?.kcal }.toSet())
        compose.onNodeWithText("記下了 2 樣餐點").assertIsDisplayed()
        tap("復原")
        compose.waitForIdle()
        assertEquals(3, repository.stored.value.size)
    }

    @Test
    fun `meals usually eaten together are logged with one tap`() {
        val zone = ZoneId.of("Asia/Taipei")
        runBlocking {
            listOf("便當" to 700, "豆漿" to 130).forEach { (name, kcal) ->
                val eaten = EntryDetail.Meal(MealSlot.LUNCH, name, Energy(kcal, EnergyBasis.LABEL))
                (1L..2).forEach { day ->
                    repository.save(EntryRules.entryNow("$name$day", eaten, now.minusSeconds(day * 86_400), zone))
                }
            }
        }
        launch()
        tap("找餐點")
        compose.onNodeWithText("合計 830 大卡", substring = true).performClick()
        compose.waitForIdle()
        assertEquals(6, repository.stored.value.size)
        compose.onNodeWithText("記下了 2 樣餐點").assertIsDisplayed()
        tap("復原")
        compose.waitForIdle()
        assertEquals(4, repository.stored.value.size)
    }

    @Test
    fun `meals of another time are logged together at that time`() {
        val zone = ZoneId.of("Asia/Taipei")
        runBlocking {
            listOf("便當", "豆漿").forEach { name ->
                repository.save(EntryRules.entryNow(name, EntryDetail.Meal(MealSlot.LUNCH, name), now.minusSeconds(86_400), zone))
            }
        }
        val eatenAt = now.minusSeconds(86_400 - 7 * 3_600)
        val saved = runBlocking { repository.savedMeals().first() }
        launch()
        tap("找餐點")
        tap("時間：現在")
        compose.onNode(hasText("3 月 10 日（二）") and hasClickAction()).assertExists()
        compose.onNodeWithText("12:00").assertExists()
        compose.onNodeWithContentDescription("一起記「便當」").performClick()
        tap("記下這 1 樣")
        compose.waitForIdle()
        assertEquals(1, repository.stored.value.values.count { it.occurredAt == now })
        journal.logSaved(saved, eatenAt)
        compose.waitForIdle()
        val added = repository.stored.value.values.filter { it.occurredAt == eatenAt }
        assertEquals(listOf(MealSlot.DINNER, MealSlot.DINNER), added.map { (it.detail as EntryDetail.Meal).slot })
        assertEquals(setOf(now), added.map(Entry::createdAt).toSet())
        compose.onNodeWithText("記下了 2 樣餐點，存到 3 月 9 日（一）").assertIsDisplayed()
    }

    private fun save() = compose.onNode(hasText("儲存") and hasClickAction()).performClick()

    private fun loggedMeals() = repository.stored.value.values.map { it.detail as EntryDetail.Meal }

    @Test
    fun `a scanned product is looked up once and then comes from the phone`() {
        val label = PackageLabel(hundred = NutritionFacts(kcal = 450.0, protein = 6.0), servingSize = 30.0, packageSize = 150.0)
        lookup.results += LookupResult.Found(ScannedProduct(barcode, "測試餅乾", ProductOrigin.ONLINE, label.amounts))
        launch()
        tap("掃條碼")
        compose.onNodeWithText("要上網查這個條碼嗎？").assertIsDisplayed()
        assertEquals(emptyList<String>(), lookup.asked)
        tap("上網查")
        compose.waitForIdle()
        compose.onNodeWithText("來自 Open Food Facts", substring = true).assertExists()
        compose.onNode(hasText("整包（150 克）") and isSelectable()).performScrollTo().performClick()
        save()
        compose.waitForIdle()
        assertEquals(listOf("測試餅乾" to 675), loggedMeals().map { it.name to it.energy?.kcal })

        tap("掃條碼")
        compose.waitForIdle()
        compose.onNode(hasText("半份") and isSelectable()).performClick()
        compose.onNodeWithText("338 大卡；蛋白質 5 克", substring = true).assertExists()
        compose.onNodeWithText("加上這份，今天合計 1,013 大卡").assertExists()
        tap("記下")
        compose.waitForIdle()
        assertEquals(listOf(675, 338), loggedMeals().map { it.energy?.kcal })
        assertEquals(675, repository.meals.value.getValue("測試餅乾").energy?.kcal)

        tap("掃條碼")
        compose.waitForIdle()
        tap("修改")
        compose.waitForIdle()
        compose.onNodeWithText("掃過的商品，以下是上次存的一份。").assertExists()
        save()
        compose.waitForIdle()
        assertEquals(listOf(675, 338, 675), loggedMeals().map { it.energy?.kcal })
        assertEquals(listOf(barcode), lookup.asked)
    }

    @Test
    fun `an unknown product is filled in by hand and remembered`() {
        launch()
        tap("掃條碼")
        tap("不要查")
        compose.waitForIdle()
        compose.onNodeWithText("你選擇不上網查詢，可到設定更改。").assertIsDisplayed()
        compose.onNodeWithText("拍營養標示").assertDoesNotExist()
        tap("自己填")
        save()
        compose.onNodeWithText("請填餐點名稱").assertExists()
        assertEquals(0, repository.stored.value.size)
        compose.onNodeWithText("吃了什麼").performTextInput("測試飲料")
        compose.onNodeWithText("熱量（大卡）").performTextInput("0")
        save()
        compose.waitForIdle()
        assertEquals(listOf("測試飲料" to Energy(0, EnergyBasis.LABEL)), loggedMeals().map { it.name to it.energy })
        assertEquals(barcode, repository.meals.value.getValue("測試飲料").barcode)
        assertEquals(emptyList<String>(), lookup.asked)
    }

    @Test
    fun `a common food is logged by weight from the built in table`() {
        foods = parseFoods(sequenceOf("白皮甘藷\t地瓜|番薯\t120\t1.5\t0.2\t28\t\traw", "甘藷葉\t地瓜葉\t28\t3.2\t0.3\t4.4\t50\t"))
        launch()
        tap("找餐點")
        compose.waitForIdle()
        compose.onNodeWithText("常見食物").assertDoesNotExist()
        compose.onNode(hasSetTextAction()).performTextReplacement("地瓜")
        compose.waitForIdle()
        compose.onNodeWithText("地瓜，資料名稱「白皮甘藷」", substring = true).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("記下").assertIsNotEnabled()
        compose.onNodeWithText("這是生的數字", substring = true).assertExists()
        compose.onNode(hasSetTextAction() and hasText("吃了幾克")).performTextReplacement("150")
        compose.onNodeWithText("加上這份，今天合計 約 180 大卡").assertExists()
        tap("記下")
        compose.waitForIdle()
        val logged = loggedMeals().single()
        assertEquals("地瓜（150 克）", logged.name)
        assertEquals(Energy(180, EnergyBasis.FOOD_TABLE), logged.energy)
        assertEquals(42.0, logged.nutrients.carbs)
        assertTrue("地瓜（150 克）" in repository.meals.value)
    }

    @Test
    fun `changing the weight of a common food changes its numbers`() {
        foods = parseFoods(sequenceOf(rice))
        val eaten = foods.single().eaten(160, MealSlot.LUNCH, "白飯（160 克）")
        runBlocking { repository.save(EntryRules.entryNow("a", eaten, now, ZoneId.of("Asia/Taipei"))) }
        launch()
        journal.edit(repository.stored.value.getValue("a"))
        compose.waitForIdle()
        compose.onNode(hasSetTextAction() and hasText("吃了幾克")).performScrollTo().performTextReplacement("")
        compose.onNodeWithText("請輸入 1 到 5000；目前還是 160 克").assertExists()
        compose.onNode(hasSetTextAction() and hasText("吃了幾克")).performTextReplacement("200")
        save()
        compose.waitForIdle()
        assertEquals("白飯（200 克）" to 366, loggedMeals().single().let { it.name to it.energy?.kcal })
        journal.editMeal(runBlocking { repository.savedMeals().first() }.first { it.name == "白飯（200 克）" })
        compose.waitForIdle()
        compose.onNode(hasSetTextAction() and hasText("白飯（200 克）")).performTextReplacement("白飯（100 克）")
        save()
        compose.waitForIdle()
        assertEquals(183, runBlocking { repository.savedMeals().first() }.first { it.name == "白飯（100 克）" }.energy?.kcal)
    }

    @Test
    fun `several common foods are weighed first and logged together`() {
        foods = parseFoods(sequenceOf(rice, "雞水煮蛋\t水煮蛋\t144\t14\t9.2\t1.7\t55\t\t\t1"))
        launch()
        tap("找餐點")
        compose.onNode(hasSetTextAction()).performTextReplacement("白飯")
        compose.waitForIdle()
        compose.onNodeWithText("熟的，每 100 克", substring = true).performClick()
        tap("1 碗")
        tap("加入這一餐，再找別樣")
        compose.waitForIdle()
        compose.onNodeWithText("這次 約 366 大卡").assertExists()
        compose.onNode(hasSetTextAction()).performTextReplacement("水煮蛋")
        compose.waitForIdle()
        compose.onNodeWithText("每 100 克約 144 大卡").performClick()
        tap("加入這一餐")
        compose.waitForIdle()
        compose.onNodeWithText("這次 約 445 大卡").assertExists()
        tap("記下這 2 樣")
        compose.waitForIdle()
        assertEquals(setOf("白飯（200 克）" to 366, "雞水煮蛋（55 克）" to 79), loggedMeals().map { it.name to it.energy?.kcal }.toSet())
        tap("歷史")
        compose.waitForIdle()
        compose.onNodeWithText("吃了 約 445 大卡").assertExists()
    }

    @Test
    fun `a common food fills a meal that is being edited`() {
        foods = parseFoods(sequenceOf(rice))
        runBlocking {
            repository.save(EntryRules.quickEntry("a", EntryKind.MEAL, now, ZoneId.of("Asia/Taipei")))
        }
        launch()
        journal.edit(repository.stored.value.getValue("a"))
        compose.waitForIdle()
        compose.onNode(hasSetTextAction() and hasText("吃了什麼")).performTextInput("白飯")
        compose.waitForIdle()
        compose.onNode(hasText("白飯") and hasClickAction() and !hasSetTextAction()).performScrollTo().performClick()
        tap("半碗")
        tap("填入")
        save()
        compose.waitForIdle()
        assertEquals("白飯（100 克）" to 183, loggedMeals().single().let { it.name to it.energy?.kcal })
    }

    @Test
    fun `an estimate can be refined with the same photo and a description`() {
        estimates = estimatesWith(estimator, FakeApiKeyStore("good"))
        estimator.results += EstimateResult.Estimated(sampleEstimate)
        estimator.results += EstimateResult.Estimated(sampleEstimate.copy(kcal = 480))
        launch()
        compose.waitForIdle()
        compose.runOnIdle { estimates.estimatePhoto(Uri.parse("file:///ok")) }
        compose.waitForIdle()
        compose.onNodeWithText("補充食材或份量再估一次").performScrollTo().performClick()
        compose.onNodeWithText("剛才的照片", substring = true).assertExists()
        compose.onNode(hasSetTextAction() and hasText("餐點與份量")).performTextReplacement("麵只吃一半")
        tap("估算")
        compose.waitForIdle()
        assertEquals(listOf("" to true, "麵只吃一半" to true), estimator.inputs.map { it.text to (it.photo != null) })
        save()
        compose.waitForIdle()
        assertEquals(480, loggedMeals().single().energy?.kcal)
        compose.runOnIdle { estimates.refine("湯") }
        assertEquals(EstimateStep.Describing("湯"), estimates.step.value)
    }

    @Test
    fun `numbers typed after choosing two servings still belong to one serving`() {
        products.allowOnline(false)
        launch()
        tap("掃條碼")
        tap("自己填")
        compose.onNodeWithText("吃了什麼").performTextInput("燕麥棒")
        compose.onNode(hasText("2 份") and isSelectable()).performScrollTo().performClick()
        compose.onNodeWithText("熱量（大卡）").performScrollTo().performTextInput("150")
        compose.onNodeWithText("加上蛋白質、脂肪、碳水").performScrollTo().performClick()
        compose.onNodeWithText("蛋白質").performScrollTo().performTextInput("3")
        compose.onNodeWithText("脂肪").performTextInput("6")
        compose.onNodeWithText("碳水").performTextInput("21")
        compose.onNodeWithText("這次吃 2 份，共 300 大卡；蛋白質 6、脂肪 12、碳水 42 克").assertExists()
        compose.onNodeWithText("和填的差很多", substring = true).assertDoesNotExist()
        save()
        compose.waitForIdle()
        assertEquals(EntryDetail.Meal(MealSlot.LUNCH, "燕麥棒", Energy(300, EnergyBasis.LABEL), Nutrients(6.0, 42.0, 12.0), 2.0), loggedMeals().single())
        val saved = repository.meals.value.getValue("燕麥棒")
        assertEquals(Energy(150, EnergyBasis.LABEL) to Nutrients(3.0, 21.0, 6.0), saved.energy to saved.nutrients)
        compose.onNodeWithText("記下了「燕麥棒」：2 份、300 大卡").assertExists()

        compose.onNodeWithText("補充").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("熱量（大卡）").performScrollTo().performTextReplacement("")
        compose.onNodeWithText("熱量（大卡）").performTextInput("1500")
        compose.onNodeWithText("一份大約 150 大卡", substring = true).assertExists()
        save()
        compose.waitForIdle()
        assertEquals(Energy(3_000, EnergyBasis.LABEL), loggedMeals().single().energy)
    }

    @Test
    fun `a label photo fills in a product nobody knows`() {
        products.allowOnline(true)
        estimates = estimatesWith(estimator, FakeApiKeyStore("good"))
        lookup.results += LookupResult.Offline
        lookup.results += LookupResult.Unknown
        val label = PackageLabel(serving = NutritionFacts(kcal = 123.0), servings = 2.0)
        estimator.results += EstimateResult.LabelRead("測試豆漿", label)
        launch()
        compose.waitForIdle()
        tap("掃條碼")
        tap("再試一次")
        compose.waitForIdle()
        compose.onNodeWithText("公開的食品資料庫 Open Food Facts 沒有這個商品。").assertIsDisplayed()
        tap("拍營養標示")
        assertEquals(1, labelPhotos)
        estimates.estimatePhoto(Uri.parse("file:///ok"))
        compose.waitForIdle()
        assertEquals(true, estimator.inputs.single().isLabel)
        compose.onNodeWithText("以下是 AI 從照片讀出的數字", substring = true).assertExists()
        save()
        compose.waitForIdle()
        assertEquals(listOf("測試豆漿" to Energy(123, EnergyBasis.LABEL)), loggedMeals().map { it.name to it.energy })
        assertEquals(barcode, repository.meals.value.getValue("測試豆漿").barcode)
    }

    @Test
    fun `a code that is not a product can be corrected by typing`() {
        products.allowOnline(true)
        barcode = "4006381333932"
        lookup.results += LookupResult.Unknown
        launch()
        tap("掃條碼")
        compose.onNodeWithText("這不是商品條碼，請核對條碼下方的數字").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextReplacement("4006381333931")
        tap("查詢")
        compose.waitForIdle()
        assertEquals(listOf("4006381333931"), lookup.asked)
        compose.onNodeWithText("還沒有這個商品").assertIsDisplayed()
    }
}
