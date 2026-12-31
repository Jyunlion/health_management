package io.github.jyunlion.healthhub.core.reminder

import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime

fun nextReminder(now: ZonedDateTime, time: LocalTime): ZonedDateTime {
    val today = now.toLocalDate().atTime(time).atZone(now.zone)
    return if (today > now) today else now.toLocalDate().plusDays(1).atTime(time).atZone(now.zone)
}

fun needsReminder(now: ZonedDateTime, time: LocalTime, meals: List<Instant>): Boolean {
    val planned = now.toLocalDate().atTime(time).atZone(now.zone)
    val since = planned.minus(MEAL_LOOKBACK).toInstant()
    return now >= planned && meals.none { it >= since }
}

private val MEAL_LOOKBACK = Duration.ofHours(5)
