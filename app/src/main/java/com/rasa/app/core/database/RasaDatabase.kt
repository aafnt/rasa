package com.rasa.app.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import com.rasa.app.core.database.dao.*
import com.rasa.app.core.database.entity.*

@Database(
    entities = [
        TrackingPeriod::class, HabitCategory::class, Habit::class, MetricDefinition::class,
        DailyHabitEntry::class, DailyMetricEntry::class, Cause::class, Event::class,
        EventCause::class, HabitEntryCause::class, EventLink::class, EventTag::class,
        WeeklyReview::class, AppPreference::class, PeriodItem::class
    ],
    version = RasaDatabase.VERSION,
    exportSchema = true
)
abstract class RasaDatabase : RoomDatabase() {
    abstract fun periodDao(): PeriodDao
    abstract fun habitDao(): HabitDao
    abstract fun metricDao(): MetricDao
    abstract fun entryDao(): EntryDao
    abstract fun journalDao(): JournalDao
    abstract fun reviewDao(): ReviewDao
    abstract fun preferenceDao(): PreferenceDao
    abstract fun backupDao(): BackupDao

    companion object {
        const val VERSION = 1
        const val FILE_NAME = "rasa.db"

        fun build(context: Context): RasaDatabase =
            Room.databaseBuilder(context.applicationContext, RasaDatabase::class.java, FILE_NAME)
                .addMigrations(*Migrations.ALL)
                .build()
    }
}

/**
 * مهاجرت‌های Room. هنگام تغییر ساختار: VERSION را افزایش دهید، یک Migration اضافه کنید
 * و فایل schemas/<version>.json را در مخزن نگه دارید. fallbackToDestructiveMigration عمداً استفاده نشده است.
 */
object Migrations {
    val ALL: Array<Migration> = arrayOf(
        // نسخه ۱ نسخه نخست است؛ هنوز مهاجرتی لازم نیست.
        // نمونه: object : Migration(1, 2) { override fun migrate(db: SupportSQLiteDatabase) { ... } }
    )
}
