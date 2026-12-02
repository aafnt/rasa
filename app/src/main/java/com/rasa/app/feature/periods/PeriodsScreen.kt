package com.rasa.app.feature.periods

import com.rasa.app.core.common.CollectMessages
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.MoreVert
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
import com.rasa.app.data.PeriodSelection
import com.rasa.app.feature.common.*
import kotlinx.coroutines.flow.*

data class PeriodsState(
    val periods: List<TrackingPeriod> = emptyList(),
    val selectedId: Long? = null,
    val habits: List<Habit> = emptyList(),
    val metrics: List<MetricDefinition> = emptyList()
)

class PeriodsViewModel(private val c: AppContainer) : BaseViewModel() {
    val state: StateFlow<PeriodsState> = combine(c.periods.periods, c.periods.selectedPeriod, c.habits.habits, c.metrics.metrics) { ps, sel, h, m ->
        PeriodsState(ps, sel?.id, h.filter { !it.isArchived }, m.filter { !it.isArchived })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PeriodsState())

    val container: AppContainer get() = c

    fun select(p: TrackingPeriod) = launchSafe(onDone = { say("«${p.name}» دوره جاری شد") }) { c.periods.select(p.id) }
    fun setStatus(p: TrackingPeriod, s: PeriodStatus, msg: String) = launchSafe(onDone = { say(msg) }) { c.periods.setStatus(p.id, s) }
    fun delete(p: TrackingPeriod) = launchSafe(onDone = { say("دوره و ثبت‌هایش حذف شد") }) { c.periods.deletePermanently(p.id) }

    fun create(name: String, start: Long, days: Int, note: String, copyFrom: Long?, sel: PeriodSelection, onDone: () -> Unit) = launchSafe(onDone = onDone) {
        val id = c.periods.create(name, start, days, note, copyFromPeriodId = copyFrom, habitIds = sel.habitIds, metricIds = sel.metricIds)
        // دوره تازه ساخته‌شده جاری می‌شود تا کاربر بلافاصله شروع به ثبت کند
        c.periods.select(id)
    }

    fun update(p: TrackingPeriod, sel: PeriodSelection, onDone: () -> Unit) = launchSafe(onDone = onDone) {
        c.periods.update(p)
        c.periods.setSelection(p.id, sel)
    }

    suspend fun selectionOf(id: Long): PeriodSelection = c.periods.selection(id)
    suspend fun get(id: Long): TrackingPeriod? = c.periods.get(id)
}

private fun statusText(s: PeriodStatus) = when (s) {
    PeriodStatus.ACTIVE -> "فعال"
    PeriodStatus.PAUSED -> "متوقف‌شده"
    PeriodStatus.ENDED -> "پایان‌یافته"
    PeriodStatus.ARCHIVED -> "آرشیو"
}

