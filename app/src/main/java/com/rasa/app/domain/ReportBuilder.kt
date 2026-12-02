package com.rasa.app.domain

import com.rasa.app.core.common.DateUtils
import com.rasa.app.core.common.Fa
import com.rasa.app.core.database.entity.*

/** گزینه‌های گزارش متنی. null یعنی «همه». */
data class ReportOptions(
    val from: Long? = null,
    val to: Long? = null,
    val habitIds: Set<Long>? = null,
    val metricIds: Set<Long>? = null,
    val includeEvents: Boolean = true,
    val includeDaily: Boolean = true,
    /** دوره‌های دیگر برای مقایسه */
    val compareWith: List<PeriodData> = emptyList()
)

/**
 * تولید گزارش متنی فارسی برای تحلیل در ChatGPT.
 * قواعد: داده ثبت‌نشده با «ثبت نشده» نمایش داده می‌شود؛ هیچ مقداری حدس زده نمی‌شود؛
 * متن علت‌ها و یادداشت‌ها عیناً حفظ می‌شود؛ تحلیل نهایی بر عهده ChatGPT است.
 */
class ReportBuilder(private val today: Long = DateUtils.today()) {

    private val missing = "ثبت نشده"

    private fun statusLabel(r: DayResult): String = when (r.status) {
        DayStatus.DONE -> "انجام‌شده"
        DayStatus.PARTIAL -> "انجام ناقص"
        DayStatus.NOT_DONE -> "انجام‌نشده"
        DayStatus.UNRECORDED -> missing
    }

    private fun typeLabel(h: Habit): String = when (h.type) {
        HabitType.BOOLEAN -> "انجام شد / انجام نشد"
        HabitType.DURATION -> "مدت‌زمان"
        HabitType.COUNT -> "تعداد دفعات"
        HabitType.NUMBER -> "مقدار عددی"
        HabitType.TEXT -> "مقدار متنی"
        HabitType.SCALE -> "مقیاس امتیازی (۱ تا ${Fa.n(h.scaleMax)})"
    }

    private fun unitOf(h: Habit): String = when {
        h.unit.isNotBlank() -> h.unit
        h.type == HabitType.DURATION -> "دقیقه"
        else -> ""
    }

    private fun valueText(h: Habit, v: Double?): String =
        if (v == null) missing else "${Fa.n(v, 2)} ${unitOf(h)}".trim()

    private fun goalText(h: Habit): String {
        val d = h.dailyGoal
        val w = h.weeklyGoal
        val parts = ArrayList<String>()
        if (d != null) parts.add("روزانه ${valueText(h, d)}")
        if (w != null) parts.add("هفتگی ${valueText(h, w)}")
        return if (parts.isEmpty()) "هدف عددی تعیین نشده" else parts.joinToString("، ")
    }

    private fun range(data: PeriodData, o: ReportOptions): Pair<Long, Long> {
        val start = maxOf(o.from ?: data.period.startDate, data.period.startDate)
        val end = minOf(o.to ?: data.period.endDate, data.period.endDate, today)
        return start to end
    }

    private fun selectedHabits(data: PeriodData, o: ReportOptions) =
        data.habits.filter { o.habitIds == null || it.id in o.habitIds }

    private fun selectedMetrics(data: PeriodData, o: ReportOptions) =
        data.metrics.filter { o.metricIds == null || it.id in o.metricIds }

    // ================================================================== گزارش یک رفتار

