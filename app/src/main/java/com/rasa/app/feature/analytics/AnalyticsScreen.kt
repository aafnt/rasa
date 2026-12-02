package com.rasa.app.feature.analytics

import com.rasa.app.core.common.CollectMessages
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.rasa.app.core.common.BaseViewModel
import com.rasa.app.core.common.DateUtils
import com.rasa.app.core.common.Fa
import com.rasa.app.core.common.rasaViewModel
import com.rasa.app.core.database.entity.*
import com.rasa.app.core.design.*
import com.rasa.app.data.AppContainer
import com.rasa.app.domain.*
import com.rasa.app.feature.common.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*

data class MetricAnalysis(val metric: MetricDefinition, val series: Map<Long, Double>, val summary: MetricSummary)

data class AnalyticsState(
    val loading: Boolean = true,
    val periods: List<TrackingPeriod> = emptyList(),
    val period: TrackingPeriod? = null,
    val data: PeriodData? = null,
    val start: Long = 0,
    val end: Long = 0,
    val habitStats: List<HabitStats> = emptyList(),
    val habitSeries: Map<Long, Map<Long, Double>> = emptyMap(),
    val metrics: List<MetricAnalysis> = emptyList(),
    val causes: List<CauseCount> = emptyList(),
    val multiFactor: List<Pair<Long, List<Cause>>> = emptyList(),
    val weekOnly: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class AnalyticsViewModel(private val c: AppContainer) : BaseViewModel() {
    private val chosen = MutableStateFlow<Long?>(null)
    private val weekOnly = MutableStateFlow(false)

    private val periodFlow = combine(c.periods.periods, c.periods.selectedPeriod, chosen) { list, sel, ch ->
        list to (list.firstOrNull { it.id == ch } ?: sel)
    }

    private val trigger = periodFlow.flatMapLatest { (_, p) ->
        if (p == null) flowOf(0L) else combine(
            c.entries.observeHabitEntries(p.id, p.startDate, p.endDate),
            c.entries.observeMetricEntries(p.id, p.startDate, p.endDate),
            c.journal.events, c.habits.habits, c.metrics.metrics
        ) { _, _, _, _, _ -> System.nanoTime() }
    }

    val state: StateFlow<AnalyticsState> = combine(periodFlow, weekOnly, trigger) { (list, p), w, _ -> Triple(list, p, w) }
        .mapLatest { (list, p, w) -> compute(list, p, w) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AnalyticsState())

    private suspend fun compute(list: List<TrackingPeriod>, p: TrackingPeriod?, w: Boolean): AnalyticsState {
        if (p == null) return AnalyticsState(false, list)
        val data = c.reports.load(p.id) ?: return AnalyticsState(false, list, p)
        val end = Stats.effectiveEnd(p, DateUtils.today())
        val start = if (w) maxOf(p.startDate, DateUtils.weekStart(end)) else p.startDate
        if (end < start) return AnalyticsState(false, list, p, data, start, end, weekOnly = w)
        val habitStats = data.habits.mapNotNull { h ->
            val s = maxOf(start, h.startDate)
            if (s > end) null else Stats.habitStats(h, data.entriesByHabitDay[h.id].orEmpty(), s, end)
        }
        val habitSeries = data.habits.associate { h ->
            h.id to Stats.habitScoreSeries(h, data.entriesByHabitDay[h.id].orEmpty(), maxOf(start, h.startDate), end)
        }
        val metrics = data.metrics.map { m ->
            val series = Stats.metricSeries(m, data.entriesByMetricDay[m.id].orEmpty(), start, end)
            MetricAnalysis(m, series, Stats.summarize(series))
        }
        return AnalyticsState(
            false, list, p, data, start, end, habitStats, habitSeries, metrics,
            Stats.causeFrequency(data, start, end), Stats.multiFactorDays(data, start, end), w
        )
    }

    fun choose(id: Long?) { chosen.value = id }
    fun setWeekOnly(v: Boolean) { weekOnly.value = v }

    /** درصد پایبندی هر عادت در دوره‌ای دیگر برای مقایسه */
    suspend fun adherenceOf(periodId: Long): Map<Long, Double?> {
        val data = c.reports.load(periodId) ?: return emptyMap()
        val end = Stats.effectiveEnd(data.period, DateUtils.today())
        return data.habits.associate { h ->
            val s = maxOf(data.period.startDate, h.startDate)
            h.id to if (s > end) null else Stats.habitStats(h, data.entriesByHabitDay[h.id].orEmpty(), s, end).adherence
        }
    }
}

@Composable
fun AnalyticsScreen(onReport: (Long) -> Unit, onOpenPeriods: () -> Unit) {
    val vm = rasaViewModel { AnalyticsViewModel(it) }
    val st by vm.state.collectAsStateWithLifecycle()
    val snack = LocalSnackbar.current
    CollectMessages(vm.messages) { snack.showSnackbar(it) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("تحلیل و گزارش‌ها", style = MaterialTheme.typography.headlineSmall)
        val p = st.period
        val data = st.data
        when {
            st.loading -> CircularProgressIndicator()
            p == null -> GlassCard {
                EmptyState(Icons.Rounded.Insights, "برای تحلیل، دوره‌ای لازم است", "پس از ساخت دوره و ثبت چند روز اطلاعات، گزارش‌ها اینجا ساخته می‌شوند.", "ساخت دوره", onOpenPeriods)
            }
            data == null || st.end < st.start -> GlassCard { Text("هنوز روزی از این دوره شروع نشده است.") }
            else -> {
                PeriodPicker(st, vm)
                GlassCard {
                    Text("گزارش متنی برای ChatGPT", style = MaterialTheme.typography.titleMedium)
                    Text("متن کامل و ساخت‌یافته از داده‌های همین دوره، قابل کپی و بدون نیاز به اینترنت.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 6.dp))
                    Button(onClick = { onReport(p.id) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Description, null); Spacer(Modifier.width(8.dp)); Text("ساخت و کپی گزارش")
                    }
                }
                SummaryCard(st)
                HabitsSection(st)
                MetricsSection(st)
                CausesSection(st)
                CorrelationSection(st)
                CompareSection(st, vm)
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PeriodPicker(st: AnalyticsState, vm: AnalyticsViewModel) {
    GlassCard {
        Text("دوره", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            st.periods.filter { it.status != PeriodStatus.ARCHIVED || it.id == st.period?.id }.forEach { p ->
                FilterChip(selected = p.id == st.period?.id, onClick = { vm.choose(p.id) }, label = { Text(p.name) })
            }
        }
        Spacer(Modifier.height(6.dp))
        ChoiceChips(listOf(false to "کل دوره", true to "هفته جاری"), st.weekOnly) { vm.setWeekOnly(it) }
        Text("بازه: ${Fa.date(st.start)} تا ${Fa.date(st.end)}", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
    }
}

/** خلاصه خودکار: بدون قضاوت یا سرزنش؛ فقط توصیف و پیشنهادهای کوچک */
@Composable
private fun SummaryCard(st: AnalyticsState) {
    val withData = st.habitStats.filter { it.adherence != null && it.applicableDays > 0 }
    val best = withData.maxByOrNull { it.adherence!! }
    val weakest = withData.minByOrNull { it.adherence!! }
    val topCause = st.causes.firstOrNull()
    GlassCard {
        Text("خلاصه عملکرد", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        if (withData.isEmpty() && st.metrics.all { it.summary.count == 0 } && topCause == null) {
            Text("هنوز اطلاعاتی در این بازه ثبت نشده است. با ثبت چند روز، خلاصه اینجا ساخته می‌شود.", style = MaterialTheme.typography.bodyMedium)
            return@GlassCard
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (best != null) Text("بیشترین استمرار: «${best.habit.name}» با ${Fa.percent(best.adherence)}")
            if (weakest != null && weakest.habit.id != best?.habit?.id) Text("کمترین استمرار: «${weakest.habit.name}» با ${Fa.percent(weakest.adherence)}")
            if (topCause != null) Text("پرتکرارترین علت ثبت‌شده: «${topCause.cause.name}» (${Fa.n(topCause.total)} بار)")
            st.metrics.filter { it.summary.count > 0 }.forEach { m ->
                Text("«${m.metric.name}»: میانگین ${Fa.n(m.summary.avg ?: 0.0, 1)} ${metricUnit(m.metric)} · روند ${m.summary.trend.label}".trim())
            }
            if (weakest != null && (weakest.adherence ?: 100.0) < 70.0) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "پیشنهاد کوچک: برای «${weakest.habit.name}» یک گام کوچک‌تر یا زمان ثابت‌تر امتحان کنید؛ تغییرهای کوچک در طول زمان اثر مرکب می‌سازند.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun HabitsSection(st: AnalyticsState) {
    if (st.habitStats.isEmpty()) return
    GlassCard {
        Text("عادت‌ها", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        st.habitStats.forEach { s ->
            val color = Color(s.habit.colorArgb)
            Column(Modifier.padding(vertical = 6.dp)) {
                Row {
                    Text(s.habit.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    Text(Fa.percent(s.adherence), color = color, style = MaterialTheme.typography.titleSmall)
                }
                LinearProgressIndicator(progress = { ((s.adherence ?: 0.0) / 100.0).toFloat() }, Modifier.fillMaxWidth().padding(vertical = 4.dp), color = color)
                Text(
                    "انجام‌شده ${Fa.n(s.done)} · ناقص ${Fa.n(s.partial)} · انجام‌نشده ${Fa.n(s.notDone)} · ثبت‌نشده ${Fa.n(s.unrecorded)} · رکورد پیاپی ${Fa.n(s.bestStreak)}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (s.weeks.size > 1) {
                    BarChart(s.weeks.mapIndexed { i, w -> ChartPoint("هفته ${Fa.n(i + 1)}", w.adherence) }, color, Modifier.padding(top = 6.dp), height = 90.dp, maxValue = 100.0, unit = "٪")
                }
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun MetricsSection(st: AnalyticsState) {
    val list = st.metrics.filter { it.series.isNotEmpty() }
    if (list.isEmpty()) return
    GlassCard {
        Text("شاخص‌ها", style = MaterialTheme.typography.titleMedium)
        list.forEach { ma ->
            val m = ma.metric
            val s = ma.summary
            Column(Modifier.padding(vertical = 8.dp)) {
                Text(m.name, style = MaterialTheme.typography.titleSmall)
                Text(
                    "میانگین ${Fa.n(s.avg ?: 0.0, 1)} · کمترین ${Fa.n(s.min ?: 0.0, 1)} · بیشترین ${Fa.n(s.max ?: 0.0, 1)} ${metricUnit(m)} · روند ${s.trend.label}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LineChart(
                    (st.start..st.end).map { ChartPoint(Fa.dateShort(it), ma.series[it]) }, Color(m.colorArgb),
                    Modifier.padding(top = 6.dp), height = 130.dp, target = m.targetValue, unit = metricUnit(m)
                )
                if (s.count < 5) Text("داده کم است؛ روند هنوز قابل اتکا نیست.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun CausesSection(st: AnalyticsState) {
    if (st.causes.isEmpty() && st.multiFactor.isEmpty()) return
    GlassCard {
        Text("علت‌ها و موانع", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        if (st.causes.isNotEmpty()) {
            BarChart(
                st.causes.take(8).map { ChartPoint(it.cause.name, it.total.toDouble()) },
                MaterialTheme.colorScheme.tertiary, height = 130.dp
            )
            st.causes.take(8).forEach { cc ->
                Text(
                    "${cc.cause.name}: ${Fa.n(cc.habitEntryCount)} بار در ثبت عادت‌ها، ${Fa.n(cc.eventCount)} بار در وقایع",
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        if (st.multiFactor.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("روزهایی که چند علت هم‌زمان ثبت شده", style = MaterialTheme.typography.titleSmall)
            st.multiFactor.take(10).forEach { (d, cs) ->
                Text("${Fa.dateLong(d)}: ${cs.joinToString("، ") { it.name }}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CorrelationSection(st: AnalyticsState) {
    data class Opt(val key: String, val label: String, val series: Map<Long, Double>)
    val opts = remember(st) {
        st.habitStats.map { Opt("h${it.habit.id}", "عادت: ${it.habit.name}", st.habitSeries[it.habit.id].orEmpty()) } +
            st.metrics.map { Opt("m${it.metric.id}", "شاخص: ${it.metric.name}", it.series) }
    }
    if (opts.size < 2) return
    var a by remember(st.period?.id) { mutableStateOf<String?>(null) }
    var b by remember(st.period?.id) { mutableStateOf<String?>(null) }
    GlassCard {
        Text("ارتباط بین دو مورد", style = MaterialTheme.typography.titleMedium)
        Text("مورد اول", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            opts.forEach { o -> FilterChip(selected = a == o.key, onClick = { a = o.key }, label = { Text(o.label) }) }
        }
        Text("مورد دوم", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            opts.forEach { o -> FilterChip(selected = b == o.key, onClick = { b = o.key }, label = { Text(o.label) }) }
        }
        val oa = opts.firstOrNull { it.key == a }
        val ob = opts.firstOrNull { it.key == b }
        if (oa != null && ob != null) {
            Spacer(Modifier.height(8.dp))
            if (oa.key == ob.key) {
                Text("دو مورد متفاوت انتخاب کنید.")
            } else {
                val r = Stats.pearson(oa.series, ob.series)
                if (r == null) {
                    Text("برای محاسبه، دست‌کم سه روزِ مشترک با مقدار متغیر لازم است.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text("همبستگی: ${Fa.n(r.r, 2)} (${r.strengthLabel}) روی ${Fa.n(r.n)} روز مشترک", style = MaterialTheme.typography.titleSmall)
                    if (!r.reliable) Text("تعداد روزهای مشترک کم است (کمتر از ${Fa.n(Correlation.MIN_RELIABLE_DAYS)} روز)؛ نتیجه قابل اتکا نیست.",
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    "همبستگی لزوماً به معنی رابطه علت و معلولی نیست؛ فقط می‌گوید این دو مورد در داده‌های شما با هم تغییر کرده‌اند.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompareSection(st: AnalyticsState, vm: AnalyticsViewModel) {
    val others = st.periods.filter { it.id != st.period?.id }
    if (others.isEmpty() || st.habitStats.isEmpty()) return
    var otherId by remember(st.period?.id) { mutableStateOf<Long?>(null) }
    val other by produceState<Map<Long, Double?>>(emptyMap(), otherId) { value = otherId?.let { vm.adherenceOf(it) } ?: emptyMap() }
    GlassCard {
        Text("مقایسه با دوره دیگر", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            others.forEach { p -> FilterChip(selected = otherId == p.id, onClick = { otherId = p.id }, label = { Text(p.name) }) }
        }
        if (otherId != null) {
            Spacer(Modifier.height(6.dp))
            st.habitStats.forEach { s ->
                val o = other[s.habit.id]
                Text(
                    "${s.habit.name}: ${Fa.percent(s.adherence)} در این دوره، ${if (o == null) "ثبت نشده" else Fa.percent(o)} در دوره دیگر",
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp)
                )
            }
        }
    }
}
