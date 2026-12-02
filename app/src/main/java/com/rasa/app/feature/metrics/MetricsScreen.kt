package com.rasa.app.feature.metrics

import com.rasa.app.core.common.CollectMessages
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.rasa.app.core.common.BaseViewModel
import com.rasa.app.core.common.Fa
import com.rasa.app.core.common.rasaViewModel
import com.rasa.app.core.database.entity.*
import com.rasa.app.core.design.*
import com.rasa.app.data.AppContainer
import com.rasa.app.feature.common.*
import kotlinx.coroutines.flow.*

data class MetricsState(val metrics: List<MetricDefinition> = emptyList(), val categories: List<HabitCategory> = emptyList())

class MetricsViewModel(private val c: AppContainer) : BaseViewModel() {
    val state: StateFlow<MetricsState> = combine(c.metrics.metrics, c.habits.categories) { m, cat -> MetricsState(m, cat) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MetricsState())

    fun setArchived(m: MetricDefinition, v: Boolean) = launchSafe(onDone = { say(if (v) "شاخص بایگانی شد؛ تاریخچه حفظ شده است" else "شاخص بازیابی شد") }) {
        c.metrics.setArchived(m.id, v)
    }
    fun delete(m: MetricDefinition) = launchSafe(onDone = { say("شاخص و تاریخچه‌اش حذف شد") }) { c.metrics.deletePermanently(m.id) }
}

