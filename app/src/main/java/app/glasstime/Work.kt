package app.glasstime

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

class RefreshWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        UsageRepository.refresh(applicationContext)
        WidgetRenderer.updateAll(applicationContext)
        return Result.success()
    }
}

/** Runs just after local midnight: finalises yesterday, starts the new day, resets the widget. */
class MidnightWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        UsageRepository.refresh(applicationContext)
        WidgetRenderer.updateAll(applicationContext)
        Scheduler.scheduleMidnight(applicationContext)
        return Result.success()
    }
}

object Scheduler {
    fun ensure(ctx: Context) {
        val req = PeriodicWorkRequestBuilder<RefreshWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("refresh", ExistingPeriodicWorkPolicy.KEEP, req)
        WorkManager.getInstance(ctx).enqueueUniqueWork("midnight", ExistingWorkPolicy.KEEP, midnightRequest())
    }

    fun scheduleMidnight(ctx: Context) {
        WorkManager.getInstance(ctx).enqueueUniqueWork("midnight", ExistingWorkPolicy.REPLACE, midnightRequest())
    }

    private fun midnightRequest(): OneTimeWorkRequest {
        val now = ZonedDateTime.now()
        val next = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
        val delay = Duration.between(now, next).toMillis() + 3_000
        return OneTimeWorkRequestBuilder<MidnightWorker>().setInitialDelay(delay, TimeUnit.MILLISECONDS).build()
    }
}

/** Boot, app update, clock / timezone / date changes: restore schedules and refresh. */
class SystemEventsReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                Scheduler.ensure(ctx)
                Scheduler.scheduleMidnight(ctx)
                UsageRepository.refresh(ctx)
                WidgetRenderer.updateAll(ctx)
            } finally { pending.finish() }
        }
    }
}