    fun buildHabitReport(data: PeriodData, habitId: Long, options: ReportOptions = ReportOptions()): String {
        val habit = data.habits.firstOrNull { it.id == habitId } ?: return "رفتار پیدا نشد."
        val (start, end) = range(data, options)
        val byDay = data.entriesByHabitDay[habit.id].orEmpty()
        val stats = Stats.habitStats(habit, byDay, start, end)
        val rows = Stats.dayRows(habit, byDay, start, end)
        val metrics = selectedMetrics(data, options.copy(metricIds = options.metricIds ?: emptySet()))
        val sb = StringBuilder()

        sb.appendLine("گزارش تحلیلی رفتار از اپلیکیشن رَسا")
        sb.appendLine()
        sb.appendLine("نام رفتار: ${habit.name}")
        data.categoryName(habit.categoryId)?.let { sb.appendLine("دسته‌بندی: $it") }
        if (habit.description.isNotBlank()) sb.appendLine("توضیح رفتار: ${habit.description}")
        sb.appendLine("نوع ثبت: ${typeLabel(habit)}")
        sb.appendLine("دوره: ${data.period.name} (${Fa.n(data.period.durationDays)} روزه)")
        sb.appendLine("تاریخ شروع دوره: ${Fa.date(data.period.startDate)}")
        sb.appendLine("تاریخ پایان دوره: ${Fa.date(data.period.endDate)}")
        sb.appendLine("بازه این گزارش: ${Fa.date(start)} تا ${Fa.date(end)}")
        sb.appendLine("هدف تعیین‌شده: ${goalText(habit)}")
        habit.suggestedMinutes?.let { sb.appendLine("زمان پیشنهادی انجام: ${Fa.time(it)}") }
        sb.appendLine("روزهای فعال رفتار: ${activeDaysText(habit)}")
        sb.appendLine()

        sb.appendLine("خلاصه عملکرد:")
        sb.appendLine()
        sb.appendLine("- تعداد روزهای بازه گزارش: ${Fa.n(if (end >= start) (end - start + 1) else 0L)}")
        sb.appendLine("- روزهای فعال این رفتار در بازه: ${Fa.n(stats.applicableDays)}")
        sb.appendLine("- روزهای انجام‌شده: ${Fa.n(stats.done)}")
        sb.appendLine("- روزهای انجام ناقص: ${Fa.n(stats.partial)}")
        sb.appendLine("- روزهای انجام‌نشده (ثبت‌شده توسط کاربر): ${Fa.n(stats.notDone)}")
        sb.appendLine("- روزهای ثبت نشده (اطلاعاتی وارد نشده): ${Fa.n(stats.unrecorded)}")
        sb.appendLine("- درصد پایبندی: ${Fa.percent(stats.adherence)} (روزهای انجام‌شده ÷ روزهای فعال رفتار؛ روزهای ثبت‌نشده انجام‌نشده حساب شده‌اند)")
        if (stats.onTimeCount + stats.lateCount > 0) {
            sb.appendLine("- دفعات انجام به‌موقع: ${Fa.n(stats.onTimeCount)}")
            sb.appendLine("- دفعات انجام با تأخیر: ${Fa.n(stats.lateCount)}")
            stats.avgDelayMinutes?.let { sb.appendLine("- میانگین اختلاف زمان واقعی با برنامه: ${Fa.n(it, 1)} دقیقه (مثبت یعنی تأخیر)") }
        } else {
            sb.appendLine("- زمان برنامه‌ریزی‌شده/واقعی برای محاسبه تأخیر: $missing")
        }
        if (habit.type != HabitType.BOOLEAN && habit.type != HabitType.TEXT) {
            sb.appendLine("- مجموع مقدار ثبت‌شده: ${valueText(habit, if (stats.avgValuePerRecordedDay == null) null else stats.totalValue)}")
            sb.appendLine("- میانگین مقدار در روزهای دارای مقدار: ${valueText(habit, stats.avgValuePerRecordedDay)}")
        }
        sb.appendLine("- طولانی‌ترین زنجیره روزهای انجام‌شده: ${Fa.n(stats.bestStreak)} روز")
        sb.appendLine("- زنجیره فعلی تا انتهای بازه: ${Fa.n(stats.currentStreak)} روز")
        stats.weeks.forEachIndexed { i, w ->
            sb.appendLine(
                "- هفته ${Fa.n(i + 1)} (از ${Fa.date(w.weekStart)}): انجام‌شده ${Fa.n(w.done)} از ${Fa.n(w.applicable)} روز فعال" +
                    " (${Fa.percent(w.adherence)})، ناقص ${Fa.n(w.partial)}، انجام‌نشده ${Fa.n(w.notDone)}، ثبت‌نشده ${Fa.n(w.unrecorded)}"
            )
        }
        sb.appendLine()

        if (metrics.isNotEmpty()) {
            sb.appendLine("شاخص‌های انتخاب‌شده در طول بازه (مثلاً انرژی، خواب، خلق‌وخو) در مقایسه با روزهای انجام/عدم انجام:")
            sb.appendLine()
            for (m in metrics) appendMetricVsHabit(sb, data, habit, m, rows, start, end)
        }

        if (options.includeDaily) {
            sb.appendLine("جزئیات روزانه:")
            sb.appendLine()
            appendHabitDaily(sb, data, habit, rows, metrics, options.includeEvents)
        }

        appendHabitCauses(sb, data, habit, start, end)

        if (options.includeEvents) {
            val linked = data.events.filter { ev ->
                ev.event.date in start..end && ev.links.any { it.habitId == habit.id }
            }
            sb.appendLine("رویدادهای مرتبط (ثبت‌شده با پیوند به این رفتار):")
            if (linked.isEmpty()) sb.appendLine("- $missing")
            linked.forEach { sb.appendLine("- ${eventLine(it)}") }
            sb.appendLine()
        }

        appendUserNotes(sb, data, rows.flatMap { r -> r.entries.map { r.date to it } }, start, end)
        appendHabitComparison(sb, habit, options.compareWith)
        sb.appendLine(DISCLAIMER)
        return sb.toString().trimEnd() + "\n"
    }

