package com.michaelhrq.geradorextrato.backup

import android.content.Intent
import android.content.IntentSender
import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.error.DomainException.BackupErrorKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Constantes normativas do protocolo de backup criptografado no Google Drive (`appDataFolder`) — v1.2.
 */
object DriveBackupContract {
    /** Escopo restrito exclusivamente à pasta oculta do app no Google Drive (zero acesso aos demais arquivos do usuário). */
    const val DRIVE_APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    const val OPENID_SCOPE = "openid"
    const val EMAIL_SCOPE = "email"

    /** Nome canônico do arquivo criptografado dentro de `spaces=appDataFolder`. */
    const val BACKUP_FILE_NAME = "gerador_extrato_backup.db.enc"
    const val BACKUP_MIME_TYPE = "application/octet-stream"
    const val DRIVE_APPDATA_SPACE = "appDataFolder"

    /** Quantidade máxima de snapshots recentes mantidos na `appDataFolder` (estratégia Create-then-Prune). */
    const val MAX_REMOTE_BACKUPS_RETENTION = 3

    /** Nome único do agendamento diário (~00:00) no `WorkManager`. */
    const val UNIQUE_PERIODIC_WORK_NAME = "gerador_extrato_daily_drive_backup"

    /** Envelope binário AES-256-GCM: `MAGIC (4B "GEBK") + VERSION (1B = 0x01) + SALT (16B) + IV (12B) = 33 bytes` autenticados via AAD. */
    const val ENVELOPE_MAGIC_ASCII = "GEBK"
    const val ENVELOPE_FORMAT_VERSION: Byte = 1
    const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
    const val PBKDF2_ITERATIONS = 120_000
    const val PBKDF2_SALT_BYTES = 16
    const val AES_KEY_BITS = 256
    const val GCM_IV_BYTES = 12
    const val GCM_TAG_BITS = 128
    const val ENVELOPE_HEADER_BYTES = 4 + 1 + PBKDF2_SALT_BYTES + GCM_IV_BYTES
}

/**
 * Identificação pública da conta Google conectada para exibição na tela de Perfil.
 * O identificador `sub` (OpenID) usado na derivação criptográfica permanece restrito à camada interna de dados/backup.
 */
data class GoogleAccountInfo(
    val email: String,
    val displayName: String? = null
)

/**
 * Metadados de um snapshot criptografado armazenado na `appDataFolder` do Google Drive.
 */
data class BackupSnapshotInfo(
    val remoteFileId: String,
    val modifiedAtEpochMillis: Long,
    val sizeBytes: Long
)

/**
 * Operação assíncrona em andamento para bloqueio de botões concorrentes e indicadores de progresso na UI.
 */
enum class BackupOperation {
    CONNECTING,
    DISCONNECTING,
    CHECKING_REMOTE,
    BACKING_UP,
    RESTORING
}

/**
 * Estado reativo observado pela `ProfileScreen` / `ProfileViewModel` (Issue #16).
 *
 * @property connectedAccount Conta Google atualmente vinculada (`null` se desconectado).
 * @property isDailyScheduleActive `true` quando o `PeriodicWorkRequest` diário (~00:00) está ativo no `WorkManager`.
 * @property lastLocalBackupAtEpochMillis Carimbo do último backup concluído por este dispositivo (manual ou automático).
 * @property latestRemoteBackup Metadados do backup mais recente encontrado na `appDataFolder` (permite restaurar em aparelho novo).
 * @property operationInProgress Operação atualmente em execução (`null` quando ocioso).
 * @property lastErrorMessage Mensagem amigável da última falha (manual ou do worker noturno), limpa via [DriveBackupManager.clearError].
 */
data class BackupState(
    val connectedAccount: GoogleAccountInfo? = null,
    val isDailyScheduleActive: Boolean = false,
    val lastLocalBackupAtEpochMillis: Long? = null,
    val latestRemoteBackup: BackupSnapshotInfo? = null,
    val operationInProgress: BackupOperation? = null,
    val lastErrorMessage: String? = null
)

/**
 * Resultado da etapa inicial de autorização Google via `Identity.getAuthorizationClient`.
 */
sealed interface BackupAuthorizationOutcome {
    /** Conta já autorizada silenciosamente no dispositivo; agendamento diário ativado e pronto para uso. */
    data class Authorized(val account: GoogleAccountInfo) : BackupAuthorizationOutcome

