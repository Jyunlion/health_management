package io.github.jyunlion.healthhub.estimate

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.jyunlion.healthhub.core.product.ProductOrigin
import io.github.jyunlion.healthhub.core.product.ScannedProduct
import io.github.jyunlion.healthhub.remote.ApiKeyStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class EstimateSetup(
    val ready: Boolean? = null,
    val checking: Boolean = false,
    val error: EstimateError? = null,
)

sealed interface EstimateStep {
    data class Describing(val text: String, val hasPhoto: Boolean = false) : EstimateStep
    data class Working(val readsLabel: Boolean = false) : EstimateStep
    data class Failed(val error: EstimateError, val canRetry: Boolean) : EstimateStep
    data class Done(val estimate: MealEstimate) : EstimateStep
    data class LabelRead(val product: ScannedProduct) : EstimateStep
}

class EstimateViewModel(
    private val keys: ApiKeyStore,
    private val estimator: MealEstimator,
    private val photos: PhotoReader,
) : ViewModel() {
    private val _setup = MutableStateFlow(EstimateSetup())
    val setup: StateFlow<EstimateSetup> = _setup.asStateFlow()

    private val _step = MutableStateFlow<EstimateStep?>(null)
    val step: StateFlow<EstimateStep?> = _step.asStateFlow()

    private var lastInput: MealInput? = null
    private var estimated: MealInput? = null
    private var unlabeled: ScannedProduct? = null
    private var work: Job? = null

    init {
        viewModelScope.launch { _setup.value = EstimateSetup(ready = keys.read() != null) }
    }

    fun start(key: String) {
        if (_setup.value.checking) return
        _setup.value = EstimateSetup(ready = false, checking = true)
        viewModelScope.launch {
            val trimmed = key.trim()
            val error = estimator.check(trimmed)
                ?: if (keys.write(trimmed)) null else EstimateError.NOT_STORED
            _setup.value = EstimateSetup(ready = error == null, error = error)
        }
    }

    fun stop() {
        cancel()
        forget()
        viewModelScope.launch {
            keys.clear()
            _setup.value = EstimateSetup(ready = false)
        }
    }

    fun expectLabel(barcode: String, name: String) {
        cancel()
        unlabeled = ScannedProduct(barcode, name, ProductOrigin.LABEL_PHOTO)
    }

    fun photoMissed() {
        unlabeled = null
    }

    fun describe(text: String = "") {
        work?.cancel()
        unlabeled = null
        estimated = null
        _step.value = EstimateStep.Describing(text)
    }

    fun refine(name: String) {
        val input = estimated
        if (input == null) describe(name) else _step.value = EstimateStep.Describing(input.text.ifEmpty { name }, input.photo != null)
    }

    fun forget() {
        estimated = null
    }

    fun estimateText(text: String) {
        val photo = estimated?.photo?.takeIf { (_step.value as? EstimateStep.Describing)?.hasPhoto == true }
        run { MealInput(text.trim(), photo) }
    }

    fun estimatePhoto(photo: Uri) {
        val text = (_step.value as? EstimateStep.Describing)?.text.orEmpty()
        val isLabel = unlabeled != null
        run { photos.read(photo, isLabel)?.let { MealInput(text.trim(), it, isLabel) } }
    }

    fun retry() {
        val input = lastInput ?: return
        run { input }
    }

    fun cancel() {
        work?.cancel()
        lastInput = null
        unlabeled = null
        _step.value = null
    }

    private fun run(input: suspend () -> MealInput?) {
        work?.cancel()
        lastInput = null
        _step.value = EstimateStep.Working(readsLabel = unlabeled != null)
        work = viewModelScope.launch {
            val key = keys.read()
            val read = input()
            lastInput = read
            val result = when {
                key == null -> EstimateResult.Failed(EstimateError.KEY_REJECTED)
                read == null -> EstimateResult.Failed(EstimateError.UNREADABLE_PHOTO)
                else -> estimator.estimate(key, read)
            }
            _step.value = when (result) {
                is EstimateResult.Estimated -> {
                    lastInput = null
                    estimated = read
                    EstimateStep.Done(result.estimate)
                }
                is EstimateResult.LabelRead -> {
                    lastInput = null
                    labelRead(result)
                }
                is EstimateResult.Failed -> EstimateStep.Failed(result.error, canRetry = read != null)
            }
        }
    }

    private fun labelRead(read: EstimateResult.LabelRead): EstimateStep {
        val product = unlabeled
        val amounts = read.label.amounts
        if (product == null || amounts.isEmpty()) return EstimateStep.Failed(EstimateError.NOT_LABEL, canRetry = false)
        return EstimateStep.LabelRead(product.copy(name = product.name.ifEmpty { read.name }, amounts = amounts))
    }
}
