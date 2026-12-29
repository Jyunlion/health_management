package io.github.jyunlion.healthhub.lock

import android.content.Context
import android.os.SystemClock
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface LockSetting {
    var enabled: Boolean
}

class StoredLockSetting(context: Context) : LockSetting {
    private val stored = context.getSharedPreferences("lock", Context.MODE_PRIVATE)

    override var enabled: Boolean
        get() = stored.all["enabled"] == true
        set(value) = stored.edit(commit = true) { putBoolean("enabled", value) }
}

class AppLock(
    private val setting: LockSetting,
    private val elapsedMillis: () -> Long = SystemClock::elapsedRealtime,
) {
    private var leftAt: Long? = null

    private val _enabled = MutableStateFlow(setting.enabled)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _locked = MutableStateFlow(_enabled.value)
    val locked: StateFlow<Boolean> = _locked.asStateFlow()

    fun setEnabled(value: Boolean) {
        setting.enabled = value
        _enabled.value = value
        if (!value) _locked.value = false
    }

    fun left() {
        leftAt = elapsedMillis()
    }

    fun returned() {
        val away = leftAt?.let { elapsedMillis() - it } ?: return
        leftAt = null
        if (_enabled.value && away > ALLOWED_AWAY_MILLIS) _locked.value = true
    }

    fun unlock() {
        leftAt = null
        _locked.value = false
    }

    private companion object {
        const val ALLOWED_AWAY_MILLIS = 60_000L
    }
}
