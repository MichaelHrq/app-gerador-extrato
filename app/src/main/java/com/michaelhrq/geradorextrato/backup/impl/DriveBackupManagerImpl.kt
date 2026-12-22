package com.michaelhrq.geradorextrato.backup.impl

import android.content.Intent
import com.michaelhrq.geradorextrato.backup.BackupAuthorizationOutcome
import com.michaelhrq.geradorextrato.backup.BackupOperation
import com.michaelhrq.geradorextrato.backup.BackupRestoreResult
import com.michaelhrq.geradorextrato.backup.BackupSnapshotInfo
import com.michaelhrq.geradorextrato.backup.BackupState
import com.michaelhrq.geradorextrato.backup.DriveBackupContract
import com.michaelhrq.geradorextrato.backup.DriveBackupManager
import com.michaelhrq.geradorextrato.backup.GoogleAccountInfo
import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.error.DomainException.BackupErrorKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Implementação concreta de [DriveBackupManager]: coordena autenticação Google (`drive.appdata`),
 * snapshot consistente do Room, criptografia `AES-256-GCM` (`GEBK` v1), upload *Create-then-Prune*,
 * restauração transacional in-place e agendamento diário (~00:00) via `WorkManager`.
 */
internal class DriveBackupManagerImpl(
    private val authProvider: GoogleAuthProvider,
    private val remoteClient: DriveRemoteClient,
    private val metadataStore: BackupMetadataStore,
    private val databaseEngine: DatabaseBackupEngine,
    private val scheduler: DailyBackupScheduler,
    private val nowMillis: () -> Long = System::currentTimeMillis
) : DriveBackupManager {

    private val backupMutex = Mutex()
    private val _state: MutableStateFlow<BackupState>
    override val state: StateFlow<BackupState>

    init {
        val stored = metadataStore.read()
        val connected = if (!stored.accountSub.isNullOrBlank() && !stored.email.isNullOrBlank()) {
            GoogleAccountInfo(email = stored.email, displayName = stored.displayName)
        } else {
            null
        }
        val scheduled = if (connected != null) {
            runCatching {
                scheduler.scheduleDaily(replaceExisting = false)
                true
            }.getOrDefault(false)
        } else {
            false
        }
        _state = MutableStateFlow(
            BackupState(
                connectedAccount = connected,
                isDailyScheduleActive = scheduled,
                lastLocalBackupAtEpochMillis = stored.lastLocalBackupAtEpochMillis,
                latestRemoteBackup = null,
                operationInProgress = null,
                lastErrorMessage = stored.lastErrorMessage
            )
        )
        state = _state.asStateFlow()
    }

    override suspend fun beginAuthorization(): BackupAuthorizationOutcome = backupMutex.withLock {
        setOperation(BackupOperation.CONNECTING, clearError = true)
        try {
            when (val grant = authProvider.authorize()) {
                is AuthGrant.NeedsConsent -> {
                    clearOperation()
                    BackupAuthorizationOutcome.ConsentRequired(grant.intentSender)
                }
                is AuthGrant.Token -> {
                    val account = finalizeConnection(grant.accessToken)
                    BackupAuthorizationOutcome.Authorized(account)
                }
            }
        } catch (e: DomainException.BackupException) {
            recordError(e)
            throw e
        } finally {
            clearOperation()
        }
    }

    override suspend fun completeAuthorization(resultCode: Int, data: Intent?): GoogleAccountInfo =
        backupMutex.withLock {
            setOperation(BackupOperation.CONNECTING, clearError = true)
            try {
                val token = authProvider.parseConsentResult(resultCode, data)
                finalizeConnection(token)
            } catch (e: DomainException.BackupException) {
                recordError(e)
                throw e
            } finally {
                clearOperation()
            }
        }

    override suspend fun disconnectAccount() = backupMutex.withLock {
        setOperation(BackupOperation.DISCONNECTING, clearError = true)
        try {
            runCatching { scheduler.cancel() }
            metadataStore.clearAccount()
            _state.value = BackupState()
        } finally {
            clearOperation()
        }
    }

    override suspend fun refreshRemoteBackupInfo(): BackupSnapshotInfo? = backupMutex.withLock {
        requireConnectedSub()
        setOperation(BackupOperation.CHECKING_REMOTE, clearError = true)
        try {
            val latest = withValidToken { token ->
                remoteClient.listBackups(token).firstOrNull()
            }
            _state.update { it.copy(latestRemoteBackup = latest, lastErrorMessage = null) }
            metadataStore.saveLastError(null)
            latest
        } catch (e: DomainException.BackupException) {
            recordError(e)
            throw e
        } finally {
            clearOperation()
        }
    }

    override suspend fun backupNow(): BackupSnapshotInfo = backupMutex.withLock {
        val accountSub = requireConnectedSub()
        setOperation(BackupOperation.BACKING_UP, clearError = true)
        try {
            val snapshotBytes = databaseEngine.createConsistentSnapshot()
            val encryptedBytes = BackupCrypto.encrypt(snapshotBytes, accountSub)

            val uploaded = withValidToken { token ->
                val created = remoteClient.uploadBackup(token, encryptedBytes)
                // Estratégia Create-then-Prune: só remove excedentes após HTTP 200 do novo backup.
                runCatching {
                    val existing = remoteClient.listBackups(token)
                    val toDelete = existing
                        .drop(DriveBackupContract.MAX_REMOTE_BACKUPS_RETENTION)
                        .filter { it.remoteFileId != created.remoteFileId }
                    for (old in toDelete) {
                        runCatching { remoteClient.deleteFile(token, old.remoteFileId) }
                    }
                }
                created
            }

            val completedAt = nowMillis()
            metadataStore.saveLastLocalBackup(completedAt)
            _state.update {
                it.copy(
                    lastLocalBackupAtEpochMillis = completedAt,
                    latestRemoteBackup = uploaded,
                    lastErrorMessage = null
                )
            }
            uploaded
        } catch (e: DomainException.BackupException) {
            recordError(e)
            throw e
        } finally {
            clearOperation()
        }
    }

    override suspend fun restoreLatestBackup(): BackupRestoreResult = backupMutex.withLock {
        val accountSub = requireConnectedSub()
        setOperation(BackupOperation.RESTORING, clearError = true)
        try {
            val (latest, encryptedBytes) = withValidToken { token ->
                val remoteLatest = remoteClient.listBackups(token).firstOrNull()
                    ?: throw DomainException.BackupException(
                        kind = BackupErrorKind.NO_BACKUP_FOUND,
                        reason = "Nenhum backup encontrado na sua conta Google."
                    )
                val bytes = remoteClient.downloadBackup(token, remoteLatest.remoteFileId)
                remoteLatest to bytes
            }

            val plainBytes = BackupCrypto.decrypt(encryptedBytes, accountSub)
            databaseEngine.restoreFromSnapshot(plainBytes)

            val restoredAt = nowMillis()
            metadataStore.saveLastError(null)
            _state.update {
                it.copy(
                    latestRemoteBackup = latest,
                    lastErrorMessage = null
                )
            }
            BackupRestoreResult(
                restoredSnapshot = latest,
                restoredAtEpochMillis = restoredAt
            )
        } catch (e: DomainException.BackupException) {
            recordError(e)
            throw e
        } finally {
            clearOperation()
        }
    }

    override fun clearError() {
        metadataStore.saveLastError(null)
        _state.update { it.copy(lastErrorMessage = null) }
    }

    private suspend fun finalizeConnection(initialToken: String): GoogleAccountInfo {
        val userInfo = try {
            remoteClient.fetchUserInfo(initialToken)
        } catch (_: UnauthorizedTokenException) {
            authProvider.clearToken(initialToken)
            val refreshed = acquireSilentTokenOrThrow()
            try {
                remoteClient.fetchUserInfo(refreshed)
            } catch (e: UnauthorizedTokenException) {
                throw DomainException.BackupException(
                    kind = BackupErrorKind.AUTH_REQUIRED,
                    reason = "Sessão Google expirada. Conecte sua conta novamente.",
                    cause = e
                )
            }
        }

        metadataStore.saveAccount(
            sub = userInfo.sub,
            email = userInfo.email,
            displayName = userInfo.displayName
        )

        val latestRemote = runCatching {
            withValidToken { token -> remoteClient.listBackups(token).firstOrNull() }
        }.getOrNull()

        scheduler.scheduleDaily(replaceExisting = true)

        val account = GoogleAccountInfo(
            email = userInfo.email,
            displayName = userInfo.displayName
        )
        _state.update {
            it.copy(
                connectedAccount = account,
                isDailyScheduleActive = true,
                latestRemoteBackup = latestRemote,
                lastErrorMessage = null
            )
        }
        return account
    }

    private suspend fun <T> withValidToken(block: suspend (String) -> T): T {
        val token = acquireSilentTokenOrThrow()
        return try {
            block(token)
        } catch (_: UnauthorizedTokenException) {
            authProvider.clearToken(token)
            val refreshed = acquireSilentTokenOrThrow()
            try {
                block(refreshed)
            } catch (e: UnauthorizedTokenException) {
                throw DomainException.BackupException(
                    kind = BackupErrorKind.AUTH_REQUIRED,
                    reason = "Autorização do Google expirou. Reconecte sua conta nas configurações de Perfil.",
                    cause = e
                )
            }
        }
    }

    private suspend fun acquireSilentTokenOrThrow(): String =
        when (val grant = authProvider.authorize()) {
            is AuthGrant.Token -> grant.accessToken
            is AuthGrant.NeedsConsent -> throw DomainException.BackupException(
                kind = BackupErrorKind.AUTH_REQUIRED,
                reason = "Autorização do Google expirou. Reconecte sua conta nas configurações de Perfil."
            )
        }

    private fun requireConnectedSub(): String {
        val sub = metadataStore.read().accountSub?.takeIf { it.isNotBlank() }
        if (sub == null) {
            val err = DomainException.BackupException(
                kind = BackupErrorKind.AUTH_REQUIRED,
                reason = "Conecte sua conta Google nas configurações de Perfil para usar o backup."
            )
            recordError(err)
            throw err
        }
        return sub
    }

    private fun setOperation(op: BackupOperation, clearError: Boolean) {
        _state.update {
            it.copy(
                operationInProgress = op,
                lastErrorMessage = if (clearError) null else it.lastErrorMessage
            )
        }
    }

    private fun clearOperation() {
        _state.update { it.copy(operationInProgress = null) }
    }

    private fun recordError(e: DomainException.BackupException) {
        if (e.kind == BackupErrorKind.CANCELLED) return
        metadataStore.saveLastError(e.message)
        _state.update { it.copy(lastErrorMessage = e.message) }
    }
}
