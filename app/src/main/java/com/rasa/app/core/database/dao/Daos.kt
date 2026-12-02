package com.rasa.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.rasa.app.core.database.entity.*
import kotlinx.coroutines.flow.Flow

@Dao
interface PeriodDao {
    @Query("SELECT * FROM tracking_periods ORDER BY startDate DESC, id DESC")
    fun observeAll(): Flow<List<TrackingPeriod>>

    @Query("SELECT * FROM tracking_periods ORDER BY startDate DESC, id DESC")
    suspend fun getAll(): List<TrackingPeriod>

    @Query("SELECT * FROM tracking_periods WHERE id = :id")
    suspend fun getById(id: Long): TrackingPeriod?

    @Insert suspend fun insert(period: TrackingPeriod): Long
    @Update suspend fun update(period: TrackingPeriod)
    @Query("DELETE FROM tracking_periods WHERE id = :id") suspend fun delete(id: Long)

    @Query("SELECT * FROM period_items WHERE periodId = :periodId")
    suspend fun getItems(periodId: Long): List<PeriodItem>

    @Query("SELECT * FROM period_items")
    fun observeAllItems(): Flow<List<PeriodItem>>

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertItems(items: List<PeriodItem>)
    @Query("DELETE FROM period_items WHERE periodId = :periodId") suspend fun deleteItems(periodId: Long)
}

@Dao
interface HabitDao {
    @Query("SELECT * FROM habits ORDER BY sortOrder, id")
    fun observeHabits(): Flow<List<Habit>>

    @Query("SELECT * FROM habits ORDER BY sortOrder, id")
    suspend fun getHabits(): List<Habit>

    @Query("SELECT * FROM habits WHERE id = :id")
    suspend fun getHabit(id: Long): Habit?

    @Query("SELECT * FROM habits WHERE id = :id")
    fun observeHabit(id: Long): Flow<Habit?>

    @Insert suspend fun insertHabit(habit: Habit): Long
    @Update suspend fun updateHabit(habit: Habit)
    @Query("DELETE FROM habits WHERE id = :id") suspend fun deleteHabit(id: Long)

    @Query("SELECT * FROM habit_categories ORDER BY sortOrder, id")
    fun observeCategories(): Flow<List<HabitCategory>>

    @Query("SELECT * FROM habit_categories ORDER BY sortOrder, id")
    suspend fun getCategories(): List<HabitCategory>

    @Insert suspend fun insertCategory(c: HabitCategory): Long
    @Update suspend fun updateCategory(c: HabitCategory)
    @Query("DELETE FROM habit_categories WHERE id = :id") suspend fun deleteCategory(id: Long)
}

@Dao
interface MetricDao {
    @Query("SELECT * FROM metric_definitions ORDER BY sortOrder, id")
    fun observeMetrics(): Flow<List<MetricDefinition>>

    @Query("SELECT * FROM metric_definitions ORDER BY sortOrder, id")
    suspend fun getMetrics(): List<MetricDefinition>

    @Query("SELECT * FROM metric_definitions WHERE id = :id")
    suspend fun getMetric(id: Long): MetricDefinition?

    @Insert suspend fun insert(m: MetricDefinition): Long
    @Update suspend fun update(m: MetricDefinition)
    @Query("DELETE FROM metric_definitions WHERE id = :id") suspend fun delete(id: Long)
}

@Dao
interface EntryDao {
    // ---- عادت‌ها
    @Query("SELECT * FROM daily_habit_entries WHERE periodId = :periodId AND date BETWEEN :from AND :to ORDER BY date, id")
    fun observeHabitEntries(periodId: Long, from: Long, to: Long): Flow<List<DailyHabitEntry>>

    @Query("SELECT * FROM daily_habit_entries WHERE periodId = :periodId ORDER BY date, id")
    suspend fun getHabitEntriesOfPeriod(periodId: Long): List<DailyHabitEntry>

    @Query("SELECT * FROM daily_habit_entries WHERE habitId = :habitId AND periodId = :periodId AND date = :date ORDER BY id")
    suspend fun getHabitEntriesOfDay(habitId: Long, periodId: Long, date: Long): List<DailyHabitEntry>

    @Query("SELECT * FROM daily_habit_entries WHERE id = :id")
    suspend fun getHabitEntry(id: Long): DailyHabitEntry?

