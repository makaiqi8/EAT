package com.mashangkaifan.eat.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

val Context.userPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(name = "user_preferences")

class UserPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    private val themeKey = longPreferencesKey("theme_color")
    private val kitchenKey = stringPreferencesKey("current_kitchen_id")

    val themeColor: Flow<Long> = dataStore.data.map { it[themeKey] ?: 0xFFC84C35 }
    val currentKitchenId: Flow<String> = dataStore.data.map { it[kitchenKey] ?: "kitchen-family" }

    suspend fun setThemeColor(color: Long) {
        dataStore.updateData { preferences ->
            preferences.toMutablePreferences().also { it[themeKey] = color }
        }
    }

    suspend fun setCurrentKitchenId(id: String) {
        dataStore.updateData { preferences ->
            preferences.toMutablePreferences().also { it[kitchenKey] = id }
        }
    }

    suspend fun clearCurrentKitchenId() {
        dataStore.updateData { preferences ->
            preferences.toMutablePreferences().also { it[kitchenKey] = "" }
        }
    }
}
