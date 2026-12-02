package com.rasa.app.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

enum class PeriodStatus { ACTIVE, PAUSED, ENDED, ARCHIVED }
enum class HabitType { BOOLEAN, DURATION, COUNT, NUMBER, TEXT, SCALE }
enum class MetricType { NUMBER, COUNT, DURATION, PERCENT, SCORE, CHOICE, TEXT, UNIT_VALUE }
enum class EntryStatus { DONE, PARTIAL, NOT_DONE }
enum class ItemKind { HABIT, METRIC }

/** دوره پیگیری. تاریخ‌ها epochDay هستند و endDate شامل خود روز آخر است. */
@Serializable
@Entity(tableName = "tracking_periods")
data class TrackingPeriod(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val startDate: Long,
    val durationDays: Int,
    val endDate: Long,
    val status: PeriodStatus = PeriodStatus.ACTIVE,
    val note: String = "",
    val createdAt: Long = 0
)

/** دسته‌بندی دلخواه کاربر؛ برای عادت‌ها و شاخص‌ها مشترک است. */
@Serializable
@Entity(tableName = "habit_categories")
data class HabitCategory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val colorArgb: Int,
    val sortOrder: Int = 0
)

@Serializable
@Entity(
    tableName = "habits",
    foreignKeys = [ForeignKey(
        entity = HabitCategory::class, parentColumns = ["id"], childColumns = ["categoryId"],
        onDelete = ForeignKey.SET_NULL
    )],
    indices = [Index("categoryId")]
)
data class Habit(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val categoryId: Long? = null,
    val icon: String = "star",
    val colorArgb: Int,
    val type: HabitType = HabitType.BOOLEAN,
    val unit: String = "",
    val dailyGoal: Double? = null,
    val weeklyGoal: Double? = null,
    /** بیت i = روز i هفته (شنبه=۰ ... جمعه=۶)؛ ۱۲۷ یعنی همه روزها */
    val activeDaysMask: Int = 127,
    val suggestedMinutes: Int? = null,
    val startDate: Long,
    val scaleMax: Int = 5,
    val multiplePerDay: Boolean = false,
    val isActive: Boolean = true,
    val isArchived: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long = 0
)

@Serializable
@Entity(
    tableName = "metric_definitions",
    foreignKeys = [ForeignKey(
        entity = HabitCategory::class, parentColumns = ["id"], childColumns = ["categoryId"],
        onDelete = ForeignKey.SET_NULL
    )],
    indices = [Index("categoryId")]
)
data class MetricDefinition(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val type: MetricType = MetricType.NUMBER,
    val unit: String = "",
    val minValue: Double? = null,
    val maxValue: Double? = null,
    val targetValue: Double? = null,
    val colorArgb: Int,
    val icon: String = "bolt",
    val categoryId: Long? = null,
    val multiplePerDay: Boolean = false,
    /** ۰ = بدون محدودیت (فقط وقتی multiplePerDay فعال است) */
    val maxEntriesPerDay: Int = 0,
    val showOnDashboard: Boolean = true,
    val showInTable: Boolean = true,
    /** گزینه‌های نوع «انتخاب از فهرست»، هر گزینه در یک خط */
    val options: String = "",
    val isArchived: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long = 0
)

