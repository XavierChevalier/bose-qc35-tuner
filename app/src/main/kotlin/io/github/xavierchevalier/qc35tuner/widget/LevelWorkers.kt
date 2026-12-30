package io.github.xavierchevalier.qc35tuner.widget

import android.content.Context
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.OneTimeWorkRequest
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import io.github.xavierchevalier.qc35tuner.container
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay

// Talking to the headphones can take longer than Android leaves to a broadcast receiver: workers take over.

/** Applies the level tapped on the widget. */
class SelectLevelWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        val controller = applicationContext.container.controller
        val level = levelNamed(inputData.getString(LEVEL)) ?: return Result.failure()
        // Android interrupted a previous run: the tap is old, and changing the level now would surprise the user.
        if (runAttemptCount > 0) controller.refresh(isExpected = false) else controller.select(level)
        return Result.success()
    }

    companion object {
        const val UNIQUE_NAME = "select-level"
        const val LEVEL = "level"

        /** The last tap wins. */
        fun enqueue(context: Context, level: NoiseLevel) = context.enqueue(
            UNIQUE_NAME,
            ExistingWorkPolicy.REPLACE,
            SelectLevelWorker::class.java,
            workDataOf(LEVEL to level.name)
        )
    }
}

/** Reads the level of headphones that have just connected. */
class ReadLevelWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        // Android is still opening its own channels, for calls and for the playback buttons.
        delay(SETTLING_TIME)
        applicationContext.container.controller.refresh(isExpected = false)
        return Result.success()
    }

    companion object {
        /** Not the one of [SelectLevelWorker]: reading must not cancel what the user asked. */
        const val UNIQUE_NAME = "read-level"
        private val SETTLING_TIME = 2.seconds

        /** Never interrupts a conversation: the headphones would refuse the next one for a moment. */
        fun enqueue(context: Context) =
            context.enqueue(UNIQUE_NAME, ExistingWorkPolicy.KEEP, ReadLevelWorker::class.java, Data.EMPTY)
    }
}

internal fun levelNamed(name: String?): NoiseLevel? = NoiseLevel.entries.firstOrNull { it.name == name }

private fun Context.enqueue(
    name: String,
    policy: ExistingWorkPolicy,
    worker: Class<out ListenableWorker>,
    input: Data
) {
    val request = OneTimeWorkRequest.Builder(worker)
        .setInputData(input)
        .apply {
            // Before Android 12, expedited work would flash a notification.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            }
        }
        .build()
    WorkManager.getInstance(this).enqueueUniqueWork(name, policy, request)
}
