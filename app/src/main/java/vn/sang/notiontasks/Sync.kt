package vn.sang.notiontasks

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** Loads the open tasks from Notion into the store and redraws the widgets. */
object Sync {
    private val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    suspend fun run(context: Context): Result<Int> {
        val store = TaskStore(context)
        if (!store.hasToken) {
            TaskWidget.refreshAll(context)
            return Result.failure(IllegalStateException("Chưa có mã kết nối Notion"))
        }
        val result = withContext(Dispatchers.IO) {
            runCatching { NotionApi.openTasks(store.token, store.databaseId) }
        }
        result
            .onSuccess {
                store.tasks = it
                store.allLoaded = true
                store.lastSync = System.currentTimeMillis()
                store.error = null
            }
            .onFailure { store.error = it.message ?: "Không tải được việc" }
        TaskWidget.refreshAll(context)
        return result.map { it.size }
    }

    /** About every 30 minutes while there is a network. */
    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<SyncWorker>(30, TimeUnit.MINUTES).setConstraints(network).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("notion-sync", ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun now(context: Context) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>().setConstraints(network).build()
        WorkManager.getInstance(context).enqueueUniqueWork("notion-sync-now", ExistingWorkPolicy.REPLACE, request)
    }
}

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        Sync.run(applicationContext)
        return Result.success()
    }
}
