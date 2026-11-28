package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.myraDataStore: DataStore<Preferences> by preferencesDataStore(name = "myra_prefs")

class LocalPreferencesRepository(private val context: Context) {

    private object Keys {
        val SAF_FOLDER_URI = stringPreferencesKey("saf_folder_uri")
        val AUTO_SPEAK_REPLIES = booleanPreferencesKey("auto_speak_replies")
        val LOCK_SCREEN_WAKE_UI = booleanPreferencesKey("lock_screen_wake_ui")
    }

    val safFolderUri: Flow<String?> = context.myraDataStore.data.map { it[Keys.SAF_FOLDER_URI] }
    val autoSpeakReplies: Flow<Boolean> = context.myraDataStore.data.map { it[Keys.AUTO_SPEAK_REPLIES] ?: true }
    val lockScreenWakeUi: Flow<Boolean> = context.myraDataStore.data.map { it[Keys.LOCK_SCREEN_WAKE_UI] ?: true }

    suspend fun setSafFolderUri(uriString: String?) {
        context.myraDataStore.edit { prefs ->
            if (uriString.isNullOrBlank()) prefs.remove(Keys.SAF_FOLDER_URI)
            else prefs[Keys.SAF_FOLDER_URI] = uriString
        }
    }

    suspend fun setAutoSpeakReplies(enabled: Boolean) {
        context.myraDataStore.edit { it[Keys.AUTO_SPEAK_REPLIES] = enabled }
    }

    suspend fun setLockScreenWakeUi(enabled: Boolean) {
        context.myraDataStore.edit { it[Keys.LOCK_SCREEN_WAKE_UI] = enabled }
    }
}
