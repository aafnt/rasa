package com.rasa.app.feature.common

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.rasa.app.core.common.DateUtils
import com.rasa.app.core.common.Fa
import com.rasa.app.core.database.entity.*
import com.rasa.app.core.design.*
import com.rasa.app.data.AppContainer
import kotlinx.coroutines.launch

/** چیپ‌های انتخاب چندگانه علت‌ها + افزودن علت جدید در همان‌جا */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CauseSelector(
    causes: List<Cause>, selected: Set<Long>, onChange: (Set<Long>) -> Unit,
    onAddCause: suspend (String) -> Long?
) {
    val scope = rememberCoroutineScope()
    var newName by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (causes.isEmpty()) {
            Text(
                "هنوز علتی تعریف نکرده‌اید. می‌توانید در همین‌جا علت جدید بسازید.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            causes.filter { !it.isArchived || it.id in selected }.forEach { c ->
                FilterChip(
                    selected = c.id in selected,
                    onClick = { onChange(if (c.id in selected) selected - c.id else selected + c.id) },
                    label = { Text(c.name) }
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = newName, onValueChange = { newName = it }, singleLine = true,
                label = { Text("علت جدید") }, modifier = Modifier.weight(1f),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
            )
            Spacer(Modifier.width(8.dp))
            FilledTonalButton(
                enabled = newName.isNotBlank(),
                onClick = {
                    val n = newName
                    scope.launch {
                        val id = onAddCause(n)
                        if (id != null) { onChange(selected + id); newName = "" }
                    }
                }
            ) { Text("افزودن") }
        }
    }
}

private fun habitEntrySummary(h: Habit, e: DailyHabitEntry): String {
    val parts = ArrayList<String>()
    parts.add(statusLabel(e.status))
    e.valueNumber?.let { parts.add("${Fa.n(it, 2)} ${habitUnit(h)}".trim()) }
    e.valueText?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
    e.actualMinutes?.let { parts.add("ساعت ${Fa.time(it)}") }
    return parts.joinToString(" · ")
}

