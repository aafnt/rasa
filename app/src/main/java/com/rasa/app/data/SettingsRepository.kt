package com.rasa.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class AutoBackupConfig(
    val enabled: Boolean = false,
    /** ۱ = روزانه، ۷ = هفتگی */
    val intervalDays: Int = 7,
    val folderUri: String? = null,
    val lastStatus: String = "",
    val lastSuccessAt: Long = 0
)

private val Context.rasaDataStore: DataStore<Preferences> by preferencesDataStore(name = "rasa_settings")

/** تنظیمات مخصوص همین دستگاه (تم، انیمیشن، پشتیبان خودکار) در DataStore */
class SettingsRepository(private val context: Context) {
    private val store get() = context.rasaDataStore

    private object K {
        val theme = stringPreferencesKey("theme_mode")
        val reduceMotion = booleanPreferencesKey("reduce_motion")
        val abEnabled = booleanPreferencesKey("auto_backup_enabled")
        val abInterval = intPreferencesKey("auto_backup_interval_days")
        val abFolder = stringPreferencesKey("auto_backup_folder")
        val abStatus = stringPreferencesKey("auto_backup_status")
        val abLast = longPreferencesKey("auto_backup_last_success")
    }

    val themeMode: Flow<ThemeMode> = store.data.map { p ->
        runCatching { ThemeMode.valueOf(p[K.theme] ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM)
    }
    val reduceMotion: Flow<Boolean> = store.data.map { it[K.reduceMotion] ?: false }
    val autoBackup: Flow<AutoBackupConfig> = store.data.map { p ->
        AutoBackupConfig(
            enabled = p[K.abEnabled] ?: false,
            intervalDays = p[K.abInterval] ?: 7,
            folderUri = p[K.abFolder],
            lastStatus = p[K.abStatus] ?: "",
            lastSuccessAt = p[K.abLast] ?: 0
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) { store.edit { it[K.theme] = mode.name } }
    suspend fun setReduceMotion(v: Boolean) { store.edit { it[K.reduceMotion] = v } }
    suspend fun setAutoBackupEnabled(v: Boolean) { store.edit { it[K.abEnabled] = v } }
    suspend fun setAutoBackupInterval(days: Int) { store.edit { it[K.abInterval] = days } }
    suspend fun setAutoBackupFolder(uri: String?) {
        store.edit { if (uri == null) it.remove(K.abFolder) else it[K.abFolder] = uri }
    }
    suspend fun recordBackupResult(status: String, success: Boolean, at: Long) {
        store.edit {
            it[K.abStatus] = status
            if (success) it[K.abLast] = at
        }
    }
}
