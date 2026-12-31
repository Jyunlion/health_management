package io.github.jyunlion.healthhub.product

import android.database.sqlite.SQLiteException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.jyunlion.healthhub.core.journal.SavedMeal
import io.github.jyunlion.healthhub.core.product.AmountKind
import io.github.jyunlion.healthhub.core.product.ProductAmount
import io.github.jyunlion.healthhub.core.product.ProductOrigin
import io.github.jyunlion.healthhub.core.product.ScannedProduct
import io.github.jyunlion.healthhub.core.product.SizeUnit
import io.github.jyunlion.healthhub.core.product.barcodeOf
import io.github.jyunlion.healthhub.journal.JournalRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class MissingReason { UNKNOWN, NO_NUMBERS, OFFLINE, UNAVAILABLE, NOT_LOOKED_UP }

sealed interface ScanStep {
    data class Typing(val text: String = "", val isWrong: Boolean = false) : ScanStep
    data class Asking(val barcode: String) : ScanStep
    data object Looking : ScanStep
    data class Missing(val barcode: String, val name: String, val reason: MissingReason) : ScanStep
    data class Known(val barcode: String, val meal: SavedMeal) : ScanStep
    data class Done(val product: ScannedProduct) : ScanStep
}

class ScanViewModel(
    private val repository: JournalRepository,
    private val lookup: ProductLookup,
    private val settings: ProductSettings,
) : ViewModel() {
    private val _step = MutableStateFlow<ScanStep?>(null)
    val step: StateFlow<ScanStep?> = _step.asStateFlow()

    private var work: Job? = null

    fun typeInstead() {
        _step.value = ScanStep.Typing()
    }

    fun scanned(text: String) {
        val barcode = barcodeOf(text)
        if (barcode == null) {
            _step.value = ScanStep.Typing(text, isWrong = true)
            return
        }
        start {
            val saved = savedProduct(barcode)
            when {
                saved != null && saved.hasNumbers -> ScanStep.Known(barcode, saved)
                saved != null -> ScanStep.Done(saved.toProduct(barcode))
                settings.online.value == null -> ScanStep.Asking(barcode)
                else -> find(barcode)
            }
        }
    }

    fun answer(barcode: String, allowed: Boolean) {
        settings.allowOnline(allowed)
        start { find(barcode) }
    }

    fun change(known: ScanStep.Known) {
        _step.value = ScanStep.Done(known.meal.toProduct(known.barcode))
    }

    fun retry(barcode: String) = start { find(barcode) }

    fun close() {
        work?.cancel()
        _step.value = null
    }

    private fun start(next: suspend () -> ScanStep) {
        work?.cancel()
        _step.value = ScanStep.Looking
        work = viewModelScope.launch { _step.value = next() }
    }

    private suspend fun savedProduct(barcode: String): SavedMeal? = try {
        repository.mealWithBarcode(barcode)
    } catch (_: SQLiteException) {
        null
    }

    private suspend fun find(barcode: String): ScanStep {
        if (settings.online.value != true) return ScanStep.Missing(barcode, "", MissingReason.NOT_LOOKED_UP)
        return when (val result = lookup.find(barcode)) {
            is LookupResult.Found -> if (result.product.amounts.isEmpty()) {
                ScanStep.Missing(barcode, result.product.name, MissingReason.NO_NUMBERS)
            } else {
                ScanStep.Done(result.product)
            }
            LookupResult.Unknown -> ScanStep.Missing(barcode, "", MissingReason.UNKNOWN)
            LookupResult.Offline -> ScanStep.Missing(barcode, "", MissingReason.OFFLINE)
            LookupResult.Unavailable -> ScanStep.Missing(barcode, "", MissingReason.UNAVAILABLE)
        }
    }

    private fun SavedMeal.toProduct(barcode: String) = ScannedProduct(
        barcode = barcode,
        name = name,
        origin = ProductOrigin.SAVED,
        amounts = listOf(ProductAmount(AmountKind.SERVING, null, SizeUnit.GRAM, energy, nutrients)),
    )
}
