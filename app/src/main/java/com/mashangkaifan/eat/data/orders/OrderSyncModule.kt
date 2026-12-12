package com.mashangkaifan.eat.data.orders

import android.content.Context
import androidx.work.WorkManager
import com.mashangkaifan.eat.data.auth.SessionStore
import com.mashangkaifan.eat.data.local.EatDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object OrderSyncModule {
    @Provides
    @Singleton
    fun provideWorkManager(@ApplicationContext context: Context): WorkManager = WorkManager.getInstance(context)

    @Provides
    @Singleton
    fun provideOrderSyncScheduler(workManager: WorkManager): OrderSyncScheduler = WorkManagerOrderSyncScheduler(workManager)

    @Provides
    @Singleton
    fun provideOrderSyncProcessor(database: EatDatabase, sessionStore: SessionStore, kitchenApi: KitchenApi): OrderSyncProcessor =
        OrderSyncProcessor(database, sessionStore, kitchenApi)
}
