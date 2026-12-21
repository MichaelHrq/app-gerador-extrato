package com.michaelhrq.geradorextrato.ui.screens.service

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.michaelhrq.geradorextrato.domain.model.ActivityItem
import com.michaelhrq.geradorextrato.domain.model.Client
import com.michaelhrq.geradorextrato.domain.model.CompanyProfile
import com.michaelhrq.geradorextrato.domain.model.DocumentType
import com.michaelhrq.geradorextrato.domain.model.ServiceDraft
import com.michaelhrq.geradorextrato.domain.model.ServiceItemDraft
import com.michaelhrq.geradorextrato.domain.model.ServiceRecord
import com.michaelhrq.geradorextrato.domain.repository.ActivityRepository
import com.michaelhrq.geradorextrato.domain.repository.ClientRepository
import com.michaelhrq.geradorextrato.domain.repository.CompanyProfileRepository
import com.michaelhrq.geradorextrato.domain.repository.ServiceRepository
import com.michaelhrq.geradorextrato.pdf.ServicePdfGenerator
import com.michaelhrq.geradorextrato.ui.components.MAX_QUANTITY
import com.michaelhrq.geradorextrato.ui.components.toUserMessage
import java.io.File
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SelectedActivity(val activity: ActivityItem, val quantity: Int = 1) {
    val subtotalCents: Long get() = quantity.toLong() * activity.unitPriceCents
}

data class ServiceFormState(
    val loading: Boolean = true,
    val loadError: String? = null,
    val clients: List<Client> = emptyList(),
    val activities: List<ActivityItem> = emptyList(),
    val companyProfile: CompanyProfile? = null,
    val selectedClientId: Long? = null,
    val selected: List<SelectedActivity> = emptyList(),
    val documentType: DocumentType = DocumentType.ORCAMENTO,
    val serviceDate: LocalDate = LocalDate.now(),
    val notes: String = "",
    val clientError: String? = null,
    val itemsError: String? = null
) {
    val profileMissing: Boolean get() = companyProfile == null
    val selectedClient: Client? get() = clients.firstOrNull { it.id == selectedClientId }
    val totalCents: Long get() = selected.sumOf { it.subtotalCents }
}

sealed interface SubmitState {
    data object Idle : SubmitState
    data object Submitting : SubmitState
    data class Success(val record: ServiceRecord, val pdfFile: File) : SubmitState
    /** [recordSaved] = o serviço já foi gravado; "Gerar PDF novamente" só refaz o PDF (não duplica o registro). */
    data class Error(val message: String, val recordSaved: Boolean, val savedRecordId: Long? = null) : SubmitState
}

/**
 * ViewModel do fluxo "Registrar serviço" + "Confirmar". Compartilhado entre as duas telas (escopo da Activity)
 * e reiniciado com [reset] ao começar um novo serviço.
 */