    /**
     * O Google Play Services exige consentimento interativo do usuário.
     * A UI deve lançar [intentSender] via `ActivityResultContracts.StartIntentSenderForResult`
     * e encaminhar `(resultCode, data)` para [DriveBackupManager.completeAuthorization].
     */
    data class ConsentRequired(val intentSender: IntentSender) : BackupAuthorizationOutcome
}

/**
 * Resumo retornado após restauração atômica bem-sucedida do banco de dados a partir do Google Drive.
 */
data class BackupRestoreResult(
    val restoredSnapshot: BackupSnapshotInfo,
    val restoredAtEpochMillis: Long
)

/**
 * Contrato entre Back-end (Issue #15) e Front-end (Issue #16) para autenticação Google,
 * agendamento diário às ~00:00 (`WorkManager`), backup criptografado (`AES-256-GCM`) e restauração atômica.
 */
interface DriveBackupManager {

    /** Fluxo reativo com conta conectada, status do agendamento diário, último backup e erros. */
    val state: StateFlow<BackupState>

    /**
     * Inicia a conexão/autorização com o Google (`drive.appdata`, `openid`, `email`).
     * Se necessário consentimento visual, retorna [BackupAuthorizationOutcome.ConsentRequired].
     *
     * @throws DomainException.BackupException em caso de falha de rede ou OAuth não configurado.
     */
    suspend fun beginAuthorization(): BackupAuthorizationOutcome

    /**
     * Conclui o fluxo interativo após o retorno de `StartIntentSenderForResult`,
     * persiste os metadados criptografados da conta, consulta o último backup remoto
     * e ativa o agendamento diário próximo das 00:00 no `WorkManager`.
     *
     * @throws DomainException.BackupException com [BackupErrorKind.CANCELLED] se cancelado pelo usuário.
     */
    suspend fun completeAuthorization(resultCode: Int, data: Intent?): GoogleAccountInfo

    /**
     * Revoga/limpa o estado local da conta conectada e cancela o agendamento periódico no `WorkManager`
     * (preservando os backups já existentes na `appDataFolder` da nuvem).
     */
    suspend fun disconnectAccount()

    /**
     * Consulta na `appDataFolder` o snapshot criptografado mais recente e atualiza [BackupState.latestRemoteBackup].
     *
     * @return [BackupSnapshotInfo] mais recente ou `null` caso ainda não exista backup na conta.
     * @throws DomainException.BackupException em falha de autenticação ou rede.
     */
    suspend fun refreshRemoteBackupInfo(): BackupSnapshotInfo?

    /**
     * Executa imediatamente um snapshot consistente do Room (`wal_checkpoint`), criptografa com `AES-256-GCM`
     * e envia para `appDataFolder` no Google Drive, podando cópias antigas acima de [DriveBackupContract.MAX_REMOTE_BACKUPS_RETENTION].
     *
     * @throws DomainException.BackupException em falha de autenticação, criptografia, banco local ou rede.
     */
    suspend fun backupNow(): BackupSnapshotInfo

    /**
     * Baixa o backup mais recente da `appDataFolder`, valida envelope `AES-256-GCM` + `PRAGMA integrity_check`
     * e restaura os registros de forma atômica no banco local sem fechar a instância ativa do Room.
     *
     * @throws DomainException.BackupException com [BackupErrorKind.NO_BACKUP_FOUND], [BackupErrorKind.CORRUPTED_OR_INVALID_KEY], etc.
     */
    suspend fun restoreLatestBackup(): BackupRestoreResult

    /** Limpa [BackupState.lastErrorMessage] após exibição/dispensa na UI. */
    fun clearError()

    /**
     * Implementação nula padrão usada apenas antes da injeção do contêiner real (#15) ou fake de UI (#16),
     * garantindo compilação independente sem conflitos entre branches.
     */
    object Disabled : DriveBackupManager {
        override val state: StateFlow<BackupState> = MutableStateFlow(BackupState())

        override suspend fun beginAuthorization(): BackupAuthorizationOutcome =
            throw unavailable()

        override suspend fun completeAuthorization(resultCode: Int, data: Intent?): GoogleAccountInfo =
            throw unavailable()

        override suspend fun disconnectAccount() = Unit

        override suspend fun refreshRemoteBackupInfo(): BackupSnapshotInfo? = null

        override suspend fun backupNow(): BackupSnapshotInfo =
            throw unavailable()

        override suspend fun restoreLatestBackup(): BackupRestoreResult =
            throw unavailable()

        override fun clearError() = Unit

        private fun unavailable(): DomainException.BackupException =
            DomainException.BackupException(
                kind = BackupErrorKind.UNAVAILABLE,
                reason = "Serviço de backup no Google Drive não disponível neste ambiente."
            )
    }
}
