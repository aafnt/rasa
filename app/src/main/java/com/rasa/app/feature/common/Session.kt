package com.rasa.app.feature.common

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.rasa.app.core.common.DateUtils
import com.rasa.app.core.common.Fa
import com.rasa.app.core.database.entity.*
import com.rasa.app.data.AppContainer
import com.rasa.app.domain.DayResult
import com.rasa.app.domain.DayStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow

val LocalSnackbar = staticCompositionLocalOf<SnackbarHostState> { error("Snackbar not provided") }

/** دوره جاری و عادت‌ها/شاخص‌هایی که در آن دوره نمایش داده می‌شوند */
data class PeriodContext(
    val period: TrackingPeriod?,
    val habits: List<Habit>,
    val metrics: List<MetricDefinition>,
    val categories: List<HabitCategory>
) {
    fun category(id: Long?): HabitCategory? = categories.firstOrNull { it.id == id }
}

fun AppContainer.periodContext(): Flow<PeriodContext> = combine(
    periods.selectedPeriod, periods.selections, habits.habits, metrics.metrics, habits.categories
) { p, sels, hs, ms, cats ->
    val sel = p?.let { sels[it.id] }
    PeriodContext(
        period = p,
        habits = hs.filter { !it.isArchived && it.isActive && (sel?.habitIds == null || it.id in sel.habitIds) },
        metrics = ms.filter { !it.isArchived && (sel?.metricIds == null || it.id in sel.metricIds) },
        categories = cats
    )
}

/** امروز را هر دقیقه بازبینی می‌کند تا اگر برنامه از نیمه‌شب گذشت، صفحه به‌روز شود */
fun todayFlow(): Flow<Long> = flow {
    while (true) { emit(DateUtils.today()); delay(60_000) }
}.distinctUntilChanged()

fun habitTypeLabel(t: HabitType) = when (t) {
    HabitType.BOOLEAN -> "انجام شد / انجام نشد"
    HabitType.DURATION -> "مدت‌زمان"
    HabitType.COUNT -> "تعداد دفعات"
    HabitType.NUMBER -> "مقدار عددی"
    HabitType.TEXT -> "مقدار متنی"
    HabitType.SCALE -> "مقیاس امتیازی"
}

fun metricTypeLabel(t: MetricType) = when (t) {
    MetricType.NUMBER -> "عددی"
    MetricType.COUNT -> "تعداد"
    MetricType.DURATION -> "مدت‌زمان"
    MetricType.PERCENT -> "درصد"
    MetricType.SCORE -> "امتیاز در بازه"
    MetricType.CHOICE -> "انتخاب از فهرست"
    MetricType.TEXT -> "متن کوتاه"
    MetricType.UNIT_VALUE -> "مقدار با واحد اختصاصی"
}

fun statusLabel(s: EntryStatus) = when (s) {
    EntryStatus.DONE -> "انجام شد"
    EntryStatus.PARTIAL -> "ناقص"
    EntryStatus.NOT_DONE -> "انجام نشد"
}

fun habitUnit(h: Habit): String = when {
    h.unit.isNotBlank() -> h.unit
    h.type == HabitType.DURATION -> "دقیقه"
    else -> ""
}

fun metricUnit(m: MetricDefinition): String = when {
    m.unit.isNotBlank() -> m.unit
    m.type == MetricType.PERCENT -> "٪"
    m.type == MetricType.DURATION -> "دقیقه"
    else -> ""
}

fun goalText(h: Habit): String {
    val g = h.dailyGoal ?: return "—"
    return "${Fa.n(g, 1)} ${habitUnit(h)}".trim()
}

/** متن کوتاه سلول جدول برای یک عادت */
fun habitCellText(h: Habit, r: DayResult): String = when (r.status) {
    DayStatus.UNRECORDED -> ""
    DayStatus.NOT_DONE -> "✗"
    DayStatus.DONE, DayStatus.PARTIAL -> when (h.type) {
        HabitType.BOOLEAN -> if (r.status == DayStatus.DONE) "✓" else "◐"
        HabitType.TEXT -> (r.text ?: "✓").take(5)
        else -> r.total?.let { Fa.n(it, 1) } ?: "✓"
    }
}

fun metricCellText(m: MetricDefinition, entries: List<DailyMetricEntry>): String {
    if (entries.isEmpty()) return ""
    if (m.type == MetricType.TEXT || m.type == MetricType.CHOICE) {
        return (entries.last().valueText ?: "").take(5)
    }
    val values = entries.mapNotNull { it.valueNumber }
    if (values.isEmpty()) return ""
    val v = if (m.multiplePerDay) values.sum() else values.last()
    return Fa.n(v, 1)
}

fun parseOptions(options: String): List<String> = options.lines().map { it.trim() }.filter { it.isNotEmpty() }

fun statusColor(s: DayStatus, success: Color, warning: Color, danger: Color, neutral: Color): Color = when (s) {
    DayStatus.DONE -> success
    DayStatus.PARTIAL -> warning
    DayStatus.NOT_DONE -> danger
    DayStatus.UNRECORDED -> neutral
}