    @Insert suspend fun insertHabitEntry(e: DailyHabitEntry): Long
    @Update suspend fun updateHabitEntry(e: DailyHabitEntry)
    @Query("DELETE FROM daily_habit_entries WHERE id = :id") suspend fun deleteHabitEntry(id: Long)
    @Query("DELETE FROM daily_habit_entries WHERE habitId = :habitId AND periodId = :periodId AND date = :date")
    suspend fun clearHabitDay(habitId: Long, periodId: Long, date: Long)

    // ---- علت‌های ثبت عادت
    @Query("SELECT * FROM habit_entry_causes WHERE entryId IN (:entryIds)")
    suspend fun getEntryCauses(entryIds: List<Long>): List<HabitEntryCause>

    @Query("SELECT * FROM habit_entry_causes")
    fun observeAllEntryCauses(): Flow<List<HabitEntryCause>>

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertEntryCauses(items: List<HabitEntryCause>)
    @Query("DELETE FROM habit_entry_causes WHERE entryId = :entryId") suspend fun deleteEntryCauses(entryId: Long)

    // ---- شاخص‌ها
    @Query("SELECT * FROM daily_metric_entries WHERE periodId = :periodId AND date BETWEEN :from AND :to ORDER BY date, recordedAt, id")
    fun observeMetricEntries(periodId: Long, from: Long, to: Long): Flow<List<DailyMetricEntry>>

    @Query("SELECT * FROM daily_metric_entries WHERE periodId = :periodId ORDER BY date, recordedAt, id")
    suspend fun getMetricEntriesOfPeriod(periodId: Long): List<DailyMetricEntry>

    @Query("SELECT * FROM daily_metric_entries WHERE metricId = :metricId AND periodId = :periodId AND date = :date ORDER BY recordedAt, id")
    suspend fun getMetricEntriesOfDay(metricId: Long, periodId: Long, date: Long): List<DailyMetricEntry>

    @Insert suspend fun insertMetricEntry(e: DailyMetricEntry): Long
    @Update suspend fun updateMetricEntry(e: DailyMetricEntry)
    @Query("DELETE FROM daily_metric_entries WHERE id = :id") suspend fun deleteMetricEntry(id: Long)
    @Query("DELETE FROM daily_metric_entries WHERE metricId = :metricId AND periodId = :periodId AND date = :date")
    suspend fun clearMetricDay(metricId: Long, periodId: Long, date: Long)
}

@Dao
interface JournalDao {
    @Query("SELECT * FROM events ORDER BY dateTime DESC, id DESC")
    fun observeEvents(): Flow<List<Event>>

    @Query("SELECT * FROM events WHERE date BETWEEN :from AND :to ORDER BY dateTime, id")
    suspend fun getEventsInRange(from: Long, to: Long): List<Event>

    @Query("SELECT * FROM events WHERE id = :id")
    suspend fun getEvent(id: Long): Event?

    @Insert suspend fun insertEvent(e: Event): Long
    @Update suspend fun updateEvent(e: Event)
    @Query("DELETE FROM events WHERE id = :id") suspend fun deleteEvent(id: Long)

    @Query("SELECT * FROM causes ORDER BY name")
    fun observeCauses(): Flow<List<Cause>>

    @Query("SELECT * FROM causes ORDER BY name")
    suspend fun getCauses(): List<Cause>

    @Query("SELECT * FROM causes WHERE name = :name LIMIT 1")
    suspend fun findCause(name: String): Cause?

    @Insert suspend fun insertCause(c: Cause): Long
    @Update suspend fun updateCause(c: Cause)
    @Query("DELETE FROM causes WHERE id = :id") suspend fun deleteCause(id: Long)

    @Query("SELECT * FROM event_causes") fun observeEventCauses(): Flow<List<EventCause>>
    @Query("SELECT * FROM event_causes") suspend fun getEventCauses(): List<EventCause>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertEventCauses(items: List<EventCause>)
    @Query("DELETE FROM event_causes WHERE eventId = :eventId") suspend fun deleteEventCauses(eventId: Long)

    @Query("SELECT * FROM event_links") fun observeLinks(): Flow<List<EventLink>>
    @Query("SELECT * FROM event_links") suspend fun getLinks(): List<EventLink>
    @Insert suspend fun insertLinks(items: List<EventLink>)
    @Query("DELETE FROM event_links WHERE eventId = :eventId") suspend fun deleteLinks(eventId: Long)

    @Query("SELECT * FROM event_tags") fun observeTags(): Flow<List<EventTag>>
    @Query("SELECT * FROM event_tags") suspend fun getTags(): List<EventTag>
    @Insert suspend fun insertTags(items: List<EventTag>)
    @Query("DELETE FROM event_tags WHERE eventId = :eventId") suspend fun deleteTags(eventId: Long)
}