    private fun activeDaysText(h: Habit): String {
        if (h.activeDaysMask and 127 == 127) return "همه روزهای هفته"
        return (0..6).filter { (h.activeDaysMask shr it) and 1 == 1 }
            .joinToString("، ") { com.rasa.app.core.common.Jalali.weekdayNames[it] }
    }

    private fun appendMetricVsHabit(
        sb: StringBuilder, data: PeriodData, habit: Habit, m: MetricDefinition,
        rows: List<DayRow>, start: Long, end: Long
    ) {
        val series = Stats.metricSeries(m, data.entriesByMetricDay[m.id].orEmpty(), start, end)
        fun avgFor(pred: (DayRow) -> Boolean): Pair<Double?, Int> {
            val v = rows.filter { it.applicable && pred(it) }.mapNotNull { series[it.date] }
            return (if (v.isEmpty()) null else v.average()) to v.size
        }
        val unit = if (m.unit.isBlank()) "" else " ${m.unit}"
        fun fmt(p: Pair<Double?, Int>) =
            if (p.first == null) missing else "${Fa.n(p.first!!, 1)}$unit (از ${Fa.n(p.second)} روز دارای ثبت)"
        sb.appendLine("${m.name}:")
        sb.appendLine("- میانگین کل بازه: ${series.values.takeIf { it.isNotEmpty() }?.average()?.let { Fa.n(it, 1) + unit } ?: missing}")
        sb.appendLine("- میانگین در روزهای انجام‌شده: ${fmt(avgFor { it.result.status == DayStatus.DONE })}")
        sb.appendLine("- میانگین در روزهای ناقص: ${fmt(avgFor { it.result.status == DayStatus.PARTIAL })}")
        sb.appendLine("- میانگین در روزهای انجام‌نشده: ${fmt(avgFor { it.result.status == DayStatus.NOT_DONE })}")
        sb.appendLine("- میانگین در روزهای ثبت‌نشده رفتار: ${fmt(avgFor { it.result.status == DayStatus.UNRECORDED })}")
        val sum = Stats.summarize(series)
        if (sum.max != null && sum.min != null) {
            sb.appendLine("- بیشترین: ${Fa.n(sum.max, 1)}$unit در ${Fa.date(sum.maxDate!!)}")
            sb.appendLine("- کمترین: ${Fa.n(sum.min, 1)}$unit در ${Fa.date(sum.minDate!!)}")
        }
        val c = Stats.pearson(series, Stats.habitScoreSeries(habit, data.entriesByHabitDay[habit.id].orEmpty(), start, end))
        if (c != null) sb.appendLine("- همبستگی احتمالی با انجام رفتار: ${correlationText(c)}")
        sb.appendLine()
    }

