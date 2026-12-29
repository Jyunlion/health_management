package io.github.jyunlion.healthhub.backup

import android.content.Context
import androidx.core.content.edit
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ExportLog(context: Context, private val now: () -> Instant = Instant::now) {
    private val stored = context.getSharedPreferences("backup", Context.MODE_PRIVATE)

    private val _lastAt = MutableStateFlow((stored.all[LAST_EXPORT] as? Long)?.let(Instant::ofEpochMilli))
    val lastAt: StateFlow<Instant?> = _lastAt.asStateFlow()

    fun record() {
        val at = now()
        _lastAt.value = at
        stored.edit { putLong(LAST_EXPORT, at.toEpochMilli()) }
    }

    fun reset() {
        _lastAt.value = null
        stored.edit(commit = true) { clear() }
    }

    private companion object {
        const val LAST_EXPORT = "last_export"
    }
}
