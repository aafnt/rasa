package com.rasa.app.feature.tracker

import com.rasa.app.core.common.CollectMessages
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.rasa.app.core.common.BaseViewModel
import com.rasa.app.core.common.DateUtils
import com.rasa.app.core.common.Fa
import com.rasa.app.core.common.Jalali
import com.rasa.app.core.common.rasaViewModel
import com.rasa.app.core.database.entity.*
import com.rasa.app.core.design.*
import com.rasa.app.data.AppContainer
import com.rasa.app.domain.DayStatus
import com.rasa.app.domain.Stats
import com.rasa.app.feature.common.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*

/** یک ردیف جدول: عادت یا شاخص */
sealed interface TrackerItem {
    val name: String
    val categoryId: Long?
    val color: Int
    data class HabitItem(val habit: Habit) : TrackerItem {
        override val name get() = habit.name
        override val categoryId get() = habit.categoryId
        override val color get() = habit.colorArgb
    }
    data class MetricItem(val metric: MetricDefinition) : TrackerItem {
        override val name get() = metric.name
        override val categoryId get() = metric.categoryId
        override val color get() = metric.colorArgb
    }
}

data class TrackerState(
    val ctx: PeriodContext? = null,
    val today: Long = DateUtils.today(),
    val weekStart: Long = DateUtils.weekStart(DateUtils.today()),
    val habitEntries: Map<Long, Map<Long, List<DailyHabitEntry>>> = emptyMap(),
    val metricEntries: Map<Long, Map<Long, List<DailyMetricEntry>>> = emptyMap(),
    val review: WeeklyReview? = null,
    val loading: Boolean = true
) {
    val period: TrackingPeriod? get() = ctx?.period
    val minWeek: Long get() = period?.let { DateUtils.weekStart(it.startDate) } ?: weekStart
    val maxWeek: Long get() = period?.let { DateUtils.weekStart(it.endDate) } ?: weekStart
    val items: List<TrackerItem> get() = ctx?.let { c ->
        c.habits.map { TrackerItem.HabitItem(it) } + c.metrics.filter { it.showInTable }.map { TrackerItem.MetricItem(it) }
    }.orEmpty()
}

@OptIn(ExperimentalCoroutinesApi::class)
class TrackerViewModel(private val c: AppContainer) : BaseViewModel() {
    private val chosenWeek = MutableStateFlow<Long?>(null)
    private val reviewVersion = MutableStateFlow(0)
    val container: AppContainer get() = c

    private val base = combine(c.periodContext(), todayFlow(), chosenWeek) { ctx, today, chosen ->
        val p = ctx.period
        val week = when {
            p == null -> DateUtils.weekStart(today)
            chosen != null -> chosen.coerceIn(DateUtils.weekStart(p.startDate), DateUtils.weekStart(p.endDate))
            else -> DateUtils.weekStart(today.coerceIn(p.startDate, p.endDate))
        }
        Triple(ctx, today, week)
    }

    private val hEntries = base.flatMapLatest { (ctx, _, week) ->
        ctx.period?.let { c.entries.observeHabitEntries(it.id, week, week + 6) } ?: flowOf(emptyList())
    }
    private val mEntries = base.flatMapLatest { (ctx, _, week) ->
        ctx.period?.let { c.entries.observeMetricEntries(it.id, week, week + 6) } ?: flowOf(emptyList())
    }
    private val reviewFlow = combine(base, reviewVersion) { b, _ -> b }.mapLatest { (ctx, _, week) ->
        ctx.period?.let { c.reviews.get(it.id, week) }
    }

