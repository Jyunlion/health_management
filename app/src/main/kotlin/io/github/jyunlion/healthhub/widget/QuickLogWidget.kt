package io.github.jyunlion.healthhub.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import io.github.jyunlion.healthhub.R
import io.github.jyunlion.healthhub.core.journal.EntryKind
import io.github.jyunlion.healthhub.journal.QuickLogActivity

class QuickLogWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = RemoteViews(context.packageName, R.layout.quick_log_widget)
        EntryKind.entries.forEach { views.setOnClickPendingIntent(it.button, logIntent(context, it)) }
        manager.updateAppWidget(ids, views)
    }

    private val EntryKind.button: Int
        get() = when (this) {
            EntryKind.MEAL -> R.id.log_meal
            EntryKind.HUNGER -> R.id.log_hunger
            EntryKind.CRAVING -> R.id.log_craving
            EntryKind.DISCOMFORT -> R.id.log_discomfort
        }

    private fun logIntent(context: Context, kind: EntryKind): PendingIntent = PendingIntent.getActivity(
        context,
        kind.ordinal,
        Intent(context, QuickLogActivity::class.java)
            .putExtra(QuickLogActivity.KIND, kind.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
