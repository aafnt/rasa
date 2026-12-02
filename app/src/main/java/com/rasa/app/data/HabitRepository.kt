package com.rasa.app.data

import androidx.room.withTransaction
import com.rasa.app.core.common.DateUtils
import com.rasa.app.core.database.RasaDatabase
import com.rasa.app.core.database.entity.*
import kotlinx.coroutines.flow.Flow

class HabitRepository(private val db: RasaDatabase) {
    private val dao = db.habitDao()

    val habits: Flow<List<Habit>> = dao.observeHabits()
    val categories: Flow<List<HabitCategory>> = dao.observeCategories()

    fun observe(id: Long): Flow<Habit?> = dao.observeHabit(id)
    suspend fun get(id: Long): Habit? = dao.getHabit(id)

    /** ایجاد یا ویرایش. تغییر نام، سوابق گذشته را تغییر نمی‌دهد چون ثبت‌ها با شناسه به عادت وصل‌اند. */
    suspend fun save(habit: Habit): Long {
        require(habit.name.isNotBlank()) { "نام عادت نمی‌تواند خالی باشد" }
        require(habit.activeDaysMask and 127 != 0) { "حداقل یک روز هفته باید فعال باشد" }
        val clean = habit.copy(name = habit.name.trim(), activeDaysMask = habit.activeDaysMask and 127)
        return if (clean.id == 0L) {
            val order = (dao.getHabits().maxOfOrNull { it.sortOrder } ?: -1) + 1
            dao.insertHabit(clean.copy(sortOrder = order, createdAt = DateUtils.nowMillis()))
        } else {
            dao.updateHabit(clean); clean.id
        }
    }

    suspend fun setActive(id: Long, active: Boolean) {
        val h = dao.getHabit(id) ?: return
        dao.updateHabit(h.copy(isActive = active))
    }

    /** بایگانی: عادت از فهرست‌ها پنهان می‌شود ولی تاریخچه کامل می‌ماند */
    suspend fun setArchived(id: Long, archived: Boolean) {
        val h = dao.getHabit(id) ?: return
        dao.updateHabit(h.copy(isArchived = archived))
    }

    /** حذف کامل عادت و تمام تاریخچه‌اش (فقط پس از تأیید جداگانه) */
    suspend fun deletePermanently(id: Long) = dao.deleteHabit(id)

    suspend fun saveCategory(c: HabitCategory): Long {
        require(c.name.isNotBlank()) { "نام دسته‌بندی نمی‌تواند خالی باشد" }
        return if (c.id == 0L) {
            val order = (dao.getCategories().maxOfOrNull { it.sortOrder } ?: -1) + 1
            dao.insertCategory(c.copy(name = c.name.trim(), sortOrder = order))
        } else { dao.updateCategory(c.copy(name = c.name.trim())); c.id }
    }

    suspend fun deleteCategory(id: Long) = dao.deleteCategory(id)

    suspend fun move(id: Long, up: Boolean) = db.withTransaction {
        val list = dao.getHabits().toMutableList()
        val i = list.indexOfFirst { it.id == id }
        val j = if (up) i - 1 else i + 1
        if (i < 0 || j !in list.indices) return@withTransaction
        val a = list[i]; val b = list[j]
        dao.updateHabit(a.copy(sortOrder = j)); dao.updateHabit(b.copy(sortOrder = i))
    }
}

class MetricRepository(private val db: RasaDatabase) {
    private val dao = db.metricDao()
    val metrics: Flow<List<MetricDefinition>> = dao.observeMetrics()

    suspend fun get(id: Long): MetricDefinition? = dao.getMetric(id)

    suspend fun save(m: MetricDefinition): Long {
        require(m.name.isNotBlank()) { "نام شاخص نمی‌تواند خالی باشد" }
        if (m.minValue != null && m.maxValue != null) {
            require(m.minValue <= m.maxValue) { "حداقل مقدار نباید از حداکثر بزرگ‌تر باشد" }
        }
        if (m.type == MetricType.CHOICE) {
            require(m.options.lines().count { it.isNotBlank() } >= 2) { "برای انتخاب از فهرست حداقل دو گزینه لازم است" }
        }
        val clean = m.copy(name = m.name.trim())
        return if (clean.id == 0L) {
            val order = (dao.getMetrics().maxOfOrNull { it.sortOrder } ?: -1) + 1
            dao.insert(clean.copy(sortOrder = order, createdAt = DateUtils.nowMillis()))
        } else { dao.update(clean); clean.id }
    }

    suspend fun setArchived(id: Long, archived: Boolean) {
        val m = dao.getMetric(id) ?: return
        dao.update(m.copy(isArchived = archived))
    }

    suspend fun deletePermanently(id: Long) = dao.delete(id)
}