@Serializable
@Entity(
    tableName = "daily_habit_entries",
    foreignKeys = [
        ForeignKey(entity = Habit::class, parentColumns = ["id"], childColumns = ["habitId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = TrackingPeriod::class, parentColumns = ["id"], childColumns = ["periodId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("habitId", "date"), Index("periodId", "date")]
)
data class DailyHabitEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val habitId: Long,
    val periodId: Long,
    val date: Long,
    val status: EntryStatus = EntryStatus.DONE,
    val valueNumber: Double? = null,
    val valueText: String? = null,
    val plannedMinutes: Int? = null,
    val actualMinutes: Int? = null,
    val note: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0
)

@Serializable
@Entity(
    tableName = "daily_metric_entries",
    foreignKeys = [
        ForeignKey(entity = MetricDefinition::class, parentColumns = ["id"], childColumns = ["metricId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = TrackingPeriod::class, parentColumns = ["id"], childColumns = ["periodId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("metricId", "date"), Index("periodId", "date")]
)
data class DailyMetricEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val metricId: Long,
    val periodId: Long,
    val date: Long,
    val valueNumber: Double? = null,
    val valueText: String? = null,
    val recordedAt: Long = 0,
    val note: String = ""
)

@Serializable
@Entity(tableName = "causes", indices = [Index("name", unique = true)])
data class Cause(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val colorArgb: Int,
    val isArchived: Boolean = false,
    val createdAt: Long = 0
)

@Serializable
@Entity(
    tableName = "events",
    foreignKeys = [ForeignKey(entity = TrackingPeriod::class, parentColumns = ["id"], childColumns = ["periodId"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index("periodId"), Index("date")]
)
data class Event(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val periodId: Long? = null,
    val title: String,
    val description: String = "",
    val dateTime: Long,
    val date: Long,
    val mood: String = "",
    val intensity: Int? = null,
    /** اثر واقعه بر رفتارهای روزانه (متن آزاد) */
    val impact: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0
)

@Serializable
@Entity(
    tableName = "event_causes",
    primaryKeys = ["eventId", "causeId"],
    foreignKeys = [
        ForeignKey(entity = Event::class, parentColumns = ["id"], childColumns = ["eventId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Cause::class, parentColumns = ["id"], childColumns = ["causeId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("causeId")]
)
data class EventCause(val eventId: Long, val causeId: Long)

/** علت‌های ثبت‌شده برای انجام ندادن/ناقص/تأخیر یک ثبت عادت */
@Serializable
@Entity(
    tableName = "habit_entry_causes",
    primaryKeys = ["entryId", "causeId"],
    foreignKeys = [
        ForeignKey(entity = DailyHabitEntry::class, parentColumns = ["id"], childColumns = ["entryId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Cause::class, parentColumns = ["id"], childColumns = ["causeId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("causeId")]
)
data class HabitEntryCause(val entryId: Long, val causeId: Long)

@Serializable
@Entity(
    tableName = "event_links",
    foreignKeys = [
        ForeignKey(entity = Event::class, parentColumns = ["id"], childColumns = ["eventId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Habit::class, parentColumns = ["id"], childColumns = ["habitId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = MetricDefinition::class, parentColumns = ["id"], childColumns = ["metricId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("eventId"), Index("habitId"), Index("metricId")]
)
data class EventLink(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val eventId: Long,
    val habitId: Long? = null,
    val metricId: Long? = null
)

@Serializable
@Entity(
    tableName = "event_tags",
    foreignKeys = [ForeignKey(entity = Event::class, parentColumns = ["id"], childColumns = ["eventId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("eventId"), Index("tag")]
)
data class EventTag(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val eventId: Long,
    val tag: String
)

@Serializable
@Entity(
    tableName = "weekly_reviews",
    foreignKeys = [ForeignKey(entity = TrackingPeriod::class, parentColumns = ["id"], childColumns = ["periodId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("periodId", "weekStartDate", unique = true)]
)
data class WeeklyReview(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val periodId: Long,
    val weekStartDate: Long,
    val good: String = "",
    val challenges: String = "",
    val blockers: String = "",
    val nextChange: String = "",
    val updatedAt: Long = 0
)

/** تنظیمات کاربر که همراه پشتیبان منتقل می‌شوند (مثلاً دوره انتخاب‌شده و کارت‌های داشبورد). */
@Serializable
@Entity(tableName = "app_preferences")
data class AppPreference(@PrimaryKey val key: String, val value: String)

/** انتخاب عادت/شاخص‌های هر دوره. اگر یک دوره هیچ ردیفی نداشته باشد، همه موارد فعال در آن نمایش داده می‌شوند. */
@Serializable
@Entity(
    tableName = "period_items",
    primaryKeys = ["periodId", "kind", "itemId"],
    foreignKeys = [ForeignKey(entity = TrackingPeriod::class, parentColumns = ["id"], childColumns = ["periodId"], onDelete = ForeignKey.CASCADE)]
)
data class PeriodItem(val periodId: Long, val kind: ItemKind, val itemId: Long)
