package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.banrDataStore: DataStore<Preferences> by preferencesDataStore(name = "banr_prefs")

class BanrPreferences(private val context: Context) {

    private object Keys {
        val LOCATION_NAME = stringPreferencesKey("location_name")
        val LIVE_ACCESS_TOKEN = stringPreferencesKey("live_access_token")
        val PROVIDER_ACCESS_TOKEN = stringPreferencesKey("provider_access_token")
    }

    suspend fun getLocationName(): String {
        val prefs = context.banrDataStore.data.first()
        return prefs[Keys.LOCATION_NAME].orEmpty().trim()
    }

    suspend fun saveLocationName(name: String) {
        context.banrDataStore.edit { prefs ->
            val trimmed = name.trim()
            if (trimmed.isEmpty()) prefs.remove(Keys.LOCATION_NAME)
            else prefs[Keys.LOCATION_NAME] = trimmed
        }
    }

    suspend fun getLiveAccessToken(): String =
        context.banrDataStore.data.first()[Keys.LIVE_ACCESS_TOKEN].orEmpty()

    suspend fun saveLiveAccessToken(token: String) {
        context.banrDataStore.edit { prefs ->
            if (token.isBlank()) prefs.remove(Keys.LIVE_ACCESS_TOKEN)
            else prefs[Keys.LIVE_ACCESS_TOKEN] = token
        }
    }

    suspend fun getProviderAccessToken(): String =
        context.banrDataStore.data.first()[Keys.PROVIDER_ACCESS_TOKEN].orEmpty()

    suspend fun saveProviderAccessToken(token: String) {
        context.banrDataStore.edit { prefs ->
            if (token.isBlank()) prefs.remove(Keys.PROVIDER_ACCESS_TOKEN)
            else prefs[Keys.PROVIDER_ACCESS_TOKEN] = token
        }
    }
}