@Composable
fun PeriodsScreen(onBack: () -> Unit, onAdd: () -> Unit, onEdit: (Long) -> Unit, onReport: (Long) -> Unit) {
    val vm = rasaViewModel { PeriodsViewModel(it) }
    val st by vm.state.collectAsStateWithLifecycle()
    val snack = LocalSnackbar.current
    CollectMessages(vm.messages) { snack.showSnackbar(it) }
    var tab by remember { mutableIntStateOf(0) }
    var deleting by remember { mutableStateOf<TrackingPeriod?>(null) }
    val shown = st.periods.filter { (it.status == PeriodStatus.ARCHIVED) == (tab == 1) }
    val today = DateUtils.today()

    Scaffold(
        containerColor = Color.Transparent,
        topBar = { RasaTopBar("دوره‌های پیگیری", onBack) },
        floatingActionButton = { ExtendedFloatingActionButton(onClick = onAdd, icon = { Icon(Icons.Rounded.Add, null) }, text = { Text("دوره جدید") }) }
    ) { pad ->
        Column(Modifier.padding(pad)) {
            TabRow(selectedTabIndex = tab, containerColor = Color.Transparent) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("دوره‌ها") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("آرشیو") })
            }
            if (shown.isEmpty()) {
                EmptyState(Icons.Rounded.DateRange, if (tab == 0) "هنوز دوره‌ای نساخته‌اید" else "دوره‌ای در آرشیو نیست",
                    "هر دوره (مثلاً ۲۱ روزه) مجموعه‌ای مستقل از ثبت‌هاست و با ساخت دوره جدید، اطلاعات قبلی حذف نمی‌شود.",
                    if (tab == 0) "ساخت دوره" else null, if (tab == 0) onAdd else null)
            } else LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(shown, key = { it.id }) { p ->
                    var menu by remember { mutableStateOf(false) }
                    val current = p.id == st.selectedId
                    val day = (today - p.startDate + 1).toInt().coerceIn(0, p.durationDays)
                    GlassCard(onClick = { vm.select(p) }, tint = if (current) MaterialTheme.colorScheme.primaryContainer else null) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(p.name, style = MaterialTheme.typography.titleMedium)
                                Text("${Fa.date(p.startDate)} تا ${Fa.date(p.endDate)} · ${Fa.n(p.durationDays)} روز", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    statusText(p.status) + if (current) " · دوره جاری" else "",
                                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Box {
                                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "گزینه‌ها") }
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    DropdownMenuItem(text = { Text("گزارش دوره") }, onClick = { menu = false; onReport(p.id) })
                                    if (p.status != PeriodStatus.ARCHIVED) {
                                        DropdownMenuItem(text = { Text("جاری کردن") }, onClick = { menu = false; vm.select(p) })
                                        DropdownMenuItem(text = { Text("ویرایش") }, onClick = { menu = false; onEdit(p.id) })
                                        when (p.status) {
                                            PeriodStatus.ACTIVE -> {
                                                DropdownMenuItem(text = { Text("توقف موقت") }, onClick = { menu = false; vm.setStatus(p, PeriodStatus.PAUSED, "دوره متوقف شد") })
                                                DropdownMenuItem(text = { Text("پایان دادن به دوره") }, onClick = { menu = false; vm.setStatus(p, PeriodStatus.ENDED, "دوره پایان یافت") })
                                            }
                                            PeriodStatus.PAUSED -> {
                                                DropdownMenuItem(text = { Text("ادامه دوره") }, onClick = { menu = false; vm.setStatus(p, PeriodStatus.ACTIVE, "دوره دوباره فعال شد") })
                                                DropdownMenuItem(text = { Text("پایان دادن به دوره") }, onClick = { menu = false; vm.setStatus(p, PeriodStatus.ENDED, "دوره پایان یافت") })
                                            }
                                            PeriodStatus.ENDED -> DropdownMenuItem(text = { Text("فعال‌سازی دوباره") }, onClick = { menu = false; vm.setStatus(p, PeriodStatus.ACTIVE, "دوره دوباره فعال شد") })
                                            else -> Unit
                                        }
                                        DropdownMenuItem(text = { Text("انتقال به آرشیو") }, onClick = { menu = false; vm.setStatus(p, PeriodStatus.ARCHIVED, "دوره آرشیو شد") })
                                    } else {
                                        DropdownMenuItem(text = { Text("خارج کردن از آرشیو") }, onClick = { menu = false; vm.setStatus(p, PeriodStatus.ENDED, "دوره از آرشیو خارج شد") })
                                    }
                                    DropdownMenuItem(text = { Text("حذف کامل…", color = MaterialTheme.colorScheme.error) }, onClick = { menu = false; deleting = p })
                                }
                            }
                        }
                        if (p.status != PeriodStatus.ARCHIVED && today >= p.startDate) {
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(progress = { day.toFloat() / p.durationDays }, Modifier.fillMaxWidth())
                            Text("روز ${Fa.n(day)} از ${Fa.n(p.durationDays)}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
        }
    }
    deleting?.let { p ->
        ConfirmDialog("حذف کامل «${p.name}»",
            "این دوره و تمام ثبت‌های روزانه و جمع‌بندی‌های هفتگی‌اش برای همیشه پاک می‌شود. اگر می‌خواهید فقط کنار برود، آرشیو کنید.",
            "حذف کامل", danger = true, onConfirm = { vm.delete(p); deleting = null }, onDismiss = { deleting = null })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PeriodEditScreen(periodId: Long, onBack: () -> Unit) {
    val vm = rasaViewModel(key = "period-edit-$periodId") { PeriodsViewModel(it) }
    val st by vm.state.collectAsStateWithLifecycle()
    val snack = LocalSnackbar.current
    CollectMessages(vm.messages) { snack.showSnackbar(it) }
    val loaded by produceState<Triple<Boolean, TrackingPeriod?, PeriodSelection>>(Triple(false, null, PeriodSelection(null, null)), periodId) {
        value = if (periodId == 0L) Triple(true, null, PeriodSelection(null, null)) else Triple(true, vm.get(periodId), vm.selectionOf(periodId))
    }

    Scaffold(containerColor = Color.Transparent, topBar = { RasaTopBar(if (periodId == 0L) "دوره جدید" else "ویرایش دوره", onBack) }) { pad ->
        if (!loaded.first) { Box(Modifier.padding(pad).fillMaxSize()) { CircularProgressIndicator(Modifier.padding(32.dp)) }; return@Scaffold }
        val p0 = loaded.second
        val sel0 = loaded.third

        var name by remember { mutableStateOf(p0?.name.orEmpty()) }
        var start by remember { mutableLongStateOf(p0?.startDate ?: DateUtils.today()) }
        var days by remember { mutableIntStateOf(p0?.durationDays ?: 21) }
        var customDays by remember { mutableStateOf<Double?>(null) }
        var note by remember { mutableStateOf(p0?.note.orEmpty()) }
        var copyFrom by remember { mutableStateOf<Long?>(null) }
        var manual by remember { mutableStateOf(sel0.habitIds != null || sel0.metricIds != null) }
        var habitIds by remember { mutableStateOf(sel0.habitIds ?: emptySet()) }
        var metricIds by remember { mutableStateOf(sel0.metricIds ?: emptySet()) }
        val presets = listOf(7, 14, 21, 30, 60, 90)

        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp).imePadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            RasaTextField(name, { name = it }, "نام دوره", supporting = "مثلاً «۲۱ روز اول»")
            DateField("تاریخ شروع", start, { start = it })
            Text("مدت دوره", style = MaterialTheme.typography.labelLarge)
            ChoiceChips(presets.map { it to "${Fa.n(it)} روز" }, days.takeIf { customDays == null }) { days = it; customDays = null }
            NumberField(customDays, { customDays = it; it?.toInt()?.let { d -> days = d } }, "یا تعداد روز دلخواه", suffix = "روز")
            Text("پایان دوره: ${Fa.dateLong(start + days - 1)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            RasaTextField(note, { note = it }, "یادداشت (اختیاری)", singleLine = false, minLines = 2)

            if (periodId == 0L && st.periods.isNotEmpty()) {
                Text("کپی تنظیمات از دوره قبلی (اختیاری)", style = MaterialTheme.typography.labelLarge)
                Text("فقط فهرست عادت‌ها و شاخص‌های انتخاب‌شده کپی می‌شود؛ هیچ ثبتی منتقل نمی‌شود.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = copyFrom == null, onClick = { copyFrom = null }, label = { Text("بدون کپی") })
                    st.periods.forEach { p -> FilterChip(selected = copyFrom == p.id, onClick = { copyFrom = p.id; manual = false }, label = { Text(p.name) }) }
                }
            }

            if (copyFrom == null && (st.habits.isNotEmpty() || st.metrics.isNotEmpty())) {
                SwitchRow("انتخاب دستی عادت‌ها و شاخص‌های این دوره", "اگر خاموش باشد، همه موارد فعال در این دوره نمایش داده می‌شوند", manual) {
                    manual = it
                }
                if (manual) {
                    if (st.habits.isNotEmpty()) {
                        Text("عادت‌ها", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            st.habits.forEach { h -> FilterChip(selected = h.id in habitIds, onClick = { habitIds = if (h.id in habitIds) habitIds - h.id else habitIds + h.id }, label = { Text(h.name) }) }
                        }
                    }
                    if (st.metrics.isNotEmpty()) {
                        Text("شاخص‌ها", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            st.metrics.forEach { m -> FilterChip(selected = m.id in metricIds, onClick = { metricIds = if (m.id in metricIds) metricIds - m.id else metricIds + m.id }, label = { Text(m.name) }) }
                        }
                    }
                }
            }

            Button(modifier = Modifier.fillMaxWidth(), onClick = {
                val sel = if (manual && copyFrom == null) PeriodSelection(habitIds.ifEmpty { null }, metricIds.ifEmpty { null }) else PeriodSelection(null, null)
                if (p0 == null) vm.create(name, start, days, note, copyFrom, sel, onBack)
                else vm.update(p0.copy(name = name, startDate = start, durationDays = days, note = note.trim()), if (manual) sel else PeriodSelection(null, null), onBack)
            }) { Text(if (periodId == 0L) "ساخت دوره" else "ذخیره تغییرات") }
            Spacer(Modifier.height(24.dp))
        }
    }
}
