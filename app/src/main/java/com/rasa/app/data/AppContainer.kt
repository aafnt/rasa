package com.rasa.app.data

import android.content.Context
import com.rasa.app.core.database.RasaDatabase
import com.rasa.app.data.backup.BackupManager

/** ساده‌ترین شکل تزریق وابستگی: یک ظرف که با Application زنده است */
class AppContainer(context: Context, val db: RasaDatabase = RasaDatabase.build(context)) {
    val settings = SettingsRepository(context)
    val prefs = PrefRepository(db)
    val periods = PeriodRepository(db, prefs)
    val habits = HabitRepository(db)
    val metrics = MetricRepository(db)
    val entries = EntryRepository(db)
    val journal = JournalRepository(db)
    val reviews = ReviewRepository(db)
    val reports = ReportRepository(db, periods, journal)
    val backup = BackupManager(context, db)
}
