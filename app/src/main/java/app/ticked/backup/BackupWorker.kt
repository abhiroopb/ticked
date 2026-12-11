package app.ticked.backup

import android.content.Context
import android.os.Build
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.ticked.data.Codec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/**
 * Uploads the saved lists to Dropbox. [schedule] runs it a couple of minutes after the last change, so a burst of ticks
 * makes one upload; it waits for a connection, so changes made offline go up when the phone is back online, whether or
 * not Ticked is open. Only "no connection" and "Dropbox is busy" are retried; anything else stops and says why.
 */
class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val ctx = applicationContext
        if (!DropboxBackup.isConnected(ctx)) return@withContext Result.success()
        val manual = inputData.getBoolean(KEY_MANUAL, false)
        if (DropboxBackup.isPaused(ctx) && !manual) return@withContext Result.success()
        val file = File(ctx.filesDir, "ticked.json")
        if (!file.exists()) return@withContext Result.success()
        val text = file.readText()
        // Never upload something that is not a readable backup; the last good copy stays in Dropbox.
        if (runCatching { Codec.decode(text) }.isFailure) {
            DropboxBackup.recordError(ctx, Failure("The lists on this phone could not be read, so nothing was uploaded", retry = false))
            return@withContext Result.failure()
        }
        try {
            DropboxBackup.upload(ctx, BackupPlan.fileName(LocalDate.now(), Build.MODEL), text.toByteArray())
            if (manual) DropboxBackup.setPaused(ctx, false)
            Result.success()
        } catch (e: DropboxBackup.CallFailed) {
            val f = e.failure
            when {
                f.signInLost -> { DropboxBackup.markSignInLost(ctx); Result.failure() }
                f.retry && runAttemptCount < MAX_TRIES -> { DropboxBackup.recordError(ctx, f); Result.retry() }
                else -> { DropboxBackup.recordError(ctx, f.copy(retry = false)); Result.failure() }
            }
        } catch (e: Exception) {
            DropboxBackup.recordError(ctx, Failure("Upload failed", retry = false))
            Result.failure()
        }
    }

    companion object {
        private const val NAME = "dropbox-backup"
        private const val KEY_MANUAL = "manual"
        private const val MAX_TRIES = 8

        /** [manual] is Back up now: it runs straight away and also goes up while automatic uploads are paused. */
        fun schedule(context: Context, delayMinutes: Long = 2, manual: Boolean = false) {
            if (!DropboxBackup.isConnected(context)) return
            if (DropboxBackup.isPaused(context) && !manual) return
            val request = OneTimeWorkRequestBuilder<BackupWorker>()
                .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
                .setInputData(workDataOf(KEY_MANUAL to manual))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, ExistingWorkPolicy.REPLACE, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(NAME)
        }
    }
}
