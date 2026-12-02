package com.rasa.app.data

import com.rasa.app.core.database.RasaDatabase
import com.rasa.app.core.database.entity.AppPreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** تنظیمات داده‌محور که همراه پشتیبان منتقل می‌شوند (جدول AppPreference) */
class PrefRepository(db: RasaDatabase) {
    private val dao = db.preferenceDao()

    fun observe(key: String): Flow<String?> = dao.observeAll().map { l -> l.firstOrNull { it.key == key }?.value }
    suspend fun get(key: String): String? = dao.get(key)
    suspend fun put(key: String, value: String) = dao.put(AppPreference(key, value))
    suspend fun remove(key: String) = dao.remove(key)

    /** مجموعه‌ای از شناسه‌ها یا کلیدها که با ویرگول ذخیره می‌شود */
    fun observeSet(key: String): Flow<Set<String>> = observe(key).map { v ->
        v?.split(',')?.filter { it.isNotBlank() }?.toSet() ?: emptySet()
    }
    suspend fun putSet(key: String, values: Set<String>) = put(key, values.joinToString(","))

    companion object {
        const val SELECTED_PERIOD = "selected_period_id"
        const val HIDDEN_DASHBOARD_CARDS = "hidden_dashboard_cards"
        const val ENERGY_METRIC = "report_default_metrics"
    }
}
