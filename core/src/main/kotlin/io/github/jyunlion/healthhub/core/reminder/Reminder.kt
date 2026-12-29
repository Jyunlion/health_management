package io.github.jyunlion.healthhub.core.reminder

import java.time.LocalTime
import java.time.ZonedDateTime

fun nextReminder(now: ZonedDateTime, time: LocalTime): ZonedDateTime {
    val today = now.toLocalDate().atTime(time).atZone(now.zone)
    return if (today > now) today else now.toLocalDate().plusDays(1).atTime(time).atZone(now.zone)
}

fun isReminderDue(now: ZonedDateTime, time: LocalTime): Boolean = now.toLocalTime() >= time
