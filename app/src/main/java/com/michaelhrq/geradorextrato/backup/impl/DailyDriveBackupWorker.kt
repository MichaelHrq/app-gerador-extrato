package com.michaelhrq.geradorextrato.backup.impl

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.michaelhrq.geradorextrato.di.impl.RoomAppContainerFactory
import com.michaelhrq.geradorextrato.domain.error.DomainException
import com.michaelhrq.geradorextrato.domain.error.DomainException.BackupErrorKind
import kotlinx.coroutines.CancellationException

/**
 * Worker periódico diário (~00:00) executado pelo `WorkManager` com `NetworkType.CONNECTED`.
 * Compartilha o mesmo [DriveBackupManagerImpl] singleton do `RoomAppContainer` para serializar
 * acesso via `Mutex` e atualizar o `StateFlow<BackupState>` em tempo real.
 */
class DailyDriveBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val manager = RoomAppContainerFactory.getOrCreate(applicationContext).driveBackupManager
        if (manager.state.value.connectedAccount == null) {
            return Result.failure()
        }

        return try {
            manager.backupNow()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: DomainException.BackupException) {
            if (e.kind == BackupErrorKind.NETWORK_ERROR && runAttemptCount < MAX_TRANSIENT_RETRIES) {
                Result.retry()
            } else {
                Result.failure()
            }
        } catch (_: Exception) {
            Result.failure()
        }
    }

    private companion object {
        const val MAX_TRANSIENT_RETRIES = 3
    }
}