class ServiceFlowViewModel(
    private val clientRepository: ClientRepository,
    private val activityRepository: ActivityRepository,
    private val profileRepository: CompanyProfileRepository,
    private val serviceRepository: ServiceRepository,
    private val pdfGenerator: ServicePdfGenerator,
    private val pdfOutputDirectory: File,
    private val today: () -> LocalDate = { LocalDate.now() }
) : ViewModel() {

    private val _form = MutableStateFlow(ServiceFormState(serviceDate = today()))
    val form: StateFlow<ServiceFormState> = _form.asStateFlow()

    private val _submit = MutableStateFlow<SubmitState>(SubmitState.Idle)
    val submit: StateFlow<SubmitState> = _submit.asStateFlow()

    private var createdRecord: ServiceRecord? = null
    private var createdRecordDraft: ServiceDraft? = null
    private var observeJob: Job? = null

    init {
        observe()
    }

    fun retryLoad() = observe()

    private fun observe() {
        observeJob?.cancel()
        _form.update { it.copy(loading = true, loadError = null) }
        observeJob = viewModelScope.launch {
            combine(
                clientRepository.observeAllClients(),
                activityRepository.observeAllActivities(),
                profileRepository.observeProfile()
            ) { clients, activities, profile -> Triple(clients, activities, profile) }
                .catch { e -> _form.update { it.copy(loading = false, loadError = e.toUserMessage()) } }
                .collect { (clients, activities, profile) ->
                    _form.update { s ->
                        val byId = activities.associateBy { it.id }
                        s.copy(
                            loading = false,
                            loadError = null,
                            clients = clients,
                            activities = activities,
                            companyProfile = profile,
                            // Mantém quantidades, mas atualiza dados da atividade e descarta as removidas do catálogo.
                            selected = s.selected.mapNotNull { sel -> byId[sel.activity.id]?.let { sel.copy(activity = it) } },
                            selectedClientId = s.selectedClientId?.takeIf { id -> clients.any { it.id == id } }
                        )
                    }
                }
        }
    }

    /** Limpa o formulário para um novo serviço (data volta para hoje). */
    fun reset() {
        createdRecord = null
        createdRecordDraft = null
        _submit.value = SubmitState.Idle
        _form.update {
            it.copy(
                selectedClientId = null, selected = emptyList(), documentType = DocumentType.ORCAMENTO,
                serviceDate = today(), notes = "", clientError = null, itemsError = null
            )
        }
    }

    private fun clearSavedRecordIfDraftMutated() {
        createdRecord = null
        createdRecordDraft = null
    }

    fun selectClient(id: Long) {
        clearSavedRecordIfDraftMutated()
        _form.update { it.copy(selectedClientId = id, clientError = null) }
    }

    fun toggleActivity(activity: ActivityItem) {
        clearSavedRecordIfDraftMutated()
        _form.update { s ->
            val exists = s.selected.any { it.activity.id == activity.id }
            val next = if (exists) s.selected.filterNot { it.activity.id == activity.id }
            else s.selected + SelectedActivity(activity, quantity = 1)
            s.copy(selected = next, itemsError = null)
        }
    }

    fun increment(activityId: Long) = changeQuantity(activityId, +1)

    fun decrement(activityId: Long) = changeQuantity(activityId, -1)

    private fun changeQuantity(activityId: Long, delta: Int) {
        clearSavedRecordIfDraftMutated()
        _form.update { s ->
            s.copy(selected = s.selected.map {
                if (it.activity.id == activityId) it.copy(quantity = (it.quantity + delta).coerceIn(1, MAX_QUANTITY)) else it
            })
        }
    }

    fun setDocumentType(type: DocumentType) {
        clearSavedRecordIfDraftMutated()
        _form.update { it.copy(documentType = type) }
    }

    fun setDate(date: LocalDate) {
        clearSavedRecordIfDraftMutated()
        _form.update { it.copy(serviceDate = date) }
    }

    fun setNotes(notes: String) {
        clearSavedRecordIfDraftMutated()
        _form.update { it.copy(notes = notes.take(500)) }
    }

    /** Valida o formulário; retorna `true` quando pode seguir para a tela de confirmação. */
    fun validateForReview(): Boolean {
        val s = _form.value
        val clientError = if (s.selectedClient == null) "Selecione um cliente." else null
        val itemsError = if (s.selected.isEmpty()) "Selecione ao menos uma atividade." else null
        _form.update { it.copy(clientError = clientError, itemsError = itemsError) }
        return clientError == null && itemsError == null && !s.profileMissing
    }

    private fun buildDraft(s: ServiceFormState): ServiceDraft? {
        val client = s.selectedClient ?: return null
        if (s.selected.isEmpty()) return null
        return ServiceDraft(
            clientId = client.id,
            items = s.selected.map {
                ServiceItemDraft(it.activity.id, it.activity.description, it.activity.unitPriceCents, it.quantity)
            },
            documentType = s.documentType,
            serviceDate = s.serviceDate,
            notes = s.notes.trim().ifBlank { null }
        )
    }

    /** Chamado só após o usuário confirmar na tela de revisão. */
    fun confirm() {
        val current = _submit.value
        if (current is SubmitState.Submitting || current is SubmitState.Success) return
        val draft = buildDraft(_form.value)
        val reusableRecord = createdRecord?.takeIf { createdRecordDraft == draft }
        if (draft == null && reusableRecord == null) {
            _submit.value = SubmitState.Error("Dados incompletos. Volte e revise o serviço.", recordSaved = false)
            return
        }
        _submit.value = SubmitState.Submitting
        viewModelScope.launch {
            try {
                val record = reusableRecord ?: serviceRepository.createService(draft!!).also {
                    createdRecord = it
                    createdRecordDraft = draft
                }
                val file = pdfGenerator.generatePdf(record, pdfOutputDirectory)
                try {
                    serviceRepository.updateGeneratedPdfPath(record.id, file.absolutePath)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // O PDF existe; se o caminho não foi gravado, o histórico o regenera sob demanda.
                }
                _submit.value = SubmitState.Success(record, file)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _submit.value = SubmitState.Error(
                    message = e.toUserMessage(),
                    recordSaved = createdRecord != null,
                    savedRecordId = createdRecord?.id
                )
            }
        }
    }

    fun dismissError() {
        val current = _submit.value
        if (current is SubmitState.Error && !current.recordSaved) _submit.value = SubmitState.Idle
    }
}
