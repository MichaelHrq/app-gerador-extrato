package com.michaelhrq.geradorextrato.frontend

import android.content.Intent
import com.michaelhrq.geradorextrato.backup.BackupAuthorizationOutcome
import com.michaelhrq.geradorextrato.backup.BackupRestoreResult
import com.michaelhrq.geradorextrato.backup.BackupSnapshotInfo
import com.michaelhrq.geradorextrato.backup.BackupState
import com.michaelhrq.geradorextrato.backup.DriveBackupManager
import com.michaelhrq.geradorextrato.backup.GoogleAccountInfo
import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.error.DomainException.BackupErrorKind
import com.michaelhrq.geradorextrato.domain.model.CompanyProfile
import com.michaelhrq.geradorextrato.ui.InMemoryCompanyProfileRepository
import com.michaelhrq.geradorextrato.ui.screens.profile.ProfileViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun save_withMissingRequiredFields_exposesFieldErrorsIncludingCity() = runTest {
        val repo = InMemoryCompanyProfileRepository()
        val vm = ProfileViewModel(repo)
        advanceUntilIdle()

        vm.save()

        val state = vm.state.value
        assertFalse(state.saved)
        assertTrue("companyName" in state.errors)
        assertTrue("city" in state.errors)
        assertTrue("pixKey" in state.errors)
        assertNull(repo.getProfile())
    }

    @Test
    fun onFieldChange_sanitizesCnpjAndPhoneToDigitsOnlyWithContractLimits() = runTest {
        val repo = InMemoryCompanyProfileRepository()
        val vm = ProfileViewModel(repo)
        advanceUntilIdle()

        vm.onFieldChange("cnpj", "68.989.057/0001-07ABC999")
        vm.onFieldChange("phone", "(92) 99160-2490xyz88")

        assertEquals("68989057000107", vm.state.value.form.cnpj)
        assertEquals("92991602490", vm.state.value.form.phone)
    }

    @Test
    fun load_sanitizesLegacyMaskedProfileAndSavesWithoutLogo() = runTest {
        val repo = InMemoryCompanyProfileRepository()
        repo.upsertProfile(
            CompanyProfile(
                companyName = "Silvestre Climatização",
                cnpj = "68.989.057/0001-07",
                address = "Rua A, 123",
                city = "Manaus",
                cep = "69050-010",
                agency = "0001",
                checkingAccount = "12345-6",
                bankName = "Nubank",
                pixKey = "contato@empresa.com",
                phone = "(92) 99160-2490",
                logoPath = "/legacy/company_logo/old.png",
                updatedAtEpochMillis = 100L
            )
        )

        val vm = ProfileViewModel(repo)
        advanceUntilIdle()

        assertEquals("68989057000107", vm.state.value.form.cnpj)
        assertEquals("92991602490", vm.state.value.form.phone)

        vm.save()
        advanceUntilIdle()

        assertTrue(vm.state.value.saved)
        val persisted = repo.getProfile()
        assertEquals("68989057000107", persisted?.cnpj)
        assertEquals("92991602490", persisted?.phone)
        assertNull(persisted?.logoPath)
    }

    @Test
    fun backupFlow_connectBackupRestoreAndDisconnectUpdatesStateAndReloadsProfile() = runTest {
        val repo = InMemoryCompanyProfileRepository()
        val fakeBackup = FakeDriveBackupManager(
            onRestore = {
                repo.upsertProfile(
                    CompanyProfile(
                        companyName = "Empresa Restaurada",
                        cnpj = "68989057000107",
                        address = "Av. Restaurada, 50",
                        city = "Manaus",
                        cep = "69050010",
                        agency = "0001",
                        checkingAccount = "99999-0",
                        bankName = "Banco",
                        pixKey = "68989057000107",
                        phone = "92991602490",
                        logoPath = null,
                        updatedAtEpochMillis = 500L
                    )
                )
            }
        )
        val vm = ProfileViewModel(repo, fakeBackup)
        advanceUntilIdle()

        vm.connectGoogleDrive()
        advanceUntilIdle()
        assertEquals("michael@example.com", vm.backupState.value.connectedAccount?.email)
        assertTrue(vm.backupState.value.isDailyScheduleActive)
        assertTrue(vm.backupMessage.value?.contains("michael@example.com") == true)

        vm.backupNow()
        advanceUntilIdle()
        assertEquals("Backup concluído e salvo no Google Drive.", vm.backupMessage.value)
        assertEquals("file-1", vm.backupState.value.latestRemoteBackup?.remoteFileId)

        vm.restoreLatestBackup()
        advanceUntilIdle()
        assertEquals("Backup restaurado com sucesso.", vm.backupMessage.value)
        assertEquals("Empresa Restaurada", vm.state.value.form.companyName)

        vm.disconnectGoogleDrive()
        advanceUntilIdle()
        assertNull(vm.backupState.value.connectedAccount)
        assertFalse(vm.backupState.value.isDailyScheduleActive)
    }

    @Test
    fun connectGoogleDrive_whenOAuthNotConfigured_exposesFriendlyMessage() = runTest {
        val repo = InMemoryCompanyProfileRepository()
        val fakeBackup = FakeDriveBackupManager(
            beginAuthError = DomainException.BackupException(
                kind = BackupErrorKind.OAUTH_NOT_CONFIGURED,
                reason = "Login Google indisponível para a assinatura atual deste APK (verifique o OAuth Client ID Android no Google Cloud)."
            )
        )
        val vm = ProfileViewModel(repo, fakeBackup)
        advanceUntilIdle()

        vm.connectGoogleDrive()
        advanceUntilIdle()

        assertTrue(vm.backupMessage.value?.contains("OAuth") == true)
    }

    @Test
    fun dismissBackupError_clearsLastErrorMessage() = runTest {
        val repo = InMemoryCompanyProfileRepository()
        val fakeBackup = FakeDriveBackupManager(
            initialState = BackupState(lastErrorMessage = "Falha de rede no backup noturno.")
        )
        val vm = ProfileViewModel(repo, fakeBackup)
        advanceUntilIdle()

        vm.dismissBackupError()
        assertNull(vm.backupState.value.lastErrorMessage)
    }

    private class FakeDriveBackupManager(
        initialState: BackupState = BackupState(),
        private val beginAuthError: Throwable? = null,
        private val onRestore: (suspend () -> Unit)? = null
    ) : DriveBackupManager {
        private val _state = MutableStateFlow(initialState)
        override val state: StateFlow<BackupState> = _state.asStateFlow()

        override suspend fun beginAuthorization(): BackupAuthorizationOutcome {
            beginAuthError?.let { throw it }
            val account = GoogleAccountInfo(email = "michael@example.com", displayName = "Michael")
            _state.update { it.copy(connectedAccount = account, isDailyScheduleActive = true, lastErrorMessage = null) }
            return BackupAuthorizationOutcome.Authorized(account)
        }

        override suspend fun completeAuthorization(resultCode: Int, data: Intent?): GoogleAccountInfo {
            val account = GoogleAccountInfo(email = "michael@example.com", displayName = "Michael")
            _state.update { it.copy(connectedAccount = account, isDailyScheduleActive = true, lastErrorMessage = null) }
            return account
        }

        override suspend fun disconnectAccount() {
            _state.update {
                it.copy(
                    connectedAccount = null,
                    isDailyScheduleActive = false,
                    latestRemoteBackup = null,
                    lastErrorMessage = null
                )
            }
        }

        override suspend fun refreshRemoteBackupInfo(): BackupSnapshotInfo? = _state.value.latestRemoteBackup

        override suspend fun backupNow(): BackupSnapshotInfo {
            val snapshot = BackupSnapshotInfo(
                remoteFileId = "file-1",
                modifiedAtEpochMillis = 1_766_361_600_000L,
                sizeBytes = 24_576L
            )
            _state.update {
                it.copy(
                    lastLocalBackupAtEpochMillis = snapshot.modifiedAtEpochMillis,
                    latestRemoteBackup = snapshot,
                    lastErrorMessage = null
                )
            }
            return snapshot
        }

        override suspend fun restoreLatestBackup(): BackupRestoreResult {
            onRestore?.invoke()
            val snapshot = _state.value.latestRemoteBackup ?: BackupSnapshotInfo("file-1", 1_766_361_600_000L, 24_576L)
            return BackupRestoreResult(snapshot, 1_766_361_700_000L)
        }

        override fun clearError() {
            _state.update { it.copy(lastErrorMessage = null) }
        }
    }
}
