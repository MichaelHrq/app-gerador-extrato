package com.michaelhrq.geradorextrato.ui.screens.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.michaelhrq.geradorextrato.domain.model.DashboardSummary
import com.michaelhrq.geradorextrato.domain.model.ServiceRecord
import com.michaelhrq.geradorextrato.domain.repository.CompanyProfileRepository
import com.michaelhrq.geradorextrato.domain.repository.ServiceRepository
import com.michaelhrq.geradorextrato.ui.components.LoadState
import com.michaelhrq.geradorextrato.ui.components.toUserMessage
import com.michaelhrq.geradorextrato.ui.screens.service.PdfProvider
import java.io.File
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class DashboardData(
    val summary: DashboardSummary,
    val history: List<ServiceRecord>,
    val profileConfigured: Boolean
)

class DashboardViewModel(
    private val serviceRepository: ServiceRepository,
    private val profileRepository: CompanyProfileRepository,
    private val pdfProvider: PdfProvider,
    private val today: () -> LocalDate = { LocalDate.now() }
) : ViewModel() {

    private val _state = MutableStateFlow<LoadState<DashboardData>>(LoadState.Loading)
    val state: StateFlow<LoadState<DashboardData>> = _state.asStateFlow()

    /** Id do serviço cujo PDF está sendo preparado (desabilita os botões da linha). */
    private val _busyServiceId = MutableStateFlow<Long?>(null)
    val busyServiceId: StateFlow<Long?> = _busyServiceId.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private var job: Job? = null

    init {
        observe()
    }

    fun retry() = observe()

    private fun observe() {
        job?.cancel()
        _state.value = LoadState.Loading
        job = viewModelScope.launch {
            combine(
                serviceRepository.observeDashboardSummary(today()),
                serviceRepository.observeServiceHistory(),
                profileRepository.observeProfile()
            ) { summary, history, profile -> DashboardData(summary, history, profile != null) }
                .catch { _state.value = LoadState.Error(it.toUserMessage()) }
                .collect { _state.value = LoadState.Content(it) }
        }
    }

    fun withPdf(record: ServiceRecord, action: (File, ServiceRecord) -> Unit) {
        if (_busyServiceId.value != null) return
        _busyServiceId.value = record.id
        viewModelScope.launch {
            try {
                action(pdfProvider.ensurePdf(record), record)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.value = e.toUserMessage()
            } finally {
                _busyServiceId.value = null
            }
        }
    }

    fun consumeMessage() {
        _message.value = null
    }
}