    private fun appendHabitDaily(
        sb: StringBuilder, data: PeriodData, habit: Habit, rows: List<DayRow>,
        metrics: List<MetricDefinition>, withEvents: Boolean
    ) {
        val byDate = rows.associateBy { it.date }
        rows.forEachIndexed { i, row ->
            sb.appendLine("روز ${Fa.n(i + 1)}:")
            sb.appendLine()
            sb.appendLine("- تاریخ: ${Fa.dateLong(row.date)}")
            if (!row.applicable) {
                sb.appendLine("- وضعیت: روز غیرفعال برای این رفتار (خارج از روزهای فعال یا قبل از تاریخ شروع)")
                sb.appendLine()
                return@forEachIndexed
            }
            sb.appendLine("- وضعیت: ${statusLabel(row.result)}")
            if (habit.type != HabitType.BOOLEAN && habit.type != HabitType.TEXT) {
                sb.appendLine("- مقدار انجام‌شده: ${valueText(habit, row.result.total)}")
                if (row.entries.size > 1) sb.appendLine("- تعداد دفعات ثبت در این روز: ${Fa.n(row.entries.size)}")
            }
            row.result.text?.let { sb.appendLine("- مقدار متنی: $it") }
            val planned = row.entries.mapNotNull { Stats.plannedOf(habit, it) }.firstOrNull()
            val actuals = row.entries.mapNotNull { it.actualMinutes }
            sb.appendLine("- زمان برنامه‌ریزی‌شده: ${planned?.let { Fa.time(it) } ?: missing}")
            sb.appendLine("- زمان واقعی انجام: ${if (actuals.isEmpty()) missing else actuals.joinToString("، ") { Fa.time(it) }}")
            val delays = row.entries.mapNotNull { e ->
                val p = Stats.plannedOf(habit, e); val a = e.actualMinutes
                if (p != null && a != null) a - p else null
            }
            if (delays.isNotEmpty()) {
                sb.appendLine("- اختلاف با زمان برنامه: " + delays.joinToString("، ") {
                    if (it > 0) "${Fa.n(it)} دقیقه تأخیر" else if (it < 0) "${Fa.n(-it)} دقیقه زودتر" else "دقیقاً سر وقت"
                })
            }
            for (m in metrics) {
                val v = Stats.metricDayValue(m, data.entriesByMetricDay[m.id]?.get(row.date).orEmpty())
                sb.appendLine("- ${m.name}: ${if (v == null) missing else Fa.n(v, 1) + (if (m.unit.isBlank()) "" else " ${m.unit}")}")
            }
            val causes = row.entries.flatMap { data.entryCauses[it.id].orEmpty() }.map { it.name }.distinct()
            if (row.result.status != DayStatus.DONE && row.result.status != DayStatus.UNRECORDED) {
                sb.appendLine("- علت انجام‌ندادن/ناقص/تأخیر: ${if (causes.isEmpty()) missing else causes.joinToString("، ")}")
            } else if (causes.isNotEmpty()) {
                sb.appendLine("- علت‌ها/شرایط ثبت‌شده: ${causes.joinToString("، ")}")
            }
            if (withEvents) {
                val evs = data.events.filter { it.event.date == row.date }
                if (evs.isNotEmpty()) sb.appendLine("- اتفاق یا شرایط خاص: " + evs.joinToString(" | ") { eventLine(it) })
            }
            val notes = row.entries.map { it.note }.filter { it.isNotBlank() }
            if (notes.isNotEmpty()) sb.appendLine("- توضیحات کاربر: ${notes.joinToString(" | ")}")
            val prev = byDate[row.date - 1]
            val next = byDate[row.date + 1]
            sb.appendLine(
                "- روز قبل: ${prev?.let { if (it.applicable) statusLabel(it.result) else "غیرفعال" } ?: "خارج از بازه"}" +
                    " | روز بعد: ${next?.let { if (it.applicable) statusLabel(it.result) else "غیرفعال" } ?: "خارج از بازه"}"
            )
            sb.appendLine()
        }
    }

    private fun appendHabitCauses(sb: StringBuilder, data: PeriodData, habit: Habit, start: Long, end: Long) {
        val entries = data.habitEntries.filter { it.habitId == habit.id && it.date in start..end }
        val counts = LinkedHashMap<String, Int>()
        for (e in entries) for (c in data.entryCauses[e.id].orEmpty()) counts[c.name] = (counts[c.name] ?: 0) + 1
        sb.appendLine("علت‌های ثبت‌شده برای این رفتار (عیناً مطابق ثبت کاربر):")
        if (counts.isEmpty()) sb.appendLine("- $missing")
        counts.entries.sortedByDescending { it.value }.forEach { sb.appendLine("- ${it.key}: ${Fa.n(it.value)} بار") }
        sb.appendLine()
    }

