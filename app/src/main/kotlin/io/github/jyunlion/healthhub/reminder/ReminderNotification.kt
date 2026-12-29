package io.github.jyunlion.healthhub.reminder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.content.getSystemService
import io.github.jyunlion.healthhub.MainActivity
import io.github.jyunlion.healthhub.R

private const val CHANNEL = "evening"
private const val REMINDER = 1

fun canNotify(context: Context): Boolean =
    context.getSystemService<NotificationManager>()?.areNotificationsEnabled() == true

fun showReminder(context: Context) {
    val notifications = context.getSystemService<NotificationManager>() ?: return
    val name = context.getString(R.string.reminder_title)
    notifications.createNotificationChannel(
        NotificationChannel(CHANNEL, name, NotificationManager.IMPORTANCE_DEFAULT),
    )
    val open = Intent(context, MainActivity::class.java)
        .setAction(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_LAUNCHER)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    notifications.notify(
        REMINDER,
        Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_log)
            .setContentTitle(context.getString(R.string.reminder_notification))
            .setContentIntent(PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true)
            .build(),
    )
}
