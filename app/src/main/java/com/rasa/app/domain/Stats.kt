package com.rasa.app.domain

import com.rasa.app.core.common.DateUtils
import com.rasa.app.core.database.entity.*
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** محاسبات آماری خالص (بدون وابستگی به اندروید) روی داده‌های واقعی ثبت‌شده */
object Stats {

    // ------------------------------------------------------------------ عادت‌ها

    fun isApplicable(habit: Habit, day: Long): Boolean =
        day >= habit.startDate && (habit.activeDaysMask shr DateUtils.weekdayIndex(day)) and 1 == 1

    /** زمان برنامه‌ریزی‌شده یک ثبت: مقدار خود ثبت، وگرنه زمان پیشنهادی عادت */
    fun plannedOf(habit: Habit, e: DailyHabitEntry): Int? = e.plannedMinutes ?: habit.suggestedMinutes

    fun dayResult(habit: Habit, entries: List<DailyHabitEntry>): DayResult {
        if (entries.isEmpty()) return DayResult(DayStatus.UNRECORDED, null, null, 0)
        val positive = entries.filter { it.status != EntryStatus.NOT_DONE }
        if (positive.isEmpty()) return DayResult(DayStatus.NOT_DONE, null, null, entries.size)

        val text = positive.mapNotNull { it.valueText?.takeIf { t -> t.isNotBlank() } }.joinToString("، ").ifBlank { null }
        val values = positive.mapNotNull { it.valueNumber }
        val goal = habit.dailyGoal?.takeIf { it > 0 }

        val status: DayStatus
        var total: Double? = null
        when (habit.type) {
            HabitType.BOOLEAN -> {
                status = if (positive.any { it.status == EntryStatus.DONE }) DayStatus.DONE else DayStatus.PARTIAL
            }
            HabitType.TEXT -> {
                status = if (text != null || positive.any { it.status == EntryStatus.DONE }) DayStatus.DONE else DayStatus.PARTIAL
            }
            HabitType.SCALE -> {
                total = values.lastOrNull()
                status = when {
                    total == null -> explicit(positive)
                    goal != null -> if (total >= goal) DayStatus.DONE else DayStatus.PARTIAL
                    else -> DayStatus.DONE
                }
            }
            else -> {
                if (values.isEmpty()) {
                    status = explicit(positive)
                } else {
                    val sum = values.sum()
                    total = sum
                    status = when {
                        goal != null -> if (sum >= goal) DayStatus.DONE else if (sum > 0) DayStatus.PARTIAL else DayStatus.NOT_DONE
                        else -> if (sum > 0) DayStatus.DONE else DayStatus.NOT_DONE
                    }
                }
            }
        }
        return DayResult(status, total, text, entries.size)
    }

    private fun explicit(positive: List<DailyHabitEntry>): DayStatus =
        if (positive.any { it.status == EntryStatus.DONE }) DayStatus.DONE else DayStatus.PARTIAL

    fun dayRows(habit: Habit, byDay: Map<Long, List<DailyHabitEntry>>, start: Long, end: Long): List<DayRow> {
        if (end < start) return emptyList()
        return (start..end).map { d ->
            val es = byDay[d].orEmpty()
            DayRow(d, isApplicable(habit, d), dayResult(habit, es), es)
        }
    }

