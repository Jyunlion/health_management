package io.github.jyunlion.healthhub.estimate

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
    data class Describing(val text: String) : EstimateStep
    data object Working : EstimateStep
    data class Failed(val error: EstimateError, val canRetry: Boolean) : EstimateStep
    data class Done(val estimate: MealEstimate) : EstimateStep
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
        viewModelScope.launch {
            keys.clear()
            _setup.value = EstimateSetup(ready = false)
        }
    }

    fun describe(text: String = "") {
        work?.cancel()
        _step.value = EstimateStep.Describing(text)
    }

    fun estimateText(text: String) {
        run { MealInput(text.trim()) }
    }

    fun estimatePhoto(photo: Uri) {
        val text = (_step.value as? EstimateStep.Describing)?.text.orEmpty()
        run { photos.read(photo)?.let { MealInput(text.trim(), it) } }
    }

    fun retry() {
        val input = lastInput ?: return
        run { input }
    }

    fun cancel() {
        work?.cancel()
        lastInput = null
        _step.value = null
    }

    private fun run(input: suspend () -> MealInput?) {
        work?.cancel()
        lastInput = null
        _step.value = EstimateStep.Working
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
                    EstimateStep.Done(result.estimate)
                }
                is EstimateResult.Failed -> EstimateStep.Failed(result.error, canRetry = read != null)
            }
        }
    }
}