    private fun appendUserNotes(
        sb: StringBuilder, data: PeriodData, dated: List<Pair<Long, DailyHabitEntry>>, start: Long, end: Long
    ) {
        sb.appendLine("یادداشت‌های کاربر:")
        var any = false
        dated.filter { it.second.note.isNotBlank() }.forEach { (d, e) ->
            sb.appendLine("- ${Fa.date(d)}: ${e.note}"); any = true
        }
        data.reviews.filter { it.weekStartDate in (start - 6)..end }.forEach { r ->
            val parts = listOf(
                "چه چیزهایی خوب پیش رفت" to r.good, "چالش‌ها" to r.challenges,
                "موانع" to r.blockers, "تغییر کوچک هفته آینده" to r.nextChange
            ).filter { it.second.isNotBlank() }
            if (parts.isNotEmpty()) {
                sb.appendLine("- جمع‌بندی هفته‌ای که از ${Fa.date(r.weekStartDate)} شروع می‌شود: " +
                    parts.joinToString(" | ") { "${it.first}: ${it.second}" })
                any = true
            }
        }
        if (!any) sb.appendLine("- $missing")
        sb.appendLine()
    }

    private fun appendHabitComparison(sb: StringBuilder, habit: Habit, others: List<PeriodData>) {
        if (others.isEmpty()) return
        sb.appendLine("مقایسه با دوره‌های دیگر:")
        for (o in others) {
            val h = o.habits.firstOrNull { it.id == habit.id }
            if (h == null) { sb.appendLine("- ${o.period.name}: این رفتار در آن دوره تعریف/انتخاب نشده بود"); continue }
            val end = Stats.effectiveEnd(o.period, today)
            val st = Stats.habitStats(h, o.entriesByHabitDay[h.id].orEmpty(), o.period.startDate, end)
            sb.appendLine("- ${o.period.name} (${Fa.date(o.period.startDate)} تا ${Fa.date(o.period.endDate)}): " +
                "پایبندی ${Fa.percent(st.adherence)}؛ انجام‌شده ${Fa.n(st.done)} از ${Fa.n(st.applicableDays)} روز فعال")
        }
        sb.appendLine()
    }

    // ================================================================== گزارش کلی دوره / چند رفتار