    fun habitStats(habit: Habit, byDay: Map<Long, List<DailyHabitEntry>>, start: Long, end: Long): HabitStats {
        val rows = dayRows(habit, byDay, start, end)
        val app = rows.filter { it.applicable }
        val done = app.count { it.result.status == DayStatus.DONE }
        val partial = app.count { it.result.status == DayStatus.PARTIAL }
        val notDone = app.count { it.result.status == DayStatus.NOT_DONE }
        val unrec = app.count { it.result.status == DayStatus.UNRECORDED }

        val recordedTotals = app.mapNotNull { it.result.total }
        val allEntries = rows.flatMap { it.entries }.filter { it.status != EntryStatus.NOT_DONE }
        var late = 0
        var onTime = 0
        val delays = ArrayList<Int>()
        for (e in allEntries) {
            val planned = plannedOf(habit, e)
            val actual = e.actualMinutes
            if (planned != null && actual != null) {
                val delay = actual - planned
                delays.add(delay)
                if (delay > 0) late++ else onTime++
            }
        }

        var best = 0
        var run = 0
        for (r in app) {
            if (r.result.status == DayStatus.DONE) { run++; best = max(best, run) } else run = 0
        }
        var current = 0
        for (r in app.asReversed()) {
            if (r.result.status == DayStatus.DONE) current++ else break
        }

        val weeks = app.groupBy { DateUtils.weekStart(it.date) }.toSortedMap().map { (ws, list) ->
            WeekStat(
                ws, list.size,
                list.count { it.result.status == DayStatus.DONE },
                list.count { it.result.status == DayStatus.PARTIAL },
                list.count { it.result.status == DayStatus.NOT_DONE },
                list.count { it.result.status == DayStatus.UNRECORDED }
            )
        }

        return HabitStats(
            habit = habit,
            applicableDays = app.size,
            done = done, partial = partial, notDone = notDone, unrecorded = unrec,
            adherence = if (app.isEmpty()) null else done * 100.0 / app.size,
            totalValue = recordedTotals.sum(),
            avgValuePerRecordedDay = if (recordedTotals.isEmpty()) null else recordedTotals.average(),
            lateCount = late, onTimeCount = onTime,
            avgDelayMinutes = if (delays.isEmpty()) null else delays.average(),
            currentStreak = current, bestStreak = best, weeks = weeks
        )
    }

    /** امتیاز روزانه برای همبستگی: انجام=۱، ناقص=۰٫۵، انجام‌نشده=۰ و ثبت‌نشده حذف می‌شود */
    fun habitScoreSeries(habit: Habit, byDay: Map<Long, List<DailyHabitEntry>>, start: Long, end: Long): Map<Long, Double> {
        val out = LinkedHashMap<Long, Double>()
        for (r in dayRows(habit, byDay, start, end)) {
            if (!r.applicable) continue
            when (r.result.status) {
                DayStatus.DONE -> out[r.date] = 1.0
                DayStatus.PARTIAL -> out[r.date] = 0.5
                DayStatus.NOT_DONE -> out[r.date] = 0.0
                DayStatus.UNRECORDED -> Unit
            }
        }
        return out
    }

    // ------------------------------------------------------------------ شاخص‌ها

    fun metricDayValue(metric: MetricDefinition, entries: List<DailyMetricEntry>): Double? {
        val values = entries.mapNotNull { it.valueNumber }
        if (values.isEmpty()) return null
        return if (metric.multiplePerDay) values.sum() else values.last()
    }

    fun metricSeries(metric: MetricDefinition, byDay: Map<Long, List<DailyMetricEntry>>, start: Long, end: Long): Map<Long, Double> {
        val out = LinkedHashMap<Long, Double>()
        if (end < start) return out
        for (d in start..end) {
            val v = metricDayValue(metric, byDay[d].orEmpty()) ?: continue
            out[d] = v
        }
        return out
    }

    fun summarize(series: Map<Long, Double>): MetricSummary {
        if (series.isEmpty()) return MetricSummary(0, 0.0, null, null, null, null, null, Trend.UNKNOWN)
        val minE = series.minByOrNull { it.value }!!
        val maxE = series.maxByOrNull { it.value }!!
        return MetricSummary(
            count = series.size, sum = series.values.sum(), avg = series.values.average(),
            min = minE.value, max = maxE.value, minDate = minE.key, maxDate = maxE.key,
            trend = trend(series.toSortedMap().values.toList())
        )
    }

    fun trend(values: List<Double>): Trend {
        val n = values.size
        if (n < 4) return Trend.UNKNOWN
        val xs = DoubleArray(n) { it.toDouble() }
        val mx = xs.average()
        val my = values.average()
        var num = 0.0
        var den = 0.0
        for (i in 0 until n) { num += (xs[i] - mx) * (values[i] - my); den += (xs[i] - mx) * (xs[i] - mx) }
        if (den == 0.0) return Trend.UNKNOWN
        val change = num / den * (n - 1)
        val scale = max(abs(my), (values.max() - values.min()))
        if (scale == 0.0) return Trend.FLAT
        val ratio = change / scale
        return when {
            ratio > 0.08 -> Trend.UP
            ratio < -0.08 -> Trend.DOWN
            else -> Trend.FLAT
        }
    }

