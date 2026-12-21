package com.michaelhrq.geradorextrato.ui.screens.service

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.michaelhrq.geradorextrato.domain.model.ServiceRecord
import com.michaelhrq.geradorextrato.domain.repository.ServiceRepository
import com.michaelhrq.geradorextrato.ui.components.LoadState
import com.michaelhrq.geradorextrato.ui.components.toUserMessage
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Detalhe de um serviço emitido, com abrir/compartilhar o PDF (regenerado sob demanda se faltar). */
class ServiceDetailViewModel(
    private val repository: ServiceRepository,
    private val pdfProvider: PdfProvider,
    private val serviceId: Long
) : ViewModel() {

    private val _state = MutableStateFlow<LoadState<ServiceRecord>>(LoadState.Loading)
    val state: StateFlow<LoadState<ServiceRecord>> = _state.asStateFlow()

    private val _pdfBusy = MutableStateFlow(false)
    val pdfBusy: StateFlow<Boolean> = _pdfBusy.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init {
        load()
    }

    fun load() {
        _state.value = LoadState.Loading
        viewModelScope.launch {
            try {
                val record = repository.getServiceById(serviceId)
                _state.value = if (record == null) LoadState.Error("Serviço não encontrado.") else LoadState.Content(record)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = LoadState.Error(e.toUserMessage())
            }
        }
    }

    /** Garante o PDF e então executa [action] (abrir ou compartilhar). */
    fun withPdf(action: (File, ServiceRecord) -> Unit) {
        val record = (_state.value as? LoadState.Content)?.data ?: return
        if (_pdfBusy.value) return
        _pdfBusy.value = true
        viewModelScope.launch {
            try {
                action(pdfProvider.ensurePdf(record), record)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.value = e.toUserMessage()
            } finally {
                _pdfBusy.value = false
            }
        }
    }

    fun consumeMessage() {
        _message.value = null
    }
}