    fun buildPeriodReport(data: PeriodData, options: ReportOptions = ReportOptions()): String {
        val (start, end) = range(data, options)
        val habits = selectedHabits(data, options)
        val metrics = selectedMetrics(data, options)
        val sb = StringBuilder()

        sb.appendLine("گزارش تحلیلی دوره از اپلیکیشن رَسا")
        sb.appendLine()
        sb.appendLine("عنوان دوره: ${data.period.name}")
        sb.appendLine("تاریخ شروع: ${Fa.date(data.period.startDate)}")
        sb.appendLine("تاریخ پایان: ${Fa.date(data.period.endDate)}")
        sb.appendLine("تعداد روزهای دوره: ${Fa.n(data.period.durationDays)}")
        sb.appendLine("بازه این گزارش: ${Fa.date(start)} تا ${Fa.date(end)} (${Fa.n(if (end >= start) end - start + 1 else 0L)} روز گذشته/جاری)")
        if (data.period.note.isNotBlank()) sb.appendLine("یادداشت دوره: ${data.period.note}")
        sb.appendLine("تعداد رفتارهای انتخاب‌شده: ${Fa.n(habits.size)} | تعداد شاخص‌های انتخاب‌شده: ${Fa.n(metrics.size)}")
        sb.appendLine()

        val allStats = habits.map { Stats.habitStats(it, data.entriesByHabitDay[it.id].orEmpty(), start, end) }
        sb.appendLine("رفتارها و میزان پایبندی:")
        sb.appendLine()
        if (habits.isEmpty()) sb.appendLine("- رفتاری تعریف یا انتخاب نشده است")
        for (st in allStats) {
            val h = st.habit
            sb.appendLine("${h.name}${data.categoryName(h.categoryId)?.let { " (دسته: $it)" } ?: ""}:")
            sb.appendLine("- هدف: ${goalText(h)}")
            sb.appendLine("- روزهای فعال: ${Fa.n(st.applicableDays)} | انجام‌شده: ${Fa.n(st.done)} | ناقص: ${Fa.n(st.partial)} | انجام‌نشده: ${Fa.n(st.notDone)} | ثبت‌نشده: ${Fa.n(st.unrecorded)}")
            sb.appendLine("- درصد پایبندی: ${Fa.percent(st.adherence)}")
            if (st.onTimeCount + st.lateCount > 0) {
                sb.appendLine("- انجام به‌موقع: ${Fa.n(st.onTimeCount)} | با تأخیر: ${Fa.n(st.lateCount)}" +
                    (st.avgDelayMinutes?.let { " | میانگین اختلاف زمان: ${Fa.n(it, 1)} دقیقه" } ?: ""))
            }
            if (h.type != HabitType.BOOLEAN && h.type != HabitType.TEXT) {
                sb.appendLine("- میانگین مقدار در روزهای دارای ثبت: ${valueText(h, st.avgValuePerRecordedDay)}")
            }
            sb.appendLine("- روند هفتگی: " + (if (st.weeks.isEmpty()) missing else st.weeks.joinToString("، ") {
                "${Fa.percent(it.adherence)}"
            }))
            sb.appendLine("- طولانی‌ترین زنجیره: ${Fa.n(st.bestStreak)} روز")
            sb.appendLine()
        }

        sb.appendLine("شاخص‌ها:")
        sb.appendLine()
        if (metrics.isEmpty()) sb.appendLine("- شاخصی تعریف یا انتخاب نشده است")
        for (m in metrics) {
            val series = Stats.metricSeries(m, data.entriesByMetricDay[m.id].orEmpty(), start, end)
            val s = Stats.summarize(series)
            val unit = if (m.unit.isBlank()) "" else " ${m.unit}"
            sb.appendLine("${m.name}${data.categoryName(m.categoryId)?.let { " (دسته: $it)" } ?: ""}:")
            if (s.count == 0) { sb.appendLine("- $missing"); sb.appendLine(); continue }
            sb.appendLine("- تعداد روزهای دارای ثبت: ${Fa.n(s.count)}")
            sb.appendLine("- میانگین: ${Fa.n(s.avg!!, 1)}$unit | کمترین: ${Fa.n(s.min!!, 1)}$unit (${Fa.date(s.minDate!!)}) | بیشترین: ${Fa.n(s.max!!, 1)}$unit (${Fa.date(s.maxDate!!)})")
            m.targetValue?.let { sb.appendLine("- مقدار هدف: ${Fa.n(it, 1)}$unit") }
            sb.appendLine("- روند کلی: ${s.trend.label}")
            val weekly = series.entries.groupBy { DateUtils.weekStart(it.key) }.toSortedMap()
            sb.appendLine("- میانگین هفتگی: " + weekly.entries.joinToString("، ") { (ws, l) ->
                "${Fa.dateShort(ws)}: ${Fa.n(l.map { it.value }.average(), 1)}"
            })
            if (m.type == MetricType.CHOICE && m.options.isNotBlank()) {
                sb.appendLine("- گزینه‌ها (شماره از ۱): " + m.options.lines().filter { it.isNotBlank() }
                    .mapIndexed { i, o -> "${Fa.n(i + 1)}=$o" }.joinToString("، "))
            }
            sb.appendLine()
        }

        if (options.includeEvents) {
            val evs = data.events.filter { it.event.date in start..end }
            sb.appendLine("رویدادهای مهم و شرایط خاص:")
            if (evs.isEmpty()) sb.appendLine("- $missing")
            evs.forEach { sb.appendLine("- ${Fa.date(it.event.date)} ${Fa.time(DateUtils.minutesOfDayOfMillis(it.event.dateTime))}: ${eventLine(it)}") }
            sb.appendLine()
        }

        val causeCounts = Stats.causeFrequency(data, start, end)
        sb.appendLine("علت‌های ثبت‌شده (عیناً مطابق ثبت کاربر):")
        if (causeCounts.isEmpty()) sb.appendLine("- $missing")
        causeCounts.forEach {
            sb.appendLine("- ${it.cause.name}: ${Fa.n(it.habitEntryCount)} بار در ثبت رفتارها، ${Fa.n(it.eventCount)} بار در رویدادها")
        }
        val multi = Stats.multiFactorDays(data, start, end)
        if (multi.isNotEmpty()) {
            sb.appendLine("روزهایی که چند علت/عامل هم‌زمان ثبت شده است:")
            multi.forEach { (d, cs) -> sb.appendLine("- ${Fa.date(d)}: ${cs.joinToString("، ") { it.name }}") }
        }
        sb.appendLine()

        if (options.includeDaily) appendPeriodDaily(sb, data, habits, metrics, start, end)

        val open = appendCorrelations(sb, data, habits, metrics, start, end)

        val reviews = data.reviews.filter { it.weekStartDate in (start - 6)..end }
        sb.appendLine("جمع‌بندی‌های هفتگی نوشته‌شده توسط کاربر:")
        if (reviews.none { listOf(it.good, it.challenges, it.blockers, it.nextChange).any { s -> s.isNotBlank() } }) {
            sb.appendLine("- $missing")
        }
        reviews.forEach { r ->
            val parts = listOf("خوب پیش رفت" to r.good, "چالش‌ها" to r.challenges, "موانع" to r.blockers, "تغییر کوچک هفته آینده" to r.nextChange)
                .filter { it.second.isNotBlank() }
            if (parts.isNotEmpty()) sb.appendLine("- هفته از ${Fa.date(r.weekStartDate)}: " + parts.joinToString(" | ") { "${it.first}: ${it.second}" })
        }
        sb.appendLine()

        if (options.compareWith.isNotEmpty()) {
            sb.appendLine("مقایسه با دوره‌های دیگر (درصد پایبندی هر رفتار):")
            for (st in allStats) {
                val cells = options.compareWith.map { o ->
                    val h = o.habits.firstOrNull { it.id == st.habit.id }
                    val v = h?.let {
                        Stats.habitStats(it, o.entriesByHabitDay[it.id].orEmpty(), o.period.startDate, Stats.effectiveEnd(o.period, today)).adherence
                    }
                    "${o.period.name}: ${Fa.percent(v)}"
                }
                sb.appendLine("- ${st.habit.name}: این دوره ${Fa.percent(st.adherence)} | ${cells.joinToString(" | ")}")
            }
            sb.appendLine()
        }

        sb.appendLine("پرسش‌های باز و محدودیت‌های داده:")
        open.addAll(0, dataGaps(allStats, metrics, data, start, end))
        if (open.isEmpty()) sb.appendLine("- مورد خاصی شناسایی نشد")
        open.forEach { sb.appendLine("- $it") }
        sb.appendLine()
        sb.appendLine(DISCLAIMER)
        return sb.toString().trimEnd() + "\n"
    }

