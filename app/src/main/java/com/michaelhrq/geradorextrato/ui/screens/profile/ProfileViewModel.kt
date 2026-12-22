package com.michaelhrq.geradorextrato.ui.screens.profile

import android.content.Intent
import android.content.IntentSender
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.michaelhrq.geradorextrato.backup.BackupAuthorizationOutcome
import com.michaelhrq.geradorextrato.backup.BackupState
import com.michaelhrq.geradorextrato.backup.DriveBackupManager
import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.error.DomainException.BackupErrorKind
import com.michaelhrq.geradorextrato.domain.model.CompanyProfile
import com.michaelhrq.geradorextrato.domain.repository.CompanyProfileRepository
import com.michaelhrq.geradorextrato.ui.components.FormValidators
import com.michaelhrq.geradorextrato.ui.components.Formatters
import com.michaelhrq.geradorextrato.ui.components.toUserMessage
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProfileFormState(
    val companyName: String = "",
    val cnpj: String = "",
    val address: String = "",
    val city: String = "",
    val cep: String = "",
    val agency: String = "",
    val checkingAccount: String = "",
    val bankName: String = "",
    val pixKey: String = "",
    val phone: String = ""
)

data class ProfileUiState(
    val loading: Boolean = true,
    val loadError: String? = null,
    val form: ProfileFormState = ProfileFormState(),
    val errors: Map<String, String> = emptyMap(),
    val saving: Boolean = false,
    val saveError: String? = null,
    val saved: Boolean = false
)