/** ثبت/ویرایش اطلاعات یک عادت در یک روز. فقط اطلاعات ضروری لازم است؛ بقیه اختیاری هستند. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HabitEntryDialog(habit: Habit, periodId: Long, date: Long, container: AppContainer, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val causes by container.journal.causes.collectAsState(initial = emptyList())

    var existing by remember { mutableStateOf<List<DailyHabitEntry>>(emptyList()) }
    var editing by remember { mutableStateOf<DailyHabitEntry?>(null) }
    var formKey by remember { mutableIntStateOf(0) }
    var loaded by remember { mutableStateOf(false) }

    var status by remember { mutableStateOf(EntryStatus.DONE) }
    var number by remember { mutableStateOf<Double?>(null) }
    var text by remember { mutableStateOf("") }
    var planned by remember { mutableStateOf<Int?>(null) }
    var actual by remember { mutableStateOf<Int?>(null) }
    var note by remember { mutableStateOf("") }
    var causeIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun fill(e: DailyHabitEntry?, ids: Set<Long>) {
        editing = e
        status = e?.status ?: EntryStatus.DONE
        number = e?.valueNumber
        text = e?.valueText.orEmpty()
        planned = e?.plannedMinutes ?: habit.suggestedMinutes
        actual = e?.actualMinutes
        note = e?.note.orEmpty()
        causeIds = ids
        showMore = e?.let { it.plannedMinutes != null || it.actualMinutes != null || it.note.isNotBlank() } ?: false
        error = null
        formKey++
    }

    suspend fun reload(selectFirst: Boolean) {
        existing = container.entries.habitEntriesOfDay(habit.id, periodId, date)
        if (!habit.multiplePerDay) {
            val first = if (selectFirst) existing.firstOrNull() else null
            fill(first, first?.let { container.entries.causeIdsOf(it.id) } ?: emptySet())
        } else {
            fill(null, emptySet())
        }
        loaded = true
    }

    LaunchedEffect(habit.id, periodId, date) { reload(selectFirst = true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(habit.name) },
        confirmButton = {
            TextButton(onClick = {
                scope.launch {
                    try {
                        val base = editing ?: DailyHabitEntry(habitId = habit.id, periodId = periodId, date = date)
                        val negative = status == EntryStatus.NOT_DONE
                        val entry = base.copy(
                            status = status,
                            valueNumber = if (negative) null else number,
                            valueText = if (negative) null else text.trim().ifBlank { null },
                            plannedMinutes = planned,
                            actualMinutes = actual,
                            note = note.trim()
                        )
                        if (habit.type == HabitType.COUNT || habit.type == HabitType.NUMBER || habit.type == HabitType.DURATION) {
                            require(negative || entry.valueNumber != null || status == EntryStatus.PARTIAL) { "مقدار را وارد کنید" }
                            require((entry.valueNumber ?: 0.0) >= 0.0) { "مقدار نمی‌تواند منفی باشد" }
                        }
                        container.entries.saveHabitEntry(entry, causeIds, singlePerDay = !habit.multiplePerDay)
                        if (habit.multiplePerDay) reload(selectFirst = false) else onDismiss()
                    } catch (e: IllegalArgumentException) {
                        error = e.message
                    } catch (e: Exception) {
                        error = "ثبت انجام نشد: ${e.message}"
                    }
                }
            }) { Text(if (habit.multiplePerDay && editing == null) "افزودن ثبت" else "ذخیره") }
        },
        dismissButton = {
            Row {
                if (!habit.multiplePerDay && editing != null) {
                    TextButton(onClick = {
                        scope.launch {
                            container.entries.clearHabitDay(habit.id, periodId, date); onDismiss()
                        }
                    }) { Text("حذف ثبت", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text("بستن") }
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(Fa.dateLong(date), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)

                if (habit.multiplePerDay && existing.isNotEmpty()) {
                    Text("ثبت‌های امروز", style = MaterialTheme.typography.titleSmall)
                    existing.forEach { e ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(habitEntrySummary(habit, e), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            IconButton(onClick = {
                                scope.launch { fill(e, container.entries.causeIdsOf(e.id)) }
                            }) { Icon(Icons.Rounded.Edit, "ویرایش") }
                            IconButton(onClick = {
                                scope.launch { container.entries.deleteHabitEntry(e.id); reload(selectFirst = false) }
                            }) { Icon(Icons.Rounded.Delete, "حذف", tint = MaterialTheme.colorScheme.error) }
                        }
                    }
                    HorizontalDivider()
                }

                if (loaded) key(formKey) {
                    ChoiceChips(
                        listOf(EntryStatus.DONE to "انجام شد", EntryStatus.PARTIAL to "ناقص", EntryStatus.NOT_DONE to "انجام نشد"),
                        status
                    ) { status = it }

                    if (status != EntryStatus.NOT_DONE) {
                        when (habit.type) {
                            HabitType.DURATION, HabitType.COUNT, HabitType.NUMBER -> NumberField(
                                number, { number = it }, "مقدار",
                                suffix = habitUnit(habit),
                                supporting = habit.dailyGoal?.let { "هدف روزانه: ${goalText(habit)}" }
                            )
                            HabitType.TEXT -> RasaTextField(text, { text = it }, "متن", singleLine = false, minLines = 2)
                            HabitType.SCALE -> {
                                Text("امتیاز", style = MaterialTheme.typography.labelLarge)
                                ChoiceChips((1..habit.scaleMax).map { it to Fa.n(it) }, number?.toInt()) { number = it.toDouble() }
                            }
                            HabitType.BOOLEAN -> Unit
                        }
                    }

                    if (status != EntryStatus.DONE) {
                        Text("علت (اختیاری)", style = MaterialTheme.typography.titleSmall)
                        CauseSelector(
                            causes, causeIds, { causeIds = it },
                            onAddCause = { name ->
                                try {
                                    container.journal.addCause(name, RasaPalette.colors[(causes.size) % RasaPalette.colors.size])
                                } catch (e: IllegalArgumentException) { error = e.message; null }
                            }
                        )
                    }

                    TextButton(onClick = { showMore = !showMore }) { Text(if (showMore) "کمتر" else "جزئیات بیشتر (زمان، یادداشت)") }
                    if (showMore) {
                        TimeField("زمان برنامه‌ریزی‌شده", planned, { planned = it })
                        TimeField("زمان واقعی انجام", actual, { actual = it })
                        RasaTextField(note, { note = it }, "یادداشت", singleLine = false, minLines = 2)
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        }
    )
}

private fun metricEntrySummary(m: MetricDefinition, e: DailyMetricEntry): String {
    val v = e.valueText?.takeIf { it.isNotBlank() } ?: e.valueNumber?.let { "${Fa.n(it, 2)} ${metricUnit(m)}".trim() } ?: "ثبت نشده"
    return "$v · ${Fa.time(DateUtils.minutesOfDayOfMillis(e.recordedAt))}"
}

/** ثبت مقدار یک شاخص. شاخص‌های چندباره، ثبت جدید اضافه می‌کنند و مجموع روز را نشان می‌دهند. */
@Composable
fun MetricEntryDialog(metric: MetricDefinition, periodId: Long, date: Long, container: AppContainer, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var existing by remember { mutableStateOf<List<DailyMetricEntry>>(emptyList()) }
    var editing by remember { mutableStateOf<DailyMetricEntry?>(null) }
    var formKey by remember { mutableIntStateOf(0) }
    var loaded by remember { mutableStateOf(false) }
    var number by remember { mutableStateOf<Double?>(null) }
    var text by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val options = remember(metric.options) { parseOptions(metric.options) }

    fun fill(e: DailyMetricEntry?) {
        editing = e
        number = e?.valueNumber
        text = e?.valueText.orEmpty()
        note = e?.note.orEmpty()
        error = null
        formKey++
    }

    suspend fun reload(selectFirst: Boolean) {
        existing = container.entries.metricEntriesOfDay(metric.id, periodId, date)
        if (!metric.multiplePerDay && selectFirst) fill(existing.lastOrNull()) else fill(null)
        loaded = true
    }

    LaunchedEffect(metric.id, periodId, date) { reload(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(metric.name) },
        confirmButton = {
            TextButton(onClick = {
                scope.launch {
                    try {
                        val isText = metric.type == MetricType.TEXT
                        val isChoice = metric.type == MetricType.CHOICE
                        require(if (isText) text.isNotBlank() else if (isChoice) text.isNotBlank() else number != null) { "مقدار را وارد کنید" }
                        val base = editing ?: DailyMetricEntry(metricId = metric.id, periodId = periodId, date = date)
                        val entry = base.copy(
                            valueNumber = if (isText) null else number,
                            valueText = if (isText || isChoice) text.trim() else null,
                            note = note.trim()
                        )
                        container.entries.saveMetricEntry(entry, metric)
                        if (metric.multiplePerDay) reload(false) else onDismiss()
                    } catch (e: IllegalArgumentException) {
                        error = e.message
                    } catch (e: Exception) {
                        error = "ثبت انجام نشد: ${e.message}"
                    }
                }
            }) { Text(if (metric.multiplePerDay) "افزودن ثبت" else "ذخیره") }
        },
        dismissButton = {
            Row {
                if (!metric.multiplePerDay && editing != null) {
                    TextButton(onClick = {
                        scope.launch { container.entries.clearMetricDay(metric.id, periodId, date); onDismiss() }
                    }) { Text("حذف ثبت", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text("بستن") }
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(Fa.dateLong(date), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                if (metric.multiplePerDay && existing.isNotEmpty()) {
                    val total = existing.mapNotNull { it.valueNumber }.sum()
                    if (metric.type != MetricType.TEXT && metric.type != MetricType.CHOICE) {
                        Text("مجموع امروز: ${Fa.n(total, 2)} ${metricUnit(metric)}".trim(), style = MaterialTheme.typography.titleSmall)
                    }
                    existing.forEach { e ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(metricEntrySummary(metric, e), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            IconButton(onClick = { fill(e) }) { Icon(Icons.Rounded.Edit, "ویرایش") }
                            IconButton(onClick = {
                                scope.launch { container.entries.deleteMetricEntry(e.id); reload(false) }
                            }) { Icon(Icons.Rounded.Delete, "حذف", tint = MaterialTheme.colorScheme.error) }
                        }
                    }
                    HorizontalDivider()
                }
                if (loaded) key(formKey) {
                    when (metric.type) {
                        MetricType.TEXT -> RasaTextField(text, { text = it }, "متن", singleLine = false, minLines = 2)
                        MetricType.CHOICE -> ChoiceChips(
                            options.map { it to it }, text.takeIf { it.isNotBlank() }
                        ) { text = it; number = (options.indexOf(it) + 1).toDouble() }
                        MetricType.SCORE -> {
                            val lo = (metric.minValue ?: 1.0).toInt()
                            val hi = (metric.maxValue ?: 5.0).toInt()
                            if (hi - lo in 1..10) {
                                ChoiceChips((lo..hi).map { it to Fa.n(it) }, number?.toInt()) { number = it.toDouble() }
                            } else {
                                NumberField(number, { number = it }, "امتیاز", suffix = metric.maxValue?.let { "از ${Fa.n(it, 0)}" },
                                    supporting = rangeHint(metric))
                            }
                        }
                        else -> NumberField(
                            number, { number = it }, "مقدار", suffix = metricUnit(metric),
                            supporting = rangeHint(metric) ?: metric.targetValue?.let { "هدف: ${Fa.n(it, 2)}" }
                        )
                    }
                    RasaTextField(note, { note = it }, "یادداشت (اختیاری)")
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        }
    )
}

private fun rangeHint(m: MetricDefinition): String? = when {
    m.minValue != null && m.maxValue != null -> "بازه مجاز: ${Fa.n(m.minValue, 2)} تا ${Fa.n(m.maxValue, 2)}"
    m.minValue != null -> "حداقل: ${Fa.n(m.minValue, 2)}"
    m.maxValue != null -> "حداکثر: ${Fa.n(m.maxValue, 2)}"
    else -> null
}

/** رنگ پیشنهادی نمایش بر اساس وضعیت روز */
@Composable
fun statusTint(status: com.rasa.app.domain.DayStatus): Color {
    val x = LocalRasaColors.current
    return statusColor(status, x.success, x.warning, x.danger, MaterialTheme.colorScheme.outline)
}
