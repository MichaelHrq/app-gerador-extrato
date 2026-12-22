package com.michaelhrq.geradorextrato.backup.impl

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.michaelhrq.geradorextrato.backup.DriveBackupContract
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/**
 * Calcula o atraso inicial até a próxima meia-noite local (`00:00`) no fuso de [now].
 * Garante no mínimo 1 minuto para evitar disparos imediatos ou negativos na virada do dia.
 */
internal fun computeInitialDelayUntilNextMidnight(now: ZonedDateTime): Duration {
    val nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
    val delay = Duration.between(now, nextMidnight)
    return if (delay.toMinutes() < 1L) Duration.ofMinutes(1) else delay
}

internal interface DailyBackupScheduler {
    fun scheduleDaily(replaceExisting: Boolean)
    fun cancel()
}

internal class WorkManagerDailyBackupScheduler(
    private val context: Context,
    private val nowProvider: () -> ZonedDateTime = { ZonedDateTime.now() }
) : DailyBackupScheduler {

    override fun scheduleDaily(replaceExisting: Boolean) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val initialDelay = computeInitialDelayUntilNextMidnight(nowProvider())
        val request = PeriodicWorkRequestBuilder<DailyDriveBackupWorker>(24, TimeUnit.HOURS)
            .setConstraints(constraints)
            .setInitialDelay(initialDelay.toMillis(), TimeUnit.MILLISECONDS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .build()

        val policy = if (replaceExisting) {
            ExistingPeriodicWorkPolicy.UPDATE
        } else {
            ExistingPeriodicWorkPolicy.KEEP
        }

        WorkManager.getInstance(context.applicationContext)
            .enqueueUniquePeriodicWork(
                DriveBackupContract.UNIQUE_PERIODIC_WORK_NAME,
                policy,
                request
            )
    }

    override fun cancel() {
        WorkManager.getInstance(context.applicationContext)
            .cancelUniqueWork(DriveBackupContract.UNIQUE_PERIODIC_WORK_NAME)
    }
}