    val state: StateFlow<TrackerState> = combine(base, hEntries, mEntries, reviewFlow) { (ctx, today, week), h, m, review ->
        TrackerState(
            ctx = ctx, today = today, weekStart = week,
            habitEntries = h.groupBy { it.habitId }.mapValues { (_, v) -> v.groupBy { it.date } },
            metricEntries = m.groupBy { it.metricId }.mapValues { (_, v) -> v.groupBy { it.date } },
            review = review, loading = false
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TrackerState())

    fun goToWeek(week: Long) { chosenWeek.value = week }

    fun cycle(h: Habit, periodId: Long, date: Long) = launchSafe { c.entries.cycleBoolean(h.id, periodId, date) }

    fun saveReview(periodId: Long, week: Long, good: String, challenges: String, blockers: String, next: String) = launchSafe(
        onDone = { say("جمع‌بندی هفتگی ذخیره شد"); reviewVersion.value++ }
    ) {
        c.reviews.save(WeeklyReview(periodId = periodId, weekStartDate = week, good = good, challenges = challenges, blockers = blockers, nextChange = next))
    }
}

private val NAME_W = 124.dp
private val CELL_W = 48.dp
private val GOAL_W = 84.dp
private val ROW_H = 46.dp

@Composable
fun TrackerScreen(onOpenPeriods: () -> Unit, onOpenHabits: () -> Unit) {
    val vm = rasaViewModel { TrackerViewModel(it) }
    val st by vm.state.collectAsStateWithLifecycle()
    val snack = LocalSnackbar.current
    CollectMessages(vm.messages) { snack.showSnackbar(it) }

    var habitDialog by remember { mutableStateOf<Pair<Habit, Long>?>(null) }
    var metricDialog by remember { mutableStateOf<Pair<MetricDefinition, Long>?>(null) }
    val period = st.period

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Text("جدول پیگیری", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(16.dp, 12.dp, 16.dp, 0.dp))
        when {
            st.loading -> Unit
            period == null -> GlassCard(Modifier.padding(16.dp)) {
                EmptyState(Icons.Rounded.GridView, "دوره‌ای ساخته نشده است", "ابتدا یک دوره پیگیری بسازید.", "ساخت دوره", onOpenPeriods)
            }
            st.items.isEmpty() -> GlassCard(Modifier.padding(16.dp)) {
                EmptyState(Icons.Rounded.GridView, "جدول خالی است", "جدول به‌صورت خودکار از عادت‌ها و شاخص‌هایی که خودتان تعریف می‌کنید ساخته می‌شود.", "افزودن عادت", onOpenHabits)
            }
            else -> {
                WeekNavigator(st, vm)
                WeekTable(st, period,
                    onHabitCycle = { h, d -> vm.cycle(h, period.id, d) },
                    onHabitDialog = { h, d -> habitDialog = h to d },
                    onMetricDialog = { m, d -> metricDialog = m to d })
                ReviewSection(st, period, vm)
            }
        }
    }

    habitDialog?.let { (h, d) ->
        if (period != null) HabitEntryDialog(h, period.id, d, vm.container) { habitDialog = null }
    }
    metricDialog?.let { (m, d) ->
        if (period != null) MetricEntryDialog(m, period.id, d, vm.container) { metricDialog = null }
    }
}

