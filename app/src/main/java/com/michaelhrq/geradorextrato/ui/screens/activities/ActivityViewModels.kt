package com.michaelhrq.geradorextrato.ui.screens.activities

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.model.ActivityItem
import com.michaelhrq.geradorextrato.domain.repository.ActivityRepository
import com.michaelhrq.geradorextrato.ui.components.FormValidators
import com.michaelhrq.geradorextrato.ui.components.Formatters
import com.michaelhrq.geradorextrato.ui.components.LoadState
import com.michaelhrq.geradorextrato.ui.components.toUserMessage
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ActivityListViewModel(private val repository: ActivityRepository) : ViewModel() {

    private val _state = MutableStateFlow<LoadState<List<ActivityItem>>>(LoadState.Loading)
    val state: StateFlow<LoadState<List<ActivityItem>>> = _state.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private var job: Job? = null

    init {
        observe()
    }

    fun onQueryChange(value: String) {
        _query.value = value
        observe(showLoading = false)
    }

    fun retry() = observe(showLoading = true)

    private fun observe(showLoading: Boolean = true) {
        job?.cancel()
        if (showLoading || _state.value !is LoadState.Content) {
            _state.value = LoadState.Loading
        }
        val q = _query.value.trim()
        val flow = if (q.isEmpty()) repository.observeAllActivities() else repository.searchActivities(q)
        job = viewModelScope.launch {
            flow.catch { _state.value = LoadState.Error(it.toUserMessage()) }
                .collect { _state.value = LoadState.Content(it) }
        }
    }

    fun delete(item: ActivityItem) {
        viewModelScope.launch {
            try {
                repository.deleteActivity(item.id)
                _message.value = "Atividade \"${item.description}\" excluída."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.value = e.toUserMessage()
            }
        }
    }

    fun consumeMessage() {
        _message.value = null
    }
}

data class ActivityFormState(
    val loading: Boolean = false,
    val loadError: String? = null,
    val description: String = "",
    val priceText: String = "",
    val errors: Map<String, String> = emptyMap(),
    val saving: Boolean = false,
    val saveError: String? = null,
    val saved: Boolean = false
)

class ActivityFormViewModel(
    private val repository: ActivityRepository,
    private val activityId: Long
) : ViewModel() {

    private val _state = MutableStateFlow(ActivityFormState(loading = activityId > 0))
    val state: StateFlow<ActivityFormState> = _state.asStateFlow()

    private var original: ActivityItem? = null

    init {
        if (activityId > 0) load()
    }

    fun load() {
        _state.update { it.copy(loading = true, loadError = null) }
        viewModelScope.launch {
            try {
                val item = repository.getActivityById(activityId)
                if (item == null) {
                    _state.update { it.copy(loading = false, loadError = "Atividade não encontrada.") }
                } else {
                    original = item
                    _state.update {
                        it.copy(loading = false, description = item.description, priceText = Formatters.formatPlainAmount(item.unitPriceCents))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, loadError = e.toUserMessage()) }
            }
        }
    }

    fun onDescriptionChange(value: String) {
        _state.update { it.copy(description = value, errors = it.errors - "description", saveError = null) }
    }

    fun onPriceChange(value: String) {
        // Aceita apenas caracteres úteis para valores em reais.
        val filtered = value.filter { it.isDigit() || it == ',' || it == '.' }
        _state.update { it.copy(priceText = filtered, errors = it.errors - "unitPriceCents", saveError = null) }
    }

    fun save() {
        val s = _state.value
        if (s.saving) return
        val errors = FormValidators.validateActivity(s.description, s.priceText)
        if (errors.isNotEmpty()) {
            _state.update { it.copy(errors = errors) }
            return
        }
        val cents = Formatters.parseCurrencyToCents(s.priceText) ?: return
        _state.update { it.copy(saving = true, errors = emptyMap(), saveError = null) }
        viewModelScope.launch {
            try {
                val base = original
                repository.upsertActivity(
                    ActivityItem(
                        id = base?.id ?: 0L,
                        description = s.description.trim(),
                        unitPriceCents = cents,
                        createdAtEpochMillis = base?.createdAtEpochMillis ?: 0L
                    )
                )
                _state.update { it.copy(saving = false, saved = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: DomainException.ValidationException) {
                _state.update { it.copy(saving = false, errors = e.fieldErrors, saveError = e.message) }
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, saveError = e.toUserMessage()) }
            }
        }
    }
}