    private fun appendPeriodDaily(
        sb: StringBuilder, data: PeriodData, habits: List<Habit>, metrics: List<MetricDefinition>, start: Long, end: Long
    ) {
        sb.appendLine("جدول روزانه (هر خط یک روز؛ «ثبت نشده» یعنی کاربر چیزی وارد نکرده است):")
        if (end < start) { sb.appendLine("- $missing"); sb.appendLine(); return }
        for (d in start..end) {
            val parts = ArrayList<String>()
            for (h in habits) {
                if (!Stats.isApplicable(h, d)) continue
                val es = data.entriesByHabitDay[h.id]?.get(d).orEmpty()
                val r = Stats.dayResult(h, es)
                var s = "${h.name}=${statusLabel(r)}"
                if (r.total != null && h.type != HabitType.BOOLEAN) s += " (${valueText(h, r.total)})"
                val causes = es.flatMap { data.entryCauses[it.id].orEmpty() }.map { it.name }.distinct()
                if (causes.isNotEmpty()) s += " [علت: ${causes.joinToString("، ")}]"
                parts.add(s)
            }
            for (m in metrics) {
                val v = Stats.metricDayValue(m, data.entriesByMetricDay[m.id]?.get(d).orEmpty())
                parts.add("${m.name}=${if (v == null) missing else Fa.n(v, 1)}")
            }
            sb.appendLine("- ${Fa.date(d)} (${com.rasa.app.core.common.Jalali.weekdayNames[DateUtils.weekdayIndex(d)]}): ${parts.joinToString(" ؛ ")}")
        }
        sb.appendLine()
    }