@Composable
private fun WeekNavigator(st: TrackerState, vm: TrackerViewModel) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(enabled = st.weekStart < st.maxWeek, onClick = { vm.goToWeek(st.weekStart + 7) }) {
            // در حالت راست‌به‌چپ، «هفته بعد» سمت چپ است
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "هفته بعد")
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${Fa.dateShort(st.weekStart)} تا ${Fa.dateShort(st.weekStart + 6)}", style = MaterialTheme.typography.titleMedium)
            val weekNo = (st.weekStart - st.minWeek) / 7 + 1
            Text("هفته ${Fa.n(weekNo)} دوره", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(enabled = st.weekStart > st.minWeek, onClick = { vm.goToWeek(st.weekStart - 7) }) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "هفته قبل")
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WeekTable(
    st: TrackerState, period: TrackingPeriod,
    onHabitCycle: (Habit, Long) -> Unit, onHabitDialog: (Habit, Long) -> Unit, onMetricDialog: (MetricDefinition, Long) -> Unit
) {
    val ctx = st.ctx ?: return
    val dark = LocalRasaColors.current.isDark
    val x = LocalRasaColors.current
    val groups = remember(st.items, ctx.categories) {
        val order = ctx.categories.map { it.id }
        st.items.groupBy { it.categoryId?.takeIf { id -> id in order } }
            .toList().sortedBy { (id, _) -> if (id == null) Int.MAX_VALUE else order.indexOf(id) }
    }
    val days = (0..6).map { st.weekStart + it }

    Column(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
        // سرستون
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("عادت / شاخص", Modifier.width(NAME_W).padding(horizontal = 8.dp), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            days.forEachIndexed { i, d ->
                val isToday = d == st.today
                Column(
                    Modifier.width(CELL_W).padding(2.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (isToday) MaterialTheme.colorScheme.primary else Color.Transparent).padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(Jalali.weekdayNames[i], style = MaterialTheme.typography.labelSmall, maxLines = 1,
                        color = if (isToday) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(Fa.n(Jalali.fromEpochDay(d).day), style = MaterialTheme.typography.labelLarge,
                        color = if (isToday) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                }
            }
            Text("هدف", Modifier.width(GOAL_W).padding(horizontal = 8.dp), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }

        groups.forEach { (catId, rows) ->
            val cat = ctx.category(catId)
            val catColor = cat?.let { Color(it.colorArgb) } ?: MaterialTheme.colorScheme.outline
            Spacer(Modifier.height(6.dp))
            Row(
                Modifier.clip(RoundedCornerShape(12.dp)).background(catColor.copy(alpha = if (dark) 0.35f else 0.85f))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) { Text(cat?.name ?: "بدون دسته‌بندی", style = MaterialTheme.typography.labelLarge, color = Color.White) }
            rows.forEach { item ->
                val pastel = RasaPalette.pastel(catColor.toArgb(), dark).compositeOver(MaterialTheme.colorScheme.surface)
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.width(NAME_W).height(ROW_H).clip(RoundedCornerShape(14.dp)).background(pastel).padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(Color(item.color)))
                        Spacer(Modifier.width(6.dp))
                        Text(item.name, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    days.forEach { d ->
                        val inPeriod = d in period.startDate..period.endDate
                        val future = d > st.today
                        when (item) {
                            is TrackerItem.HabitItem -> {
                                val h = item.habit
                                val entries = st.habitEntries[h.id]?.get(d).orEmpty()
                                val result = Stats.dayResult(h, entries)
                                val applicable = Stats.isApplicable(h, d)
                                val enabled = inPeriod && !future && applicable
                                Cell(
                                    text = if (!applicable && inPeriod) "–" else habitCellText(h, result),
                                    color = if (enabled) cellColor(result.status, x.success, x.warning, x.danger, MaterialTheme.colorScheme.onSurface) else MaterialTheme.colorScheme.outline,
                                    background = if (result.status == DayStatus.UNRECORDED) pastel else cellColor(result.status, x.success, x.warning, x.danger, pastel).copy(alpha = 0.16f).compositeOver(pastel),
                                    enabled = enabled,
                                    onClick = { if (h.type == HabitType.BOOLEAN) onHabitCycle(h, d) else onHabitDialog(h, d) },
                                    onLongClick = { onHabitDialog(h, d) }
                                )
                            }
                            is TrackerItem.MetricItem -> {
                                val m = item.metric
                                val entries = st.metricEntries[m.id]?.get(d).orEmpty()
                                val enabled = inPeriod && !future
                                Cell(
                                    text = metricCellText(m, entries),
                                    color = if (enabled) Color(m.colorArgb) else MaterialTheme.colorScheme.outline,
                                    background = if (entries.isEmpty()) pastel else Color(m.colorArgb).copy(alpha = 0.14f).compositeOver(pastel),
                                    enabled = enabled,
                                    onClick = { onMetricDialog(m, d) },
                                    onLongClick = { onMetricDialog(m, d) }
                                )
                            }
                        }
                    }
                    val goal = when (item) {
                        is TrackerItem.HabitItem -> goalText(item.habit)
                        is TrackerItem.MetricItem -> item.metric.targetValue?.let { "${Fa.n(it, 1)} ${metricUnit(item.metric)}".trim() } ?: "—"
                    }
                    Text(goal, Modifier.width(GOAL_W).padding(horizontal = 4.dp), style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                }
            }
        }
    }
    Text(
        "ضربه روی سلول: ثبت سریع (برای عادت‌های بله/خیر: انجام شد ← انجام نشد ← پاک‌کردن). لمس طولانی: جزئیات و علت.",
        Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

private fun cellColor(s: DayStatus, success: Color, warning: Color, danger: Color, neutral: Color): Color =
    statusColor(s, success, warning, danger, neutral)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Cell(text: String, color: Color, background: Color, enabled: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    Box(
        Modifier.padding(2.dp).size(CELL_W - 4.dp, ROW_H).clip(RoundedCornerShape(12.dp)).background(background)
            .alpha(if (enabled) 1f else 0.45f)
            .combinedClickable(enabled = enabled, onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = color, style = MaterialTheme.typography.labelLarge, maxLines = 1, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ReviewSection(st: TrackerState, period: TrackingPeriod, vm: TrackerViewModel) {
    val r = st.review
    var good by remember(st.weekStart, r?.id, r?.updatedAt) { mutableStateOf(r?.good.orEmpty()) }
    var challenges by remember(st.weekStart, r?.id, r?.updatedAt) { mutableStateOf(r?.challenges.orEmpty()) }
    var blockers by remember(st.weekStart, r?.id, r?.updatedAt) { mutableStateOf(r?.blockers.orEmpty()) }
    var next by remember(st.weekStart, r?.id, r?.updatedAt) { mutableStateOf(r?.nextChange.orEmpty()) }
    GlassCard(Modifier.padding(16.dp)) {
        Text("جمع‌بندی هفته", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            RasaTextField(good, { good = it }, "چه چیزهایی خوب پیش رفت؟", singleLine = false, minLines = 2)
            RasaTextField(challenges, { challenges = it }, "چه چالش‌هایی داشتم؟", singleLine = false, minLines = 2)
            RasaTextField(blockers, { blockers = it }, "چه عواملی مانع پیشرفت من شدند؟", singleLine = false, minLines = 2)
            RasaTextField(next, { next = it }, "هفته آینده چه تغییر کوچکی ایجاد می‌کنم؟", singleLine = false, minLines = 2)
            Button(onClick = { vm.saveReview(period.id, st.weekStart, good, challenges, blockers, next) }, modifier = Modifier.fillMaxWidth()) {
                Text("ذخیره جمع‌بندی")
            }
        }
    }
}
