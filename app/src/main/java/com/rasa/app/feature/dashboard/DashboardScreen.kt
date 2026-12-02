package com.rasa.app.feature.dashboard

import com.rasa.app.core.common.CollectMessages
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.style.TextAlign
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
import com.rasa.app.data.PrefRepository
import com.rasa.app.domain.DayStatus
import com.rasa.app.domain.EventDetail
import com.rasa.app.domain.Stats
import com.rasa.app.feature.common.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*

enum class DashCard(val key: String, val title: String) {
    PROGRESS("progress", "پیشرفت دوره"),
    HABITS("habits", "عادت‌های امروز"),
    METRICS("metrics", "شاخص‌های امروز"),
    EVENTS("events", "وقایع امروز"),
    SUMMARY("summary", "خلاصه وضعیت روز")
}

data class HabitToday(val habit: Habit, val result: com.rasa.app.domain.DayResult, val applicable: Boolean)
data class MetricToday(val metric: MetricDefinition, val entries: List<DailyMetricEntry>)

data class DashboardState(
    val loading: Boolean = true,
    val ctx: PeriodContext? = null,
    val today: Long = DateUtils.today(),
    val habits: List<HabitToday> = emptyList(),
    val metrics: List<MetricToday> = emptyList(),
    val events: List<EventDetail> = emptyList(),
    val hidden: Set<String> = emptySet()
) {
    val period: TrackingPeriod? get() = ctx?.period
    val dayNumber: Int get() = period?.let { (today - it.startDate + 1).toInt() } ?: 0
    val notStarted: Boolean get() = period?.let { today < it.startDate } ?: false
    val daysLeft: Int get() = period?.let { (it.endDate - today).toInt().coerceAtLeast(0) } ?: 0
    val progress: Float get() = period?.let {
        ((today - it.startDate + 1).toFloat() / it.durationDays).coerceIn(0f, 1f)
    } ?: 0f
    val applicableHabits: List<HabitToday> get() = habits.filter { it.applicable }
    val doneCount: Int get() = applicableHabits.count { it.result.status == DayStatus.DONE }
}

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModel(private val c: AppContainer) : BaseViewModel() {
    private val ctxToday = combine(c.periodContext(), todayFlow()) { ctx, t -> ctx to t }

    private val habitEntries = ctxToday.flatMapLatest { (ctx, t) ->
        ctx.period?.let { c.entries.observeHabitEntries(it.id, t, t) } ?: flowOf(emptyList())
    }
    private val metricEntries = ctxToday.flatMapLatest { (ctx, t) ->
        ctx.period?.let { c.entries.observeMetricEntries(it.id, t, t) } ?: flowOf(emptyList())
    }

    val state: StateFlow<DashboardState> = combine(
        ctxToday, habitEntries, metricEntries, c.journal.events, c.prefs.observeSet(PrefRepository.HIDDEN_DASHBOARD_CARDS)
    ) { (ctx, t), hEntries, mEntries, events, hidden ->
        val byHabit = hEntries.groupBy { it.habitId }
        val byMetric = mEntries.groupBy { it.metricId }
        DashboardState(
            loading = false, ctx = ctx, today = t,
            habits = ctx.habits.map { h ->
                HabitToday(h, Stats.dayResult(h, byHabit[h.id].orEmpty()), Stats.isApplicable(h, t))
            },
            metrics = ctx.metrics.filter { it.showOnDashboard }.map { MetricToday(it, byMetric[it.id].orEmpty()) },
            events = events.filter { it.event.date == t },
            hidden = hidden
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardState())

    val container: AppContainer get() = c

    fun quickToggle(h: Habit, periodId: Long, date: Long) = launchSafe {
        c.entries.cycleBoolean(h.id, periodId, date)
    }

    fun quickAdd(h: Habit, periodId: Long, date: Long, delta: Double) = launchSafe {
        c.entries.addQuickValue(h, periodId, date, delta)
    }

    fun toggleCard(card: DashCard, visible: Boolean) = launchSafe {
        val cur = state.value.hidden
        c.prefs.putSet(PrefRepository.HIDDEN_DASHBOARD_CARDS, if (visible) cur - card.key else cur + card.key)
    }
}

@Composable
fun DashboardScreen(onOpenPeriods: () -> Unit, onOpenHabits: () -> Unit, onOpenMetrics: () -> Unit, onOpenJournal: () -> Unit) {
    val vm = rasaViewModel { DashboardViewModel(it) }
    val st by vm.state.collectAsStateWithLifecycle()
    val snack = LocalSnackbar.current
    CollectMessages(vm.messages) { snack.showSnackbar(it) }

    var habitDialog by remember { mutableStateOf<Habit?>(null) }
    var metricDialog by remember { mutableStateOf<MetricDefinition?>(null) }
    var customize by remember { mutableStateOf(false) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { DashHeader(st, onCustomize = { customize = true }) }
        val period = st.period
        when {
            st.loading -> Unit
            period == null -> item {
                GlassCard {
                    EmptyState(
                        Icons.Rounded.AutoAwesome, "دوره‌ای ساخته نشده است",
                        "برای شروع، یک دوره پیگیری بسازید؛ سپس عادت‌ها و شاخص‌های دلخواه خود را تعریف کنید.",
                        "ساخت دوره جدید", onOpenPeriods
                    )
                }
            }
            else -> {
                if (st.notStarted) item {
                    GlassCard(tint = MaterialTheme.colorScheme.tertiaryContainer) {
                        Text("این دوره از ${Fa.dateLong(period.startDate)} شروع می‌شود.", color = MaterialTheme.colorScheme.onTertiaryContainer)
                    }
                }
                if (DashCard.PROGRESS.key !in st.hidden) item { ProgressCard(st) }
                if (DashCard.SUMMARY.key !in st.hidden && st.applicableHabits.isNotEmpty()) item { SummaryCard(st) }

                if (DashCard.HABITS.key !in st.hidden) {
                    if (st.habits.isEmpty()) item {
                        GlassCard {
                            EmptyState(Icons.Rounded.AutoAwesome, "هنوز عادتی تعریف نکرده‌اید",
                                "هر رفتاری را که می‌خواهید دنبال کنید خودتان بسازید.", "افزودن عادت", onOpenHabits)
                        }
                    } else {
                        item { SectionTitle("عادت‌های امروز") }
                        items(st.habits, key = { "h${it.habit.id}" }) { ht ->
                            HabitRow(
                                ht, enabled = !st.notStarted,
                                onToggle = { vm.quickToggle(ht.habit, period.id, st.today) },
                                onPlus = { vm.quickAdd(ht.habit, period.id, st.today, 1.0) },
                                onOpen = { habitDialog = ht.habit }
                            )
                        }
                    }
                }

                if (DashCard.METRICS.key !in st.hidden && st.metrics.isNotEmpty()) {
                    item { SectionTitle("شاخص‌های امروز") }
                    items(st.metrics, key = { "m${it.metric.id}" }) { mt ->
                        MetricRow(mt) { if (!st.notStarted) metricDialog = mt.metric }
                    }
                }

                if (DashCard.EVENTS.key !in st.hidden) {
                    item {
                        Column {
                            SectionTitle("وقایع امروز", action = { TextButton(onClick = onOpenJournal) { Text("دفتر وقایع") } })
                            if (st.events.isEmpty()) {
                                Text("واقعه‌ای برای امروز ثبت نشده است.", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    items(st.events, key = { "e${it.event.id}" }) { ev -> EventMini(ev) }
                }
            }
        }
    }

    val period = st.period
    habitDialog?.let { h ->
        if (period != null) HabitEntryDialog(h, period.id, st.today, vm.container) { habitDialog = null }
    }
    metricDialog?.let { m ->
        if (period != null) MetricEntryDialog(m, period.id, st.today, vm.container) { metricDialog = null }
    }
    if (customize) {
        AlertDialog(
            onDismissRequest = { customize = false },
            title = { Text("شخصی‌سازی کارت‌ها") },
            text = {
                Column {
                    DashCard.entries.forEach { card ->
                        SwitchRow(card.title, checked = card.key !in st.hidden) { vm.toggleCard(card, it) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { customize = false }) { Text("تأیید") } }
        )
    }
}

@Composable
private fun DashHeader(st: DashboardState, onCustomize: () -> Unit) {
    val x = LocalRasaColors.current
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(x.headerBrush).padding(20.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("رَسا", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.8f))
                    Text(Fa.dateLong(st.today), style = MaterialTheme.typography.titleLarge, color = Color.White)
                }
                IconButton(onClick = onCustomize) { Icon(Icons.Rounded.Tune, "شخصی‌سازی", tint = Color.White) }
            }
            st.period?.let { p ->
                Spacer(Modifier.height(8.dp))
                Text(p.name, style = MaterialTheme.typography.titleMedium, color = Color.White)
                if (!st.notStarted) {
                    Text(
                        "روز ${Fa.n(st.dayNumber.coerceAtMost(p.durationDays))} از ${Fa.n(p.durationDays)} · ${Fa.n(st.daysLeft)} روز باقی‌مانده",
                        style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.9f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ProgressCard(st: DashboardState) {
    val p = st.period ?: return
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProgressRing(st.progress, Modifier.size(84.dp)) {
                Text(Fa.percent(st.progress * 100.0), style = MaterialTheme.typography.titleSmall)
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("پیشرفت دوره", style = MaterialTheme.typography.titleMedium)
                Text("تاریخ پایان: ${Fa.date(p.endDate)}", style = MaterialTheme.typography.bodySmall)
                Text("عادت‌های تعریف‌شده: ${Fa.n(st.habits.size)}", style = MaterialTheme.typography.bodySmall)
                Text("انجام‌شده امروز: ${Fa.n(st.doneCount)} از ${Fa.n(st.applicableHabits.size)}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun SummaryCard(st: DashboardState) {
    val total = st.applicableHabits.size
    val done = st.doneCount
    val partial = st.applicableHabits.count { it.result.status == DayStatus.PARTIAL }
    val notDone = st.applicableHabits.count { it.result.status == DayStatus.NOT_DONE }
    val x = LocalRasaColors.current
    GlassCard {
        Text("خلاصه وضعیت روز", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { if (total == 0) 0f else done.toFloat() / total },
            modifier = Modifier.fillMaxWidth().height(10.dp).clip(CircleShape),
            color = x.success, trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatPill("انجام‌شده", Fa.n(done), x.success, Modifier.weight(1f))
            StatPill("ناقص", Fa.n(partial), x.warning, Modifier.weight(1f))
            StatPill("انجام‌نشده", Fa.n(notDone), x.danger, Modifier.weight(1f))
            StatPill("ثبت‌نشده", Fa.n(total - done - partial - notDone), MaterialTheme.colorScheme.outline, Modifier.weight(1f))
        }
    }
}

@Composable
private fun HabitRow(ht: HabitToday, enabled: Boolean, onToggle: () -> Unit, onPlus: () -> Unit, onOpen: () -> Unit) {
    val h = ht.habit
    val color = Color(h.colorArgb)
    val tint = statusTint(ht.result.status)
    GlassCard(onClick = onOpen, tint = RasaPalette.pastel(h.colorArgb, LocalRasaColors.current.isDark)
        .compositeOver(MaterialTheme.colorScheme.surface)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(42.dp).clip(CircleShape).background(color.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) { Icon(RasaIcons.get(h.icon), null, tint = color) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(h.name, style = MaterialTheme.typography.titleSmall)
                val sub = when {
                    !ht.applicable -> "امروز روز فعال این عادت نیست"
                    ht.result.status == DayStatus.UNRECORDED -> if (h.dailyGoal != null) "هدف: ${goalText(h)}" else "ثبت نشده"
                    else -> habitCellText(h, ht.result).let { t ->
                        if (h.type == HabitType.BOOLEAN) "" else "$t ${habitUnit(h)}".trim()
                    }
                }
                if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            when {
                !ht.applicable || !enabled -> Unit
                h.type == HabitType.BOOLEAN -> StatusToggle(ht.result.status, tint, onToggle)
                h.type == HabitType.COUNT -> FilledTonalIconButton(onClick = onPlus) { Text("+۱") }
                else -> StatusDot(ht.result.status, tint)
            }
        }
    }
}

@Composable
private fun StatusDot(status: DayStatus, tint: Color) {
    val c = if (status == DayStatus.UNRECORDED) MaterialTheme.colorScheme.outlineVariant else tint
    Box(Modifier.size(14.dp).clip(CircleShape).background(c))
}

@Composable
private fun StatusToggle(status: DayStatus, tint: Color, onClick: () -> Unit) {
    val label = when (status) {
        DayStatus.DONE -> "✓"
        DayStatus.PARTIAL -> "◐"
        DayStatus.NOT_DONE -> "✗"
        DayStatus.UNRECORDED -> ""
    }
    val bg by animateColorAsStateRasa(if (status == DayStatus.UNRECORDED) MaterialTheme.colorScheme.surfaceVariant else tint)
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(bg).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color.White, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }
}

@Composable
private fun animateColorAsStateRasa(target: Color): State<Color> =
    androidx.compose.animation.animateColorAsState(target, animationSpec = rasaSpec(300), label = "status")

@Composable
private fun MetricRow(mt: MetricToday, onClick: () -> Unit) {
    val m = mt.metric
    val color = Color(m.colorArgb)
    GlassCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(CircleShape).background(color.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                Icon(RasaIcons.get(m.icon), null, tint = color)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(m.name, style = MaterialTheme.typography.titleSmall)
                m.targetValue?.let {
                    Text("هدف: ${Fa.n(it, 2)} ${metricUnit(m)}".trim(), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            val shown = metricCellText(m, mt.entries)
            Text(
                if (shown.isEmpty()) "ثبت" else "$shown ${metricUnit(m)}".trim(),
                style = MaterialTheme.typography.titleMedium,
                color = if (shown.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else color
            )
        }
    }
}

@Composable
private fun EventMini(ev: EventDetail) {
    GlassCard {
        Text(ev.event.title, style = MaterialTheme.typography.titleSmall)
        Text(
            Fa.time(DateUtils.minutesOfDayOfMillis(ev.event.dateTime)) + if (ev.event.mood.isNotBlank()) " · ${ev.event.mood}" else "",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (ev.causes.isNotEmpty()) Text("علت: " + ev.causes.joinToString("، ") { it.name }, style = MaterialTheme.typography.bodySmall)
    }
}
