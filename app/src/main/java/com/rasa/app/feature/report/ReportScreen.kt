package com.rasa.app.feature.report

import com.rasa.app.core.common.CollectMessages
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.rasa.app.domain.ReportOptions
import com.rasa.app.feature.common.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ReportSetup(
    val periods: List<TrackingPeriod> = emptyList(),
    val habits: List<Habit> = emptyList(),
    val metrics: List<MetricDefinition> = emptyList(),
    val currentPeriodId: Long? = null
)

class ReportViewModel(private val c: AppContainer) : BaseViewModel() {
    val setup: StateFlow<ReportSetup> = combine(c.periods.periods, c.periods.selectedPeriod, c.habits.habits, c.metrics.metrics) { p, sel, h, m ->
        ReportSetup(p, h, m, sel?.id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ReportSetup())

    /** اگر دقیقاً یک عادت و هیچ شاخصی انتخاب شده باشد، گزارش اختصاصی همان رفتار ساخته می‌شود */
    suspend fun build(periodId: Long, habitIds: Set<Long>?, metricIds: Set<Long>?, options: ReportOptions, compare: List<Long>): String {
        val single = habitIds != null && habitIds.size == 1 && (metricIds == null || metricIds.isEmpty())
        return if (single) c.reports.habitReport(periodId, habitIds!!.first(), options.copy(habitIds = habitIds, metricIds = emptySet()), compare)
        else c.reports.periodReport(periodId, options.copy(habitIds = habitIds, metricIds = metricIds), compare)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportScreen(initialPeriodId: Long?, initialHabitId: Long?, onBack: () -> Unit) {
    val vm = rasaViewModel(key = "report-$initialPeriodId-$initialHabitId") { ReportViewModel(it) }
    val setup by vm.setup.collectAsStateWithLifecycle()
    val snack = LocalSnackbar.current
    CollectMessages(vm.messages) { snack.showSnackbar(it) }
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var periodId by remember { mutableStateOf(initialPeriodId) }
    var scopeAll by remember { mutableStateOf(initialHabitId == null) }
    var habitIds by remember { mutableStateOf(initialHabitId?.let { setOf(it) } ?: emptySet()) }
    var metricIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var limitRange by remember { mutableStateOf(false) }
    var from by remember { mutableLongStateOf(DateUtils.today()) }
    var to by remember { mutableLongStateOf(DateUtils.today()) }
    var includeEvents by remember { mutableStateOf(true) }
    var includeDaily by remember { mutableStateOf(true) }
    var compare by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }

    val effectivePeriod = periodId ?: setup.currentPeriodId
    val period = setup.periods.firstOrNull { it.id == effectivePeriod }

    LaunchedEffect(period?.id) {
        if (period != null) { from = period.startDate; to = period.endDate }
    }

    LaunchedEffect(effectivePeriod, scopeAll, habitIds, metricIds, limitRange, from, to, includeEvents, includeDaily, compare, refresh) {
        val pid = effectivePeriod ?: return@LaunchedEffect
        busy = true
        text = try {
            val opts = ReportOptions(
                from = if (limitRange) from else null, to = if (limitRange) to else null,
                includeEvents = includeEvents, includeDaily = includeDaily
            )
            vm.build(pid, if (scopeAll) null else habitIds, if (scopeAll) null else metricIds, opts, compare.toList())
        } catch (e: Exception) { "تهیه گزارش انجام نشد: ${e.message}" }
        busy = false
    }

    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri: Uri? ->
        if (uri != null) scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                }
                snack.showSnackbar("گزارش به‌صورت فایل متنی ذخیره شد")
            } catch (e: Exception) { snack.showSnackbar("ذخیره فایل انجام نشد: ${e.message}") }
        }
    }

    Scaffold(containerColor = Color.Transparent, topBar = { RasaTopBar("گزارش برای تحلیل در ChatGPT", onBack) }) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "این گزارش فقط روی همین گوشی ساخته می‌شود. خودتان تصمیم می‌گیرید چه بخشی را کپی کنید و در ChatGPT بگذارید.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (setup.periods.isEmpty()) {
                GlassCard { Text("برای تهیه گزارش ابتدا یک دوره بسازید.") }
                return@Column
            }
            GlassCard {
                Text("دوره", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    setup.periods.forEach { p -> FilterChip(selected = p.id == effectivePeriod, onClick = { periodId = p.id; compare = compare - p.id }, label = { Text(p.name) }) }
                }
                Spacer(Modifier.height(8.dp))
                Text("محتوا", style = MaterialTheme.typography.labelLarge)
                ChoiceChips(listOf(true to "کل دوره (همه موارد)", false to "انتخاب عادت/شاخص"), scopeAll) { scopeAll = it }
                if (!scopeAll) {
                    if (setup.habits.isNotEmpty()) {
                        Text("عادت‌ها", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            setup.habits.forEach { h -> FilterChip(selected = h.id in habitIds, onClick = { habitIds = if (h.id in habitIds) habitIds - h.id else habitIds + h.id }, label = { Text(h.name) }) }
                        }
                    }
                    if (setup.metrics.isNotEmpty()) {
                        Text("شاخص‌ها", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            setup.metrics.forEach { m -> FilterChip(selected = m.id in metricIds, onClick = { metricIds = if (m.id in metricIds) metricIds - m.id else metricIds + m.id }, label = { Text(m.name) }) }
                        }
                    }
                    if (habitIds.isEmpty() && metricIds.isEmpty()) {
                        Text("حداقل یک مورد را انتخاب کنید.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
                SwitchRow("محدود کردن بازه زمانی", checked = limitRange) { limitRange = it }
                if (limitRange) {
                    DateField("از", from, { from = it })
                    DateField("تا", to, { to = it })
                }
                SwitchRow("شامل وقایع و علت‌ها", checked = includeEvents) { includeEvents = it }
                SwitchRow("شامل جزئیات روزبه‌روز", checked = includeDaily) { includeDaily = it }
                val others = setup.periods.filter { it.id != effectivePeriod }
                if (others.isNotEmpty()) {
                    Text("مقایسه با دوره‌های دیگر (اختیاری)", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        others.forEach { p -> FilterChip(selected = p.id in compare, onClick = { compare = if (p.id in compare) compare - p.id else compare + p.id }, label = { Text(p.name) }) }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    modifier = Modifier.weight(1f), enabled = !busy && text.isNotBlank(),
                    onClick = { clipboard.setText(AnnotatedString(text)); scope.launch { snack.showSnackbar("گزارش کپی شد؛ در ChatGPT جای‌گذاری کنید") } }
                ) { Icon(Icons.Rounded.ContentCopy, null); Spacer(Modifier.width(6.dp)); Text("کپی گزارش برای تحلیل در ChatGPT") }
            }
            OutlinedButton(
                modifier = Modifier.fillMaxWidth(), enabled = !busy && text.isNotBlank(),
                onClick = {
                    val name = "Rasa-report-${Jalali.fromEpochDay(DateUtils.today()).let { "%04d-%02d-%02d".format(it.year, it.month, it.day) }}.txt"
                    saver.launch(name)
                }
            ) { Icon(Icons.Rounded.Save, null); Spacer(Modifier.width(6.dp)); Text("ذخیره به‌صورت فایل TXT") }

            GlassCard {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("پیش‌نمایش", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    else Text("${Fa.n(text.length)} نویسه", style = MaterialTheme.typography.labelSmall)
                }
                Spacer(Modifier.height(8.dp))
                SelectionContainer {
                    Text(text, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp, fontFamily = FontFamily.Default))
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
