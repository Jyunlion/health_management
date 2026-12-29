package io.github.jyunlion.healthhub.journal

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class HomeNumbers(val weight: Boolean = true, val energy: Boolean = true)

class HomeDisplay(context: Context) {
    private val stored = context.getSharedPreferences("home", Context.MODE_PRIVATE)

    private val _numbers = MutableStateFlow(
        HomeNumbers(weight = stored.all[WEIGHT] != false, energy = stored.all[ENERGY] != false),
    )
    val numbers: StateFlow<HomeNumbers> = _numbers.asStateFlow()

    fun showWeight(shown: Boolean) {
        _numbers.update { it.copy(weight = shown) }
        stored.edit { putBoolean(WEIGHT, shown) }
    }

    fun showEnergy(shown: Boolean) {
        _numbers.update { it.copy(energy = shown) }
        stored.edit { putBoolean(ENERGY, shown) }
    }

    fun reset() {
        _numbers.value = HomeNumbers()
        stored.edit(commit = true) { clear() }
    }

    private companion object {
        const val WEIGHT = "weight"
        const val ENERGY = "energy"
    }
}
