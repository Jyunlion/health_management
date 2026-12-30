package io.github.jyunlion.healthhub.product

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ProductSettings(context: Context) {
    private val stored = context.getSharedPreferences("products", Context.MODE_PRIVATE)

    private val _online = MutableStateFlow(stored.all[ONLINE] as? Boolean)
    val online: StateFlow<Boolean?> = _online.asStateFlow()

    fun allowOnline(allowed: Boolean) {
        _online.value = allowed
        stored.edit { putBoolean(ONLINE, allowed) }
    }

    fun reset() {
        _online.value = null
        stored.edit(commit = true) { clear() }
    }

    private companion object {
        const val ONLINE = "online"
    }
}
