package com.rasa.app.data

import androidx.room.withTransaction
import com.rasa.app.core.common.DateUtils
import com.rasa.app.core.database.RasaDatabase
import com.rasa.app.core.database.entity.*
import com.rasa.app.domain.EventDetail
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class JournalRepository(private val db: RasaDatabase) {
    private val dao = db.journalDao()

    val causes: Flow<List<Cause>> = dao.observeCauses()

    val events: Flow<List<EventDetail>> = combine(
        dao.observeEvents(), dao.observeCauses(), dao.observeEventCauses(), dao.observeLinks(), dao.observeTags()
    ) { evs, causes, ecs, links, tags ->
        val causeById = causes.associateBy { it.id }
        val ecBy = ecs.groupBy { it.eventId }
        val linkBy = links.groupBy { it.eventId }
        val tagBy = tags.groupBy { it.eventId }
        evs.map { e ->
            EventDetail(
                e,
                ecBy[e.id].orEmpty().mapNotNull { causeById[it.causeId] },
                linkBy[e.id].orEmpty(),
                tagBy[e.id].orEmpty().map { it.tag }
            )
        }
    }

    suspend fun detail(id: Long): EventDetail? {
        val e = dao.getEvent(id) ?: return null
        val causeById = dao.getCauses().associateBy { it.id }
        return EventDetail(
            e,
            dao.getEventCauses().filter { it.eventId == id }.mapNotNull { causeById[it.causeId] },
            dao.getLinks().filter { it.eventId == id },
            dao.getTags().filter { it.eventId == id }.map { it.tag }
        )
    }

    suspend fun detailsInRange(from: Long, to: Long): List<EventDetail> {
        val evs = dao.getEventsInRange(from, to)
        if (evs.isEmpty()) return emptyList()
        val causeById = dao.getCauses().associateBy { it.id }
        val ecBy = dao.getEventCauses().groupBy { it.eventId }
        val linkBy = dao.getLinks().groupBy { it.eventId }
        val tagBy = dao.getTags().groupBy { it.eventId }
        return evs.map { e ->
            EventDetail(e, ecBy[e.id].orEmpty().mapNotNull { causeById[it.causeId] }, linkBy[e.id].orEmpty(), tagBy[e.id].orEmpty().map { it.tag })
        }
    }

    suspend fun saveEvent(event: Event, causeIds: Set<Long>, habitIds: Set<Long>, metricIds: Set<Long>, tags: List<String>): Long =
        db.withTransaction {
            require(event.title.isNotBlank()) { "عنوان واقعه نمی‌تواند خالی باشد" }
            val now = DateUtils.nowMillis()
            val clean = event.copy(
                title = event.title.trim(),
                date = DateUtils.epochDayOfMillis(event.dateTime),
                updatedAt = now
            )
            val id = if (clean.id == 0L) dao.insertEvent(clean.copy(createdAt = now)) else { dao.updateEvent(clean); clean.id }
            dao.deleteEventCauses(id); dao.deleteLinks(id); dao.deleteTags(id)
            if (causeIds.isNotEmpty()) dao.insertEventCauses(causeIds.map { EventCause(id, it) })
            val links = habitIds.map { EventLink(eventId = id, habitId = it) } + metricIds.map { EventLink(eventId = id, metricId = it) }
            if (links.isNotEmpty()) dao.insertLinks(links)
            val cleanTags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            if (cleanTags.isNotEmpty()) dao.insertTags(cleanTags.map { EventTag(eventId = id, tag = it) })
            id
        }

    suspend fun deleteEvent(id: Long) = dao.deleteEvent(id)

    /** افزودن علت جدید؛ اگر نام تکراری باشد همان علت قبلی برگردانده می‌شود */
    suspend fun addCause(name: String, colorArgb: Int): Long {
        val n = name.trim()
        require(n.isNotEmpty()) { "نام علت نمی‌تواند خالی باشد" }
        dao.findCause(n)?.let { return it.id }
        return dao.insertCause(Cause(name = n, colorArgb = colorArgb, createdAt = DateUtils.nowMillis()))
    }

    suspend fun renameCause(c: Cause, newName: String) {
        val n = newName.trim()
        require(n.isNotEmpty()) { "نام علت نمی‌تواند خالی باشد" }
        val other = dao.findCause(n)
        require(other == null || other.id == c.id) { "علتی با این نام وجود دارد" }
        dao.updateCause(c.copy(name = n))
    }

    suspend fun updateCause(c: Cause) = dao.updateCause(c)
    suspend fun deleteCause(id: Long) = dao.deleteCause(id)
}

class ReviewRepository(db: RasaDatabase) {
    private val dao = db.reviewDao()

    suspend fun get(periodId: Long, weekStart: Long): WeeklyReview? = dao.get(periodId, weekStart)

    suspend fun save(r: WeeklyReview) {
        val now = DateUtils.nowMillis()
        val existing = dao.get(r.periodId, r.weekStartDate)
        val empty = listOf(r.good, r.challenges, r.blockers, r.nextChange).all { it.isBlank() }
        when {
            existing == null && empty -> Unit
            existing == null -> dao.insert(r.copy(updatedAt = now))
            empty -> dao.delete(existing.id)
            else -> dao.update(r.copy(id = existing.id, updatedAt = now))
        }
    }
}
