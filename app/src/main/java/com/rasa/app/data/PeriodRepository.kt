package com.rasa.app.data

import androidx.room.withTransaction
import com.rasa.app.core.common.DateUtils
import com.rasa.app.core.database.RasaDatabase
import com.rasa.app.core.database.entity.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** انتخاب موارد یک دوره؛ null یعنی «همه موارد فعال» */
data class PeriodSelection(val habitIds: Set<Long>?, val metricIds: Set<Long>?)

class PeriodRepository(private val db: RasaDatabase, private val prefs: PrefRepository) {
    private val dao = db.periodDao()

    val periods: Flow<List<TrackingPeriod>> = dao.observeAll()

    /** دوره جاری: انتخاب کاربر، وگرنه اولین دوره فعال، وگرنه اولین دوره غیرآرشیو */
    val selectedPeriod: Flow<TrackingPeriod?> =
        combine(periods, prefs.observe(PrefRepository.SELECTED_PERIOD)) { list, sel ->
            val id = sel?.toLongOrNull()
            list.firstOrNull { it.id == id && it.status != PeriodStatus.ARCHIVED }
                ?: list.firstOrNull { it.status == PeriodStatus.ACTIVE }
                ?: list.firstOrNull { it.status != PeriodStatus.ARCHIVED }
        }

    val selections: Flow<Map<Long, PeriodSelection>> = dao.observeAllItems().map { buildSelections(it) }

    private fun buildSelections(items: List<PeriodItem>): Map<Long, PeriodSelection> =
        items.groupBy { it.periodId }.mapValues { (_, l) ->
            val h = l.filter { it.kind == ItemKind.HABIT }.map { it.itemId }.toSet()
            val m = l.filter { it.kind == ItemKind.METRIC }.map { it.itemId }.toSet()
            PeriodSelection(h.ifEmpty { null }, m.ifEmpty { null })
        }

    suspend fun get(id: Long): TrackingPeriod? = dao.getById(id)

    suspend fun selection(periodId: Long): PeriodSelection = buildSelections(dao.getItems(periodId))[periodId]
        ?: PeriodSelection(null, null)

    /** ساخت دوره جدید. اگر [copyFromPeriodId] داده شود، انتخاب عادت/شاخص‌های آن دوره کپی می‌شود. */
    suspend fun create(
        name: String, startDate: Long, days: Int, note: String = "",
        copyFromPeriodId: Long? = null, habitIds: Set<Long>? = null, metricIds: Set<Long>? = null
    ): Long = db.withTransaction {
        require(days in 1..3650) { "مدت دوره باید بین ۱ تا ۳۶۵۰ روز باشد" }
        require(name.isNotBlank()) { "نام دوره نمی‌تواند خالی باشد" }
        val id = dao.insert(
            TrackingPeriod(
                name = name.trim(), startDate = startDate, durationDays = days,
                endDate = startDate + days - 1, note = note, createdAt = DateUtils.nowMillis()
            )
        )
        val sel = when {
            copyFromPeriodId != null -> selection(copyFromPeriodId)
            else -> PeriodSelection(habitIds, metricIds)
        }
        writeItems(id, sel)
        id
    }

    suspend fun update(period: TrackingPeriod) {
        require(period.name.isNotBlank()) { "نام دوره نمی‌تواند خالی باشد" }
        dao.update(period.copy(name = period.name.trim(), endDate = period.startDate + period.durationDays - 1))
    }

    suspend fun setSelection(periodId: Long, sel: PeriodSelection) = db.withTransaction { writeItems(periodId, sel) }

    private suspend fun writeItems(periodId: Long, sel: PeriodSelection) {
        dao.deleteItems(periodId)
        val items = sel.habitIds.orEmpty().map { PeriodItem(periodId, ItemKind.HABIT, it) } +
            sel.metricIds.orEmpty().map { PeriodItem(periodId, ItemKind.METRIC, it) }
        if (items.isNotEmpty()) dao.insertItems(items)
    }

    suspend fun setStatus(id: Long, status: PeriodStatus) {
        val p = dao.getById(id) ?: return
        dao.update(p.copy(status = status))
    }

    /** حذف کامل دوره و همه ثبت‌های آن (نیازمند تأیید جداگانه در رابط) */
    suspend fun deletePermanently(id: Long) = dao.delete(id)

    suspend fun select(id: Long) = prefs.put(PrefRepository.SELECTED_PERIOD, id.toString())
}
