package com.mashangkaifan.eat.data.orders

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mashangkaifan.eat.data.AccountScope
import dagger.hilt.android.qualifiers.ApplicationContext
import androidx.hilt.work.HiltWorker
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface OrderSyncScheduler {
    fun enqueue(scope: AccountScope)
}

@Singleton
class WorkManagerOrderSyncScheduler @Inject constructor(
    private val workManager: WorkManager,
) : OrderSyncScheduler {
    override fun enqueue(scope: AccountScope) {
        val data = Data.Builder()
            .putString("ownerId", scope.ownerId)
            .putString("kitchenId", scope.kitchenId)
            .putString("gatheringId", scope.gatheringId)
            .build()
        val request = OneTimeWorkRequest.Builder(OrderSyncWorker::class.java)
            .setInputData(data)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        workManager.beginUniqueWork(
            "eat-orders-${scope.ownerId}-${scope.kitchenId}-${scope.gatheringId.ifBlank { "kitchen" }}",
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request,
        ).enqueue()
    }
}

@HiltWorker
class OrderSyncWorker @dagger.assisted.AssistedInject constructor(
    @dagger.assisted.Assisted appContext: Context,
    @dagger.assisted.Assisted workerParams: WorkerParameters,
    private val processor: OrderSyncProcessor,
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val ownerId = inputData.getString("ownerId") ?: return@withContext Result.failure()
        val kitchenId = inputData.getString("kitchenId") ?: return@withContext Result.failure()
        val gatheringId = inputData.getString("gatheringId").orEmpty()
        val completed = processor.processPending(AccountScope(ownerId, kitchenId, gatheringId))
        if (completed) Result.success() else Result.retry()
    }
}