class ProfileViewModel(
    private val repository: CompanyProfileRepository,
    private val driveBackupManager: DriveBackupManager = DriveBackupManager.Disabled
) : ViewModel() {

    private val _state = MutableStateFlow(ProfileUiState())
    val state: StateFlow<ProfileUiState> = _state.asStateFlow()

    val backupState: StateFlow<BackupState> = driveBackupManager.state

    private val _pendingConsentIntentSender = MutableStateFlow<IntentSender?>(null)
    val pendingConsentIntentSender: StateFlow<IntentSender?> = _pendingConsentIntentSender.asStateFlow()

    private val _backupMessage = MutableStateFlow<String?>(null)
    val backupMessage: StateFlow<String?> = _backupMessage.asStateFlow()

    private var updatedAt: Long = 0L
    private var backupActionRunning: Boolean = false

    init {
        load()
    }

    fun load() {
        _state.update { it.copy(loading = true, loadError = null) }
        viewModelScope.launch {
            try {
                val profile = repository.getProfile()
                updatedAt = profile?.updatedAtEpochMillis ?: 0L
                _state.update {
                    it.copy(loading = false, form = profile?.toForm() ?: ProfileFormState())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, loadError = e.toUserMessage()) }
            }
        }
    }

    /** [key] usa os mesmos nomes de `fieldErrors` do contrato (ex.: `companyName`, `city`). */
    fun onFieldChange(key: String, value: String) {
        _state.update { s ->
            val f = s.form
            val updated = when (key) {
                "companyName" -> f.copy(companyName = value)
                "cnpj" -> f.copy(cnpj = Formatters.sanitizeTaxIdInput(value))
                "address" -> f.copy(address = value)
                "city" -> f.copy(city = value)
                "cep" -> f.copy(cep = value)
                "agency" -> f.copy(agency = value)
                "checkingAccount" -> f.copy(checkingAccount = value)
                "bankName" -> f.copy(bankName = value)
                "pixKey" -> f.copy(pixKey = value)
                "phone" -> f.copy(phone = Formatters.sanitizePhoneInput(value))
                else -> f
            }
            s.copy(form = updated, errors = s.errors - key, saveError = null)
        }
    }

    fun save() {
        val current = _state.value
        if (current.saving) return
        val f = current.form
        val errors = FormValidators.validateProfile(
            f.companyName, f.cnpj, f.address, f.city, f.cep, f.agency, f.checkingAccount, f.bankName, f.pixKey, f.phone
        )
        if (errors.isNotEmpty()) {
            _state.update { it.copy(errors = errors, saveError = null) }
            return
        }
        _state.update { it.copy(saving = true, errors = emptyMap(), saveError = null) }
        viewModelScope.launch {
            try {
                val saved = repository.upsertProfile(f.toDomain(updatedAt))
                updatedAt = saved.updatedAtEpochMillis
                _state.update { it.copy(saving = false, saved = true, form = saved.toForm()) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: DomainException.ValidationException) {
                _state.update { it.copy(saving = false, errors = e.fieldErrors, saveError = e.message) }
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, saveError = e.toUserMessage()) }
            }
        }
    }

    fun consumeSaved() {
        _state.update { it.copy(saved = false) }
    }

    fun connectGoogleDrive() {
        if (isBackupBusy()) return
        backupActionRunning = true
        driveBackupManager.clearError()
        viewModelScope.launch {
            try {
                when (val outcome = driveBackupManager.beginAuthorization()) {
                    is BackupAuthorizationOutcome.Authorized -> {
                        _backupMessage.value = "Conta Google conectada: ${outcome.account.email}"
                    }
                    is BackupAuthorizationOutcome.ConsentRequired -> {
                        _pendingConsentIntentSender.value = outcome.intentSender
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _backupMessage.value = e.toBackupUserMessage()
            } finally {
                backupActionRunning = false
            }
        }
    }

    fun onAuthorizationResult(resultCode: Int, data: Intent?) {
        if (isBackupBusy()) return
        backupActionRunning = true
        viewModelScope.launch {
            try {
                val account = driveBackupManager.completeAuthorization(resultCode, data)
                _backupMessage.value = "Conta Google conectada: ${account.email}"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _backupMessage.value = e.toBackupUserMessage()
            } finally {
                backupActionRunning = false
            }
        }
    }

    fun onAuthorizationLaunchFailed(error: Throwable) {
        _backupMessage.value = error.toBackupUserMessage(
            fallback = "Não foi possível abrir o login do Google neste aparelho."
        )
    }

    fun backupNow() {
        if (isBackupBusy()) return
        backupActionRunning = true
        driveBackupManager.clearError()
        viewModelScope.launch {
            try {
                driveBackupManager.backupNow()
                _backupMessage.value = "Backup concluído e salvo no Google Drive."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _backupMessage.value = e.toBackupUserMessage()
            } finally {
                backupActionRunning = false
            }
        }
    }

    fun restoreLatestBackup() {
        if (isBackupBusy()) return
        backupActionRunning = true
        driveBackupManager.clearError()
        viewModelScope.launch {
            try {
                driveBackupManager.restoreLatestBackup()
                load()
                _backupMessage.value = "Backup restaurado com sucesso."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _backupMessage.value = e.toBackupUserMessage()
            } finally {
                backupActionRunning = false
            }
        }
    }

    fun disconnectGoogleDrive() {
        if (isBackupBusy()) return
        backupActionRunning = true
        driveBackupManager.clearError()
        viewModelScope.launch {
            try {
                driveBackupManager.disconnectAccount()
                _backupMessage.value = "Conta Google desconectada. Os backups na nuvem foram mantidos."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _backupMessage.value = e.toBackupUserMessage()
            } finally {
                backupActionRunning = false
            }
        }
    }

    fun dismissBackupError() {
        driveBackupManager.clearError()
    }

    fun consumePendingConsent() {
        _pendingConsentIntentSender.value = null
    }

    fun consumeBackupMessage() {
        _backupMessage.value = null
    }

    private fun isBackupBusy(): Boolean =
        backupActionRunning || backupState.value.operationInProgress != null
}

private fun CompanyProfile.toForm() = ProfileFormState(
    companyName = companyName,
    cnpj = Formatters.sanitizeTaxIdInput(cnpj),
    address = address,
    city = city,
    cep = cep,
    agency = agency,
    checkingAccount = checkingAccount,
    bankName = bankName,
    pixKey = pixKey,
    phone = Formatters.sanitizePhoneInput(phone)
)

private fun ProfileFormState.toDomain(updatedAt: Long) = CompanyProfile(
    companyName = companyName.trim(),
    cnpj = Formatters.sanitizeTaxIdInput(cnpj),
    address = address.trim(),
    city = city.trim(),
    cep = cep.trim(),
    agency = agency.trim(),
    checkingAccount = checkingAccount.trim(),
    bankName = bankName.trim(),
    pixKey = pixKey.trim(),
    phone = Formatters.sanitizePhoneInput(phone),
    logoPath = null,
    updatedAtEpochMillis = updatedAt
)

private fun Throwable.toBackupUserMessage(fallback: String = "Não foi possível concluir a operação de backup."): String =
    when (this) {
        is DomainException.BackupException -> when (kind) {
            BackupErrorKind.OAUTH_NOT_CONFIGURED ->
                message.ifBlank {
                    "Login Google indisponível para a assinatura atual deste aplicativo. Verifique a configuração OAuth no Google Cloud."
                }
            BackupErrorKind.CANCELLED ->
                message.ifBlank { "Conexão com a conta Google cancelada." }
            BackupErrorKind.AUTH_REQUIRED ->
                message.ifBlank { "Sua sessão do Google expirou. Conecte novamente para continuar." }
            BackupErrorKind.NETWORK_ERROR ->
                message.ifBlank { "Sem conexão com a internet ou falha ao comunicar com o Google Drive. Tente novamente." }
            BackupErrorKind.NO_BACKUP_FOUND ->
                message.ifBlank { "Nenhum backup foi encontrado nesta conta Google." }
            BackupErrorKind.CORRUPTED_OR_INVALID_KEY ->
                message.ifBlank { "Não foi possível validar o arquivo de backup. Verifique se está usando a mesma conta Google." }
            BackupErrorKind.STORAGE_OR_DB_ERROR ->
                message.ifBlank { "Erro ao acessar os dados locais durante o backup." }
            BackupErrorKind.UNAVAILABLE ->
                message.ifBlank { "Serviço de backup no Google Drive indisponível neste ambiente." }
        }
        is DomainException -> message
        else -> fallback
    }