@Dao
interface ReviewDao {
    @Query("SELECT * FROM weekly_reviews WHERE periodId = :periodId AND weekStartDate = :weekStart LIMIT 1")
    suspend fun get(periodId: Long, weekStart: Long): WeeklyReview?

    @Query("SELECT * FROM weekly_reviews WHERE periodId = :periodId ORDER BY weekStartDate")
    suspend fun getForPeriod(periodId: Long): List<WeeklyReview>

    @Insert suspend fun insert(r: WeeklyReview): Long
    @Update suspend fun update(r: WeeklyReview)
    @Query("DELETE FROM weekly_reviews WHERE id = :id") suspend fun delete(id: Long)
}

@Dao
interface PreferenceDao {
    @Query("SELECT value FROM app_preferences WHERE `key` = :key")
    suspend fun get(key: String): String?

    @Query("SELECT * FROM app_preferences")
    fun observeAll(): Flow<List<AppPreference>>

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(p: AppPreference)
    @Query("DELETE FROM app_preferences WHERE `key` = :key") suspend fun remove(key: String)
}

/** عملیات کامل برای پشتیبان‌گیری و بازیابی */
@Dao
interface BackupDao {
    @Query("SELECT * FROM tracking_periods") suspend fun periods(): List<TrackingPeriod>
    @Query("SELECT * FROM habit_categories") suspend fun categories(): List<HabitCategory>
    @Query("SELECT * FROM habits") suspend fun habits(): List<Habit>
    @Query("SELECT * FROM metric_definitions") suspend fun metrics(): List<MetricDefinition>
    @Query("SELECT * FROM daily_habit_entries") suspend fun habitEntries(): List<DailyHabitEntry>
    @Query("SELECT * FROM daily_metric_entries") suspend fun metricEntries(): List<DailyMetricEntry>
    @Query("SELECT * FROM causes") suspend fun causes(): List<Cause>
    @Query("SELECT * FROM events") suspend fun events(): List<Event>
    @Query("SELECT * FROM event_causes") suspend fun eventCauses(): List<EventCause>
    @Query("SELECT * FROM habit_entry_causes") suspend fun habitEntryCauses(): List<HabitEntryCause>
    @Query("SELECT * FROM event_links") suspend fun eventLinks(): List<EventLink>
    @Query("SELECT * FROM event_tags") suspend fun eventTags(): List<EventTag>
    @Query("SELECT * FROM weekly_reviews") suspend fun weeklyReviews(): List<WeeklyReview>
    @Query("SELECT * FROM app_preferences") suspend fun preferences(): List<AppPreference>
    @Query("SELECT * FROM period_items") suspend fun periodItems(): List<PeriodItem>

    @Query("DELETE FROM tracking_periods") suspend fun clearPeriods()
    @Query("DELETE FROM habit_categories") suspend fun clearCategories()
    @Query("DELETE FROM habits") suspend fun clearHabits()
    @Query("DELETE FROM metric_definitions") suspend fun clearMetrics()
    @Query("DELETE FROM causes") suspend fun clearCauses()
    @Query("DELETE FROM events") suspend fun clearEvents()
    @Query("DELETE FROM app_preferences") suspend fun clearPreferences()

    @Insert suspend fun putPeriods(l: List<TrackingPeriod>)
    @Insert suspend fun putCategories(l: List<HabitCategory>)
    @Insert suspend fun putHabits(l: List<Habit>)
    @Insert suspend fun putMetrics(l: List<MetricDefinition>)
    @Insert suspend fun putHabitEntries(l: List<DailyHabitEntry>)
    @Insert suspend fun putMetricEntries(l: List<DailyMetricEntry>)
    @Insert suspend fun putCauses(l: List<Cause>)
    @Insert suspend fun putEvents(l: List<Event>)
    @Insert suspend fun putEventCauses(l: List<EventCause>)
    @Insert suspend fun putHabitEntryCauses(l: List<HabitEntryCause>)
    @Insert suspend fun putEventLinks(l: List<EventLink>)
    @Insert suspend fun putEventTags(l: List<EventTag>)
    @Insert suspend fun putWeeklyReviews(l: List<WeeklyReview>)
    @Insert suspend fun putPreferences(l: List<AppPreference>)
    @Insert suspend fun putPeriodItems(l: List<PeriodItem>)
}
