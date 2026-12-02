package com.rasa.app.domain

import com.rasa.app.core.database.entity.*

/** یک واقعه به‌همراه علت‌ها، پیوندها و برچسب‌هایش */
data class EventDetail(
    val event: Event,
    val causes: List<Cause>,
    val links: List<EventLink>,
    val tags: List<String>
)

/** تمام داده‌های یک دوره برای گزارش‌گیری و تحلیل (تصویر لحظه‌ای از پایگاه داده) */
data class PeriodData(
    val period: TrackingPeriod,
    val habits: List<Habit>,
    val metrics: List<MetricDefinition>,
    val categories: List<HabitCategory>,
    val habitEntries: List<DailyHabitEntry>,
    /** شناسه ثبت عادت -> علت‌ها */
    val entryCauses: Map<Long, List<Cause>>,
    val metricEntries: List<DailyMetricEntry>,
    val events: List<EventDetail>,
    val reviews: List<WeeklyReview>
) {
    val entriesByHabitDay: Map<Long, Map<Long, List<DailyHabitEntry>>> by lazy {
        habitEntries.groupBy { it.habitId }.mapValues { (_, v) -> v.groupBy { it.date } }
    }
    val entriesByMetricDay: Map<Long, Map<Long, List<DailyMetricEntry>>> by lazy {
        metricEntries.groupBy { it.metricId }.mapValues { (_, v) -> v.groupBy { it.date } }
    }
    fun categoryName(id: Long?): String? = categories.firstOrNull { it.id == id }?.name
}

enum class DayStatus { DONE, PARTIAL, NOT_DONE, UNRECORDED }

data class DayResult(
    val status: DayStatus,
    /** مجموع مقدار (برای انواع عددی/مدت/تعداد) یا امتیاز مقیاس */
    val total: Double?,
    val text: String?,
    val entryCount: Int
)

data class DayRow(
    val date: Long,
    val applicable: Boolean,
    val result: DayResult,
    val entries: List<DailyHabitEntry>
)

data class WeekStat(
    val weekStart: Long,
    val applicable: Int,
    val done: Int,
    val partial: Int,
    val notDone: Int,
    val unrecorded: Int
) {
    val adherence: Double? get() = if (applicable == 0) null else done * 100.0 / applicable
}

data class HabitStats(
    val habit: Habit,
    val applicableDays: Int,
    val done: Int,
    val partial: Int,
    val notDone: Int,
    val unrecorded: Int,
    /** درصد پایبندی = روزهای انجام‌شده ÷ روزهای فعال رفتار (۰ تا ۱۰۰) */
    val adherence: Double?,
    val totalValue: Double,
    val avgValuePerRecordedDay: Double?,
    val lateCount: Int,
    val onTimeCount: Int,
    val avgDelayMinutes: Double?,
    val currentStreak: Int,
    val bestStreak: Int,
    val weeks: List<WeekStat>
)

data class Correlation(val r: Double, val n: Int) {
    val reliable: Boolean get() = n >= MIN_RELIABLE_DAYS

    val strengthLabel: String
        get() {
            val a = kotlin.math.abs(r)
            val dir = if (r >= 0) "مثبت" else "منفی"
            val s = when {
                a < 0.2 -> return "تقریباً بدون همبستگی"
                a < 0.4 -> "ضعیف"
                a < 0.7 -> "متوسط"
                else -> "قوی"
            }
            return "$s و $dir"
        }

    companion object { const val MIN_RELIABLE_DAYS = 14 }
}

enum class Trend(val label: String) {
    UP("افزایشی"), DOWN("کاهشی"), FLAT("تقریباً ثابت"), UNKNOWN("داده کافی نیست")
}

data class MetricSummary(
    val count: Int,
    val sum: Double,
    val avg: Double?,
    val min: Double?,
    val max: Double?,
    val minDate: Long?,
    val maxDate: Long?,
    val trend: Trend
)

data class CauseCount(val cause: Cause, val habitEntryCount: Int, val eventCount: Int) {
    val total: Int get() = habitEntryCount + eventCount
}

data class CauseMetricEffect(
    val cause: Cause,
    val avgWith: Double?,
    val nWith: Int,
    val avgWithout: Double?,
    val nWithout: Int
)
