package com.michaelhrq.geradorextrato.ui.screens.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.model.CompanyProfile
import com.michaelhrq.geradorextrato.domain.repository.CompanyProfileRepository
import com.michaelhrq.geradorextrato.ui.components.FormValidators
import com.michaelhrq.geradorextrato.ui.components.toUserMessage
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Copia/redimensiona a logo escolhida para armazenamento interno permanente. */
interface LogoStore {
    /** @return caminho absoluto do arquivo interno persistente. */
    suspend fun importLogo(sourceUri: String): String
}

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
    val phone: String = "",
    val logoPath: String? = null
)

data class ProfileUiState(
    val loading: Boolean = true,
    val loadError: String? = null,
    val form: ProfileFormState = ProfileFormState(),
    val errors: Map<String, String> = emptyMap(),
    val saving: Boolean = false,
    val saveError: String? = null,
    val logoBusy: Boolean = false,
    val logoError: String? = null,
    val saved: Boolean = false
)

class ProfileViewModel(
    private val repository: CompanyProfileRepository,
    private val logoStore: LogoStore
) : ViewModel() {

    private val _state = MutableStateFlow(ProfileUiState())
    val state: StateFlow<ProfileUiState> = _state.asStateFlow()

    private var updatedAt: Long = 0L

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
                "cnpj" -> f.copy(cnpj = value)
                "address" -> f.copy(address = value)
                "city" -> f.copy(city = value)
                "cep" -> f.copy(cep = value)
                "agency" -> f.copy(agency = value)
                "checkingAccount" -> f.copy(checkingAccount = value)
                "bankName" -> f.copy(bankName = value)
                "pixKey" -> f.copy(pixKey = value)
                "phone" -> f.copy(phone = value)
                else -> f
            }
            s.copy(form = updated, errors = s.errors - key, saveError = null)
        }
    }

    fun onLogoPicked(sourceUri: String) {
        _state.update { it.copy(logoBusy = true, logoError = null) }
        viewModelScope.launch {
            try {
                val path = logoStore.importLogo(sourceUri)
                _state.update { it.copy(logoBusy = false, form = it.form.copy(logoPath = path)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(logoBusy = false, logoError = e.message ?: "Não foi possível usar essa imagem.") }
            }
        }
    }

    fun removeLogo() {
        _state.update { it.copy(form = it.form.copy(logoPath = null), logoError = null) }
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
}

private fun CompanyProfile.toForm() = ProfileFormState(
    companyName, cnpj, address, city, cep, agency, checkingAccount, bankName, pixKey, phone, logoPath
)

private fun ProfileFormState.toDomain(updatedAt: Long) = CompanyProfile(
    companyName = companyName.trim(), cnpj = cnpj.trim(), address = address.trim(), city = city.trim(),
    cep = cep.trim(), agency = agency.trim(), checkingAccount = checkingAccount.trim(), bankName = bankName.trim(),
    pixKey = pixKey.trim(), phone = phone.trim(), logoPath = logoPath, updatedAtEpochMillis = updatedAt
)
