package io.oliverapps.archos.appiconswitcher

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import io.oliverapps.archos.appicon.runtime.AppIcon
import io.oliverapps.archos.appicon.runtime.AppIconManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Represents a single scheduled launcher icon switch managed by [WorkManager].
 */
data class ScheduledIconChange(
    val workId: UUID,
    val icon: AppIcon,
    val scheduledTimeMillis: Long,
    val state: WorkInfo.State
)

/**
 * Background [CoroutineWorker] that switches the launcher icon using the zero-boilerplate
 * [AppIconManager.currentIcon] property when its scheduled delay elapses.
 */
class ScheduledIconWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val targetId = inputData.getString(KEY_ICON_ID) ?: return Result.failure()
        val targetIcon = AppIconManager.icons.firstOrNull { it.id == targetId }
            ?: return Result.failure()

        if (targetIcon.isDefault) {
            AppIconManager.currentIcon = null
        } else {
            AppIconManager.currentIcon = targetIcon
        }
        return Result.success()
    }

    companion object {
        const val WORK_TAG = "archos_scheduled_icon_switch"
        const val KEY_ICON_ID = "target_icon_id"
        private const val TAG_ICON_PREFIX = "icon_id:"
        private const val TAG_TIME_PREFIX = "target_time:"

        /**
         * Enqueues a new [OneTimeWorkRequestBuilder] to switch the app icon to [icon] at [scheduledTimeMillis].
         * Multiple schedules can be queued concurrently without limit.
         */
        fun schedule(
            context: Context,
            icon: AppIcon,
            scheduledTimeMillis: Long
        ): UUID {
            val delayMillis = (scheduledTimeMillis - System.currentTimeMillis()).coerceAtLeast(0L)
            val request = OneTimeWorkRequestBuilder<ScheduledIconWorker>()
                .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
                .setInputData(workDataOf(KEY_ICON_ID to icon.id))
                .addTag(WORK_TAG)
                .addTag("$TAG_ICON_PREFIX${icon.id}")
                .addTag("$TAG_TIME_PREFIX$scheduledTimeMillis")
                .build()

            WorkManager.getInstance(context).enqueue(request)
            return request.id
        }

        /**
         * Cancels a specific scheduled icon switch by its [workId].
         */
        fun cancel(context: Context, workId: UUID) {
            WorkManager.getInstance(context).cancelWorkById(workId)
        }

        /**
         * Observes all active (enqueued/running/blocked) scheduled icon changes, sorted chronologically.
         */
        fun observeScheduledChanges(context: Context): Flow<List<ScheduledIconChange>> {
            return WorkManager.getInstance(context)
                .getWorkInfosByTagFlow(WORK_TAG)
                .map { workInfos ->
                    workInfos.mapNotNull { info ->
                        if (info.state.isFinished) return@mapNotNull null

                        val iconId = info.tags
                            .firstOrNull { it.startsWith(TAG_ICON_PREFIX) }
                            ?.removePrefix(TAG_ICON_PREFIX)
                            ?: return@mapNotNull null

                        val targetTime = info.tags
                            .firstOrNull { it.startsWith(TAG_TIME_PREFIX) }
                            ?.removePrefix(TAG_TIME_PREFIX)
                            ?.toLongOrNull()
                            ?: return@mapNotNull null

                        val icon = AppIconManager.icons.firstOrNull { it.id == iconId }
                            ?: return@mapNotNull null

                        ScheduledIconChange(
                            workId = info.id,
                            icon = icon,
                            scheduledTimeMillis = targetTime,
                            state = info.state
                        )
                    }.sortedBy { it.scheduledTimeMillis }
                }
        }
    }
}
