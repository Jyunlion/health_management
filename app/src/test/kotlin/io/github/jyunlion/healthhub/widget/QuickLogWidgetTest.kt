package io.github.jyunlion.healthhub.widget

import android.app.Application
import android.appwidget.AppWidgetManager
import android.view.View
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.journal.QuickLogActivity
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class QuickLogWidgetTest {
    @Test
    fun `each button logs its own kind`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val widgets = shadowOf(AppWidgetManager.getInstance(app))
        val shown = widgets.getViewFor(widgets.createWidget(QuickLogWidget::class.java, R.layout.quick_log_widget))
        val kinds = listOf(R.id.log_meal, R.id.log_hunger, R.id.log_craving, R.id.log_discomfort).map { button ->
            shown.findViewById<View>(button).performClick()
            shadowOf(app).nextStartedActivity.getStringExtra(QuickLogActivity.KIND)
        }
        assertEquals(listOf("MEAL", "HUNGER", "CRAVING", "DISCOMFORT"), kinds)
    }
}
