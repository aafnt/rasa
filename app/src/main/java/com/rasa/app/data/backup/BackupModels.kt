package com.rasa.app.data.backup

import com.rasa.app.core.database.entity.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

class BackupException(message: String) : Exception(message)

/** فایل پشتیبان نسخه‌دار. با تغییر ساختار داده، schemaVersion افزایش می‌یابد. */
@Serializable
data class BackupFile(
    val format: String = FORMAT,
    val schemaVersion: Int,
    val appVersion: String = "",
    val createdAt: Long = 0,
    val periods: List<TrackingPeriod> = emptyList(),
    val periodItems: List<PeriodItem> = emptyList(),
    val categories: List<HabitCategory> = emptyList(),
    val habits: List<Habit> = emptyList(),
    val metrics: List<MetricDefinition> = emptyList(),
    val habitEntries: List<DailyHabitEntry> = emptyList(),
    val habitEntryCauses: List<HabitEntryCause> = emptyList(),
    val metricEntries: List<DailyMetricEntry> = emptyList(),
    val causes: List<Cause> = emptyList(),
    val events: List<Event> = emptyList(),
    val eventCauses: List<EventCause> = emptyList(),
    val eventLinks: List<EventLink> = emptyList(),
    val eventTags: List<EventTag> = emptyList(),
    val weeklyReviews: List<WeeklyReview> = emptyList(),
    val preferences: List<AppPreference> = emptyList()
) {
    companion object { const val FORMAT = "rasa-backup" }
}

data class BackupSummary(
    val createdAt: Long, val schemaVersion: Int, val periods: Int, val habits: Int, val metrics: Int,
    val habitEntries: Int, val metricEntries: Int, val events: Int
)

object BackupCodec {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = false }

    fun encode(file: BackupFile): String = json.encodeToString(BackupFile.serializer(), file)

    fun decode(text: String): BackupFile {
        val file = try {
            json.decodeFromString(BackupFile.serializer(), text)
        } catch (e: Exception) {
            throw BackupException("فایل پشتیبان معتبر نیست یا آسیب دیده است")
        }
        validate(file)
        return file
    }

    /** اعتبارسنجی ساختار و ارجاع‌ها پیش از هر تغییر در داده‌های فعلی */
    fun validate(f: BackupFile) {
        if (f.format != BackupFile.FORMAT) throw BackupException("این فایل، پشتیبان رَسا نیست")
        if (f.schemaVersion < 1) throw BackupException("نسخه فایل پشتیبان نامعتبر است")
        if (f.schemaVersion > com.rasa.app.core.database.RasaDatabase.VERSION) {
            throw BackupException("این پشتیبان با نسخه جدیدتری از رَسا ساخته شده است؛ ابتدا برنامه را به‌روزرسانی کنید")
        }
        val periodIds = f.periods.map { it.id }.toSet()
        val habitIds = f.habits.map { it.id }.toSet()
        val metricIds = f.metrics.map { it.id }.toSet()
        val causeIds = f.causes.map { it.id }.toSet()
        val eventIds = f.events.map { it.id }.toSet()
        val entryIds = f.habitEntries.map { it.id }.toSet()
        fun bad(msg: String): Nothing = throw BackupException("فایل پشتیبان ناسازگار است: $msg")
        if (periodIds.size != f.periods.size || habitIds.size != f.habits.size || metricIds.size != f.metrics.size) bad("شناسه تکراری")
        if (f.habitEntries.any { it.habitId !in habitIds || it.periodId !in periodIds }) bad("ثبت عادت بدون عادت یا دوره")
        if (f.metricEntries.any { it.metricId !in metricIds || it.periodId !in periodIds }) bad("ثبت شاخص بدون شاخص یا دوره")
        if (f.habitEntryCauses.any { it.entryId !in entryIds || it.causeId !in causeIds }) bad("علت ثبت بدون مرجع")
        if (f.eventCauses.any { it.eventId !in eventIds || it.causeId !in causeIds }) bad("علت واقعه بدون مرجع")
        if (f.eventLinks.any { it.eventId !in eventIds || (it.habitId != null && it.habitId !in habitIds) || (it.metricId != null && it.metricId !in metricIds) }) bad("پیوند واقعه بدون مرجع")
        if (f.eventTags.any { it.eventId !in eventIds }) bad("برچسب واقعه بدون مرجع")
        if (f.weeklyReviews.any { it.periodId !in periodIds }) bad("جمع‌بندی هفتگی بدون دوره")
        if (f.periodItems.any { it.periodId !in periodIds }) bad("انتخاب دوره بدون دوره")
    }

    fun summary(f: BackupFile) = BackupSummary(
        f.createdAt, f.schemaVersion, f.periods.size, f.habits.size, f.metrics.size,
        f.habitEntries.size, f.metricEntries.size, f.events.size
    )
}
