package com.rasa.app.data

import androidx.room.withTransaction
import com.rasa.app.core.common.DateUtils
import com.rasa.app.core.database.RasaDatabase
import com.rasa.app.core.database.entity.*
import kotlinx.coroutines.flow.Flow

/** ثبت روزانه عادت‌ها و شاخص‌ها */
class EntryRepository(private val db: RasaDatabase) {
    private val dao = db.entryDao()

    fun observeHabitEntries(periodId: Long, from: Long, to: Long): Flow<List<DailyHabitEntry>> =
        dao.observeHabitEntries(periodId, from, to)

    fun observeMetricEntries(periodId: Long, from: Long, to: Long): Flow<List<DailyMetricEntry>> =
        dao.observeMetricEntries(periodId, from, to)

    fun observeEntryCauses(): Flow<List<HabitEntryCause>> = dao.observeAllEntryCauses()

    suspend fun habitEntriesOfDay(habitId: Long, periodId: Long, date: Long) = dao.getHabitEntriesOfDay(habitId, periodId, date)
    suspend fun metricEntriesOfDay(metricId: Long, periodId: Long, date: Long) = dao.getMetricEntriesOfDay(metricId, periodId, date)

    suspend fun causeIdsOf(entryId: Long): Set<Long> =
        dao.getEntryCauses(listOf(entryId)).map { it.causeId }.toSet()

    /**
     * ذخیره یک ثبت عادت. اگر [singlePerDay] درست باشد و برای آن روز ثبتی وجود داشته باشد،
     * همان ثبت جایگزین می‌شود (تکراری ناخواسته ایجاد نمی‌شود).
     */
    suspend fun saveHabitEntry(entry: DailyHabitEntry, causeIds: Set<Long>, singlePerDay: Boolean): Long =
        db.withTransaction {
            val now = DateUtils.nowMillis()
            var e = entry
            if (singlePerDay && e.id == 0L) {
                val existing = dao.getHabitEntriesOfDay(e.habitId, e.periodId, e.date)
                if (existing.isNotEmpty()) {
                    val keep = existing.first()
                    existing.drop(1).forEach { dao.deleteHabitEntry(it.id) }
                    e = e.copy(id = keep.id, createdAt = keep.createdAt)
                }
            }
            val id = if (e.id == 0L) {
                dao.insertHabitEntry(e.copy(createdAt = now, updatedAt = now))
            } else {
                dao.updateHabitEntry(e.copy(updatedAt = now)); e.id
            }
            dao.deleteEntryCauses(id)
            if (causeIds.isNotEmpty()) dao.insertEntryCauses(causeIds.map { HabitEntryCause(id, it) })
            id
        }

    suspend fun deleteHabitEntry(id: Long) = dao.deleteHabitEntry(id)
    suspend fun clearHabitDay(habitId: Long, periodId: Long, date: Long) = dao.clearHabitDay(habitId, periodId, date)

    /** چرخه ضربه روی سلول بولی: ثبت‌نشده ← انجام شد ← انجام نشد ← ثبت‌نشده */
    suspend fun cycleBoolean(habitId: Long, periodId: Long, date: Long) {
        val cur = dao.getHabitEntriesOfDay(habitId, periodId, date).firstOrNull()
        when {
            cur == null -> saveHabitEntry(
                DailyHabitEntry(habitId = habitId, periodId = periodId, date = date, status = EntryStatus.DONE),
                emptySet(), true
            )
            cur.status == EntryStatus.DONE -> saveHabitEntry(
                cur.copy(status = EntryStatus.NOT_DONE), causeIdsOf(cur.id), true
            )
            else -> clearHabitDay(habitId, periodId, date)
        }
    }

    /** افزودن مقدار سریع (مثلاً +۱ برای نوع تعداد) */
    suspend fun addQuickValue(habit: Habit, periodId: Long, date: Long, delta: Double) {
        if (habit.multiplePerDay) {
            if (delta > 0) saveHabitEntry(
                DailyHabitEntry(habitId = habit.id, periodId = periodId, date = date, valueNumber = delta), emptySet(), false
            )
            return
        }
        val cur = dao.getHabitEntriesOfDay(habit.id, periodId, date).firstOrNull()
        val newVal = ((cur?.valueNumber ?: 0.0) + delta).coerceAtLeast(0.0)
        if (cur == null) {
            saveHabitEntry(DailyHabitEntry(habitId = habit.id, periodId = periodId, date = date, valueNumber = newVal), emptySet(), true)
        } else {
            saveHabitEntry(cur.copy(valueNumber = newVal, status = EntryStatus.DONE), causeIdsOf(cur.id), true)
        }
    }

    suspend fun saveMetricEntry(entry: DailyMetricEntry, metric: MetricDefinition): Long = db.withTransaction {
        val single = !metric.multiplePerDay
        val now = DateUtils.nowMillis()
        var e = entry.copy(recordedAt = if (entry.recordedAt == 0L) now else entry.recordedAt)
        val existing = dao.getMetricEntriesOfDay(e.metricId, e.periodId, e.date)
        if (single && e.id == 0L && existing.isNotEmpty()) {
            val keep = existing.first()
            existing.drop(1).forEach { dao.deleteMetricEntry(it.id) }
            e = e.copy(id = keep.id)
        }
        if (e.id == 0L && metric.multiplePerDay && metric.maxEntriesPerDay > 0) {
            require(existing.size < metric.maxEntriesPerDay) { "حداکثر تعداد ثبت در روز برای این شاخص پر شده است" }
        }
        validateValue(metric, e)
        if (e.id == 0L) dao.insertMetricEntry(e) else { dao.updateMetricEntry(e); e.id }
    }

    private fun validateValue(m: MetricDefinition, e: DailyMetricEntry) {
        val v = e.valueNumber ?: return
        if (m.type == MetricType.CHOICE || m.type == MetricType.TEXT) return
        m.minValue?.let { require(v >= it) { "مقدار نباید کمتر از حداقل مجاز باشد" } }
        m.maxValue?.let { require(v <= it) { "مقدار نباید بیشتر از حداکثر مجاز باشد" } }
    }

    suspend fun deleteMetricEntry(id: Long) = dao.deleteMetricEntry(id)
    suspend fun clearMetricDay(metricId: Long, periodId: Long, date: Long) = dao.clearMetricDay(metricId, periodId, date)
}