@Composable
fun MetricsScreen(onBack: () -> Unit, onAdd: () -> Unit, onEdit: (Long) -> Unit) {
    val vm = rasaViewModel { MetricsViewModel(it) }
    val st by vm.state.collectAsStateWithLifecycle()
    val snack = LocalSnackbar.current
    CollectMessages(vm.messages) { snack.showSnackbar(it) }
    var tab by remember { mutableIntStateOf(0) }
    var deleting by remember { mutableStateOf<MetricDefinition?>(null) }
    val shown = st.metrics.filter { it.isArchived == (tab == 1) }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = { RasaTopBar("شاخص‌ها", onBack) },
        floatingActionButton = { ExtendedFloatingActionButton(onClick = onAdd, icon = { Icon(Icons.Rounded.Add, null) }, text = { Text("افزودن شاخص") }) }
    ) { pad ->
        Column(Modifier.padding(pad)) {
            TabRow(selectedTabIndex = tab, containerColor = Color.Transparent) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("فعال") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("بایگانی") })
            }
            if (shown.isEmpty()) {
                EmptyState(
                    Icons.Rounded.Insights,
                    if (tab == 0) "هنوز شاخصی تعریف نکرده‌اید" else "شاخص بایگانی‌شده‌ای وجود ندارد",
                    if (tab == 0) "شاخص، یک مقدار قابل اندازه‌گیری است (مثل انرژی، وزن یا کیفیت خواب). هر شاخصی را خودتان تعریف می‌کنید." else "شاخص‌های بایگانی‌شده با تاریخچه‌شان اینجا می‌مانند.",
                    if (tab == 0) "افزودن شاخص" else null, if (tab == 0) onAdd else null
                )
            } else LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(shown, key = { it.id }) { m ->
                    var menu by remember { mutableStateOf(false) }
                    val color = Color(m.colorArgb)
                    GlassCard(onClick = { onEdit(m.id) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(44.dp).clip(CircleShape).background(color.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                                Icon(RasaIcons.get(m.icon), null, tint = color)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(m.name, style = MaterialTheme.typography.titleSmall)
                                val sub = listOfNotNull(
                                    metricTypeLabel(m.type), metricUnit(m).ifBlank { null },
                                    st.categories.firstOrNull { it.id == m.categoryId }?.name,
                                    if (m.multiplePerDay) "چندباره" else null
                                ).joinToString(" · ")
                                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Box {
                                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "گزینه‌ها") }
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    DropdownMenuItem(text = { Text("ویرایش") }, onClick = { menu = false; onEdit(m.id) })
                                    DropdownMenuItem(
                                        text = { Text(if (m.isArchived) "بازیابی از بایگانی" else "بایگانی") },
                                        onClick = { menu = false; vm.setArchived(m, !m.isArchived) }
                                    )
                                    DropdownMenuItem(text = { Text("حذف کامل…", color = MaterialTheme.colorScheme.error) }, onClick = { menu = false; deleting = m })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    deleting?.let { m ->
        ConfirmDialog(
            "حذف کامل «${m.name}»",
            "خود شاخص و تمام مقادیر ثبت‌شده‌اش برای همیشه پاک می‌شود. اگر فقط نمی‌خواهید آن را ببینید، بایگانی کنید.",
            "حذف کامل", danger = true, onConfirm = { vm.delete(m); deleting = null }, onDismiss = { deleting = null }
        )
    }
}

class MetricEditViewModel(private val c: AppContainer) : BaseViewModel() {
    val categories: StateFlow<List<HabitCategory>> = c.habits.categories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    suspend fun load(id: Long): MetricDefinition =
        (if (id == 0L) null else c.metrics.get(id)) ?: MetricDefinition(name = "", colorArgb = RasaPalette.colors[1])

    fun save(m: MetricDefinition, onSaved: () -> Unit) = launchSafe(onDone = onSaved) { c.metrics.save(m) }

    suspend fun addCategory(name: String, color: Int): Long? = try {
        c.habits.saveCategory(HabitCategory(name = name, colorArgb = color))
    } catch (e: IllegalArgumentException) { say(e.message ?: "خطا"); null }
}

@Composable
fun MetricEditScreen(metricId: Long, onBack: () -> Unit) {
    val vm = rasaViewModel(key = "metric-edit-$metricId") { MetricEditViewModel(it) }
    val snack = LocalSnackbar.current
    CollectMessages(vm.messages) { snack.showSnackbar(it) }
    val cats by vm.categories.collectAsStateWithLifecycle()
    val initial by produceState<MetricDefinition?>(null, metricId) { value = vm.load(metricId) }

    Scaffold(containerColor = Color.Transparent, topBar = { RasaTopBar(if (metricId == 0L) "شاخص جدید" else "ویرایش شاخص", onBack) }) { pad ->
        val m0 = initial
        if (m0 == null) { Box(Modifier.padding(pad).fillMaxSize()) { CircularProgressIndicator(Modifier.padding(32.dp)) }; return@Scaffold }

        var name by remember { mutableStateOf(m0.name) }
        var desc by remember { mutableStateOf(m0.description) }
        var type by remember { mutableStateOf(m0.type) }
        var unit by remember { mutableStateOf(m0.unit) }
        var min by remember { mutableStateOf(m0.minValue) }
        var max by remember { mutableStateOf(m0.maxValue) }
        var target by remember { mutableStateOf(m0.targetValue) }
        var color by remember { mutableIntStateOf(m0.colorArgb) }
        var icon by remember { mutableStateOf(m0.icon) }
        var categoryId by remember { mutableStateOf(m0.categoryId) }
        var multi by remember { mutableStateOf(m0.multiplePerDay) }
        var maxEntries by remember { mutableStateOf(m0.maxEntriesPerDay.toDouble().takeIf { it > 0 }) }
        var dash by remember { mutableStateOf(m0.showOnDashboard) }
        var table by remember { mutableStateOf(m0.showInTable) }
        var options by remember { mutableStateOf(m0.options) }
        val numeric = type != MetricType.TEXT && type != MetricType.CHOICE

        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp).imePadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            RasaTextField(name, { name = it }, "نام شاخص")
            RasaTextField(desc, { desc = it }, "توضیحات (اختیاری)", singleLine = false, minLines = 2)
            CategoryPicker(cats, categoryId, { categoryId = it }, vm::addCategory)

            Text("نوع شاخص", style = MaterialTheme.typography.labelLarge)
            ChoiceChips(MetricType.entries.map { it to metricTypeLabel(it) }, type) {
                type = it
                if (it == MetricType.PERCENT) { if (min == null) min = 0.0; if (max == null) max = 100.0 }
            }
            if (type == MetricType.CHOICE) {
                RasaTextField(options, { options = it }, "گزینه‌ها (هر گزینه در یک خط)", singleLine = false, minLines = 4)
            }
            if (numeric) {
                RasaTextField(unit, { unit = it }, "واحد", supporting = "مثلاً کیلوگرم، فنجان، ساعت")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField(min, { min = it }, "حداقل", Modifier.weight(1f))
                    NumberField(max, { max = it }, "حداکثر", Modifier.weight(1f))
                }
                NumberField(target, { target = it }, "مقدار هدف (اختیاری)")
                SwitchRow("ثبت چندباره در روز", "هر بار مصرف/اندازه‌گیری جداگانه ثبت و مجموع روز نمایش داده می‌شود", multi) { multi = it }
                if (multi) NumberField(maxEntries, { maxEntries = it }, "حداکثر تعداد ثبت در روز (خالی = نامحدود)")
            }
            SwitchRow("نمایش در داشبورد", checked = dash) { dash = it }
            SwitchRow("نمایش در جدول هفتگی", checked = table) { table = it }

            Text("رنگ", style = MaterialTheme.typography.labelLarge)
            ColorPickerRow(color) { color = it }
            Text("آیکون", style = MaterialTheme.typography.labelLarge)
            IconPickerGrid(icon, Color(color)) { icon = it }

            Button(modifier = Modifier.fillMaxWidth(), onClick = {
                vm.save(
                    m0.copy(
                        name = name, description = desc.trim(), type = type, unit = if (numeric) unit.trim() else "",
                        minValue = if (numeric) min else null, maxValue = if (numeric) max else null,
                        targetValue = if (numeric) target else null, colorArgb = color, icon = icon, categoryId = categoryId,
                        multiplePerDay = numeric && multi, maxEntriesPerDay = if (numeric && multi) (maxEntries?.toInt() ?: 0) else 0,
                        showOnDashboard = dash, showInTable = table, options = if (type == MetricType.CHOICE) options else ""
                    ), onBack
                )
            }) { Text(if (metricId == 0L) "ساخت شاخص" else "ذخیره تغییرات") }
            Spacer(Modifier.height(24.dp))
        }
    }
}
