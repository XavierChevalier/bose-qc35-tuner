package io.github.xavierchevalier.qc35tuner.widget

import android.content.Context
import android.os.Build
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import io.github.xavierchevalier.qc35tuner.container
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel

/** Reacts to a tap on the widget. Android leaves it 10 seconds, less than a slow connection: a worker takes over. */
class SelectLevelAction : ActionCallback {

    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val level = levelNamed(parameters[LEVEL]) ?: return
        context.container.controller.announce(level)
        SelectLevelWorker.enqueue(context, level)
    }

    companion object {
        val LEVEL = ActionParameters.Key<String>("level")
    }
}

/** Applies a level while the app is in the background. */
class SelectLevelWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        val controller = applicationContext.container.controller
        val level = levelNamed(inputData.getString(LEVEL)) ?: return Result.failure()
        // Android interrupted a previous run: the tap is old, and changing the level now would surprise the user.
        if (runAttemptCount > 0) controller.refresh() else controller.select(level)
        return Result.success()
    }

    companion object {
        const val UNIQUE_NAME = "select-level"
        const val LEVEL = "level"

        /** The last tap wins. */
        fun enqueue(context: Context, level: NoiseLevel) {
            val request = OneTimeWorkRequestBuilder<SelectLevelWorker>()
                .setInputData(workDataOf(LEVEL to level.name))
                .apply {
                    // Before Android 12, expedited work would flash a notification at each tap.
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    }
                }
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(UNIQUE_NAME, ExistingWorkPolicy.REPLACE, request)
        }
    }
}

private fun levelNamed(name: String?): NoiseLevel? = NoiseLevel.entries.firstOrNull { it.name == name }
