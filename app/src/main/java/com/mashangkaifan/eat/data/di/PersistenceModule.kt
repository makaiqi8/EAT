package com.mashangkaifan.eat.data.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import com.mashangkaifan.eat.data.local.EatDatabase
import com.mashangkaifan.eat.data.local.MIGRATION_1_2
import com.mashangkaifan.eat.data.local.MIGRATION_2_3
import com.mashangkaifan.eat.data.local.MIGRATION_3_4
import com.mashangkaifan.eat.data.local.MIGRATION_4_5
import com.mashangkaifan.eat.data.local.MIGRATION_5_6
import com.mashangkaifan.eat.data.local.MIGRATION_6_7
import com.mashangkaifan.eat.data.userPreferencesDataStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object PersistenceModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): EatDatabase =
        Room.databaseBuilder(context, EatDatabase::class.java, "eat.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
            .build()

    @Provides
    @Singleton
    fun providePreferences(@ApplicationContext context: Context): DataStore<Preferences> =
        context.userPreferencesDataStore
}
