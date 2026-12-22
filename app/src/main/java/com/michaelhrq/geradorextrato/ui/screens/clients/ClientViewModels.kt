package com.michaelhrq.geradorextrato.ui.screens.clients

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.model.Client
import com.michaelhrq.geradorextrato.domain.repository.ClientRepository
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

class ClientListViewModel(private val repository: ClientRepository) : ViewModel() {

    private val _state = MutableStateFlow<LoadState<List<Client>>>(LoadState.Loading)
    val state: StateFlow<LoadState<List<Client>>> = _state.asStateFlow()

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
        val flow = if (q.isEmpty()) repository.observeAllClients() else repository.searchClients(q)
        job = viewModelScope.launch {
            flow.catch { _state.value = LoadState.Error(it.toUserMessage()) }
                .collect { _state.value = LoadState.Content(it) }
        }
    }

    fun delete(client: Client) {
        viewModelScope.launch {
            try {
                repository.deleteClient(client.id)
                _message.value = "Cliente \"${client.name}\" excluído."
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

data class ClientFormState(
    val loading: Boolean = false,
    val loadError: String? = null,
    val name: String = "",
    val taxId: String = "",
    val phone: String = "",
    val location: String = "",
    val errors: Map<String, String> = emptyMap(),
    val saving: Boolean = false,
    val saveError: String? = null,
    val saved: Boolean = false
)

class ClientFormViewModel(
    private val repository: ClientRepository,
    private val clientId: Long
) : ViewModel() {

    private val _state = MutableStateFlow(ClientFormState(loading = clientId > 0))
    val state: StateFlow<ClientFormState> = _state.asStateFlow()

    private var original: Client? = null

    init {
        if (clientId > 0) load()
    }

    fun load() {
        _state.update { it.copy(loading = true, loadError = null) }
        viewModelScope.launch {
            try {
                val client = repository.getClientById(clientId)
                if (client == null) {
                    _state.update { it.copy(loading = false, loadError = "Cliente não encontrado.") }
                } else {
                    original = client
                    _state.update {
                        it.copy(
                            loading = false,
                            name = client.name,
                            taxId = Formatters.sanitizeTaxIdInput(client.taxId),
                            phone = Formatters.sanitizePhoneInput(client.phone),
                            location = client.location
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, loadError = e.toUserMessage()) }
            }
        }
    }

    fun onFieldChange(key: String, value: String) {
        _state.update { s ->
            val updated = when (key) {
                "name" -> s.copy(name = value)
                "taxId" -> s.copy(taxId = Formatters.sanitizeTaxIdInput(value))
                "phone" -> s.copy(phone = Formatters.sanitizePhoneInput(value))
                "location" -> s.copy(location = value)
                else -> s
            }
            updated.copy(errors = s.errors - key, saveError = null)
        }
    }

    fun save() {
        val s = _state.value
        if (s.saving) return
        val errors = FormValidators.validateClient(s.name, s.taxId, s.phone, s.location)
        if (errors.isNotEmpty()) {
            _state.update { it.copy(errors = errors) }
            return
        }
        _state.update { it.copy(saving = true, errors = emptyMap(), saveError = null) }
        viewModelScope.launch {
            try {
                val base = original
                repository.upsertClient(
                    Client(
                        id = base?.id ?: 0L,
                        name = s.name.trim(), taxId = s.taxId.trim(), phone = s.phone.trim(), location = s.location.trim(),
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
