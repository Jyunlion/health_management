package io.github.jyunlion.healthhub.garmin

import android.content.Context
import androidx.core.content.edit
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val WARNING_DAYS = 7L

val KEY_VALID_DAYS = listOf(30, 90, 180, 365)

fun LocalDate.isNearExpiry(today: LocalDate): Boolean = !today.isBefore(minusDays(WARNING_DAYS))

class KeyExpiry(context: Context) {
    private val stored = context.getSharedPreferences("garmin-key-expiry", Context.MODE_PRIVATE)

    private val _date = MutableStateFlow(
        (stored.all[DAY] as? Long)?.let(LocalDate::ofEpochDay),
    )
    val date: StateFlow<LocalDate?> = _date.asStateFlow()

    fun set(date: LocalDate?) {
        _date.value = date
        stored.edit(commit = true) { if (date == null) remove(DAY) else putLong(DAY, date.toEpochDay()) }
    }

    private companion object {
        const val DAY = "day"
    }
}