    /** همبستگی‌های احتمالی؛ خروجی: فهرست پرسش‌های باز */
    private fun appendCorrelations(
        sb: StringBuilder, data: PeriodData, habits: List<Habit>, metrics: List<MetricDefinition>, start: Long, end: Long
    ): MutableList<String> {
        val open = ArrayList<String>()
        data class Named(val name: String, val series: Map<Long, Double>)
        val items = ArrayList<Named>()
        habits.forEach { items.add(Named("رفتار «${it.name}»", Stats.habitScoreSeries(it, data.entriesByHabitDay[it.id].orEmpty(), start, end))) }
        metrics.forEach { items.add(Named("شاخص «${it.name}»", Stats.metricSeries(it, data.entriesByMetricDay[it.id].orEmpty(), start, end))) }

        sb.appendLine("همبستگی‌های احتمالی (فقط آماری؛ همبستگی به معنی رابطه علت و معلولی نیست):")
        val results = ArrayList<Triple<String, String, Correlation>>()
        for (i in items.indices) for (j in i + 1 until items.size) {
            val c = Stats.pearson(items[i].series, items[j].series)
            if (c == null) {
                if (items[i].series.isNotEmpty() && items[j].series.isNotEmpty()) {
                    open.add("بین ${items[i].name} و ${items[j].name} روز هم‌زمان کافی (حداقل ۳ روز با تغییر مقدار) برای محاسبه همبستگی وجود ندارد")
                }
            } else results.add(Triple(items[i].name, items[j].name, c))
        }
        if (results.isEmpty()) sb.appendLine("- داده کافی برای محاسبه $missing")
        results.sortedByDescending { kotlin.math.abs(it.third.r) }.take(20).forEach { (a, b, c) ->
            sb.appendLine("- $a ↔ $b: ${correlationText(c)}")
            if (!c.reliable) open.add("همبستگی بین $a و $b فقط روی ${Fa.n(c.n)} روز محاسبه شده و قابل اتکا نیست")
        }
        sb.appendLine()
        return open
    }

    private fun dataGaps(
        stats: List<HabitStats>, metrics: List<MetricDefinition>, data: PeriodData, start: Long, end: Long
    ): MutableList<String> {
        val out = ArrayList<String>()
        for (st in stats) if (st.applicableDays > 0 && st.unrecorded * 2 > st.applicableDays) {
            out.add("برای «${st.habit.name}» بیش از نیمی از روزها ثبت نشده است (${Fa.n(st.unrecorded)} از ${Fa.n(st.applicableDays)} روز)؛ درصد پایبندی ممکن است منعکس‌کننده فراموشی ثبت باشد")
        }
        for (m in metrics) {
            val n = Stats.metricSeries(m, data.entriesByMetricDay[m.id].orEmpty(), start, end).size
            if (n < 5) out.add("شاخص «${m.name}» فقط ${Fa.n(n)} روز ثبت دارد و برای نتیجه‌گیری کافی نیست")
        }
        if (data.events.none { it.event.date in start..end }) out.add("در این بازه هیچ رویدادی ثبت نشده است؛ بررسی نقش شرایط بیرونی ممکن نیست")
        return out
    }

    // ================================================================== ابزارهای مشترک

    private fun correlationText(c: Correlation): String =
        "r = ${Fa.n(c.r, 2)} (${c.strengthLabel}) روی ${Fa.n(c.n)} روز" +
            (if (c.reliable) "" else " — داده کم است و نتیجه قابل اتکا نیست")

    private fun eventLine(ev: EventDetail): String {
        val e = ev.event
        val parts = ArrayList<String>()
        parts.add(e.title)
        if (e.description.isNotBlank()) parts.add("توضیح: ${e.description}")
        if (e.mood.isNotBlank()) parts.add("احساس: ${e.mood}" + (e.intensity?.let { " (شدت ${Fa.n(it)})" } ?: ""))
        if (ev.causes.isNotEmpty()) parts.add("علت‌ها: ${ev.causes.joinToString("، ") { it.name }}")
        if (e.impact.isNotBlank()) parts.add("اثر بر رفتارها: ${e.impact}")
        if (ev.tags.isNotEmpty()) parts.add("برچسب‌ها: ${ev.tags.joinToString("، ")}")
        return parts.joinToString(" — ")
    }

    companion object {
        const val DISCLAIMER =
            "نکته: اطلاعات فوق داده‌های ثبت‌شده توسط کاربر هستند. مقادیر ثبت‌نشده نباید حدس زده یا تکمیل شوند. " +
                "ضرایب همبستگی فقط ارتباط آماری احتمالی را نشان می‌دهند و رابطه علت و معلولی را اثبات نمی‌کنند. " +
                "لطفاً بر اساس همین داده‌ها الگوها، موانع، عوامل مؤثر و روند تغییرات را تحلیل کن و پیشنهادهای کوچک و عملی بده."
    }
}
