package com.rasa.app.data

import com.rasa.app.core.database.RasaDatabase
import com.rasa.app.domain.PeriodData
import com.rasa.app.domain.ReportBuilder
import com.rasa.app.domain.ReportOptions

/** بارگذاری تصویر کامل یک دوره از پایگاه داده و تولید گزارش‌های متنی (کاملاً آفلاین) */
class ReportRepository(
    private val db: RasaDatabase,
    private val periods: PeriodRepository,
    private val journal: JournalRepository
) {
    suspend fun load(periodId: Long): PeriodData? {
        val period = db.periodDao().getById(periodId) ?: return null
        val sel = periods.selection(periodId)
        val entries = db.entryDao().getHabitEntriesOfPeriod(periodId)
        val metricEntries = db.entryDao().getMetricEntriesOfPeriod(periodId)

        val usedHabits = entries.map { it.habitId }.toSet()
        val usedMetrics = metricEntries.map { it.metricId }.toSet()
        val habits = db.habitDao().getHabits().filter { h ->
            val inSel = sel.habitIds == null || h.id in sel.habitIds
            (inSel && !h.isArchived) || h.id in usedHabits
        }
        val metrics = db.metricDao().getMetrics().filter { m ->
            val inSel = sel.metricIds == null || m.id in sel.metricIds
            (inSel && !m.isArchived) || m.id in usedMetrics
        }

        val causeById = db.journalDao().getCauses().associateBy { it.id }
        val entryCauses = HashMap<Long, List<com.rasa.app.core.database.entity.Cause>>()
        entries.map { it.id }.chunked(500).forEach { ids ->
            db.entryDao().getEntryCauses(ids).groupBy { it.entryId }.forEach { (eid, rows) ->
                entryCauses[eid] = rows.mapNotNull { causeById[it.causeId] }
            }
        }
        return PeriodData(
            period = period,
            habits = habits,
            metrics = metrics,
            categories = db.habitDao().getCategories(),
            habitEntries = entries,
            entryCauses = entryCauses,
            metricEntries = metricEntries,
            events = journal.detailsInRange(period.startDate, period.endDate),
            reviews = db.reviewDao().getForPeriod(periodId)
        )
    }

    suspend fun habitReport(periodId: Long, habitId: Long, options: ReportOptions, compareIds: List<Long> = emptyList()): String {
        val data = load(periodId) ?: return "دوره پیدا نشد."
        val others = compareIds.filter { it != periodId }.mapNotNull { load(it) }
        return ReportBuilder().buildHabitReport(data, habitId, options.copy(compareWith = others))
    }

    suspend fun periodReport(periodId: Long, options: ReportOptions, compareIds: List<Long> = emptyList()): String {
        val data = load(periodId) ?: return "دوره پیدا نشد."
        val others = compareIds.filter { it != periodId }.mapNotNull { load(it) }
        return ReportBuilder().buildPeriodReport(data, options.copy(compareWith = others))
    }
}