    // ------------------------------------------------------------------ همبستگی

    /** ضریب همبستگی پیرسون روی روزهایی که هر دو مقدار ثبت شده است. همبستگی ≠ علیت. */
    fun pearson(a: Map<Long, Double>, b: Map<Long, Double>): Correlation? {
        val days = a.keys.filter { it in b }
        val n = days.size
        if (n < 3) return null
        val xs = days.map { a.getValue(it) }
        val ys = days.map { b.getValue(it) }
        val mx = xs.average()
        val my = ys.average()
        var sxy = 0.0
        var sxx = 0.0
        var syy = 0.0
        for (i in 0 until n) {
            val dx = xs[i] - mx
            val dy = ys[i] - my
            sxy += dx * dy; sxx += dx * dx; syy += dy * dy
        }
        if (sxx == 0.0 || syy == 0.0) return null
        return Correlation(sxy / sqrt(sxx * syy), n)
    }

    // ------------------------------------------------------------------ علت‌ها

    fun causeFrequency(data: PeriodData, start: Long, end: Long): List<CauseCount> {
        val counts = HashMap<Long, IntArray>()
        val causeById = HashMap<Long, Cause>()
        val entryById = data.habitEntries.associateBy { it.id }
        for ((entryId, causes) in data.entryCauses) {
            val e = entryById[entryId] ?: continue
            if (e.date !in start..end) continue
            for (c in causes) { causeById[c.id] = c; counts.getOrPut(c.id) { IntArray(2) }[0]++ }
        }
        for (ev in data.events) {
            if (ev.event.date !in start..end) continue
            for (c in ev.causes) { causeById[c.id] = c; counts.getOrPut(c.id) { IntArray(2) }[1]++ }
        }
        return counts.map { (id, arr) -> CauseCount(causeById.getValue(id), arr[0], arr[1]) }
            .sortedByDescending { it.total }
    }

    /** علت‌های متمایز هر روز (از واقعه‌ها و ثبت‌های عادت) */
    fun causesByDay(data: PeriodData, start: Long, end: Long): Map<Long, Set<Cause>> {
        val out = HashMap<Long, MutableSet<Cause>>()
        val entryById = data.habitEntries.associateBy { it.id }
        for ((entryId, causes) in data.entryCauses) {
            val e = entryById[entryId] ?: continue
            if (e.date in start..end) out.getOrPut(e.date) { mutableSetOf() }.addAll(causes)
        }
        for (ev in data.events) {
            if (ev.event.date in start..end) out.getOrPut(ev.event.date) { mutableSetOf() }.addAll(ev.causes)
        }
        return out
    }

    fun multiFactorDays(data: PeriodData, start: Long, end: Long, minCauses: Int = 2): List<Pair<Long, List<Cause>>> =
        causesByDay(data, start, end).filter { it.value.size >= minCauses }
            .toSortedMap().map { (d, s) -> d to s.sortedBy { it.name } }

    fun metricByCause(metric: MetricDefinition, cause: Cause, data: PeriodData, start: Long, end: Long): CauseMetricEffect {
        val series = metricSeries(metric, data.entriesByMetricDay[metric.id].orEmpty(), start, end)
        val causeDays = causesByDay(data, start, end).filter { (_, s) -> s.any { it.id == cause.id } }.keys
        val with = series.filterKeys { it in causeDays }.values
        val without = series.filterKeys { it !in causeDays }.values
        return CauseMetricEffect(
            cause,
            if (with.isEmpty()) null else with.average(), with.size,
            if (without.isEmpty()) null else without.average(), without.size
        )
    }

    // ------------------------------------------------------------------ بازه‌ها

    /** پایان مؤثر گزارش: min(پایان دوره، امروز) */
    fun effectiveEnd(period: TrackingPeriod, today: Long): Long = minOf(period.endDate, today)
}
