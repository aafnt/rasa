package com.rasa.app.feature.habits

import com.rasa.app.core.common.CollectMessages
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.rasa.app.core.common.BaseViewModel
import com.rasa.app.core.common.DateUtils
import com.rasa.app.core.common.Fa
import com.rasa.app.core.common.rasaViewModel
import com.rasa.app.core.database.entity.*
import com.rasa.app.core.design.*
import com.rasa.app.data.AppContainer
import com.rasa.app.domain.*
import com.rasa.app.feature.common.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class HabitDetailState(
    val loading: Boolean = true,
    val period: TrackingPeriod? = null,
    val habit: Habit? = null,
    val stats: HabitStats? = null,
    val rows: List<DayRow> = emptyList(),
    val series: Map<Long, Double> = emptyMap()
)

class HabitDetailViewModel(private val c: AppContainer) : BaseViewModel() {
    suspend fun load(habitId: Long): HabitDetailState {
        val ctx = c.periodContext().first()
        val period = ctx.period
        val habit = c.habits.get(habitId)
        if (period == null || habit == null) return HabitDetailState(false, period, habit)
        val data = c.reports.load(period.id) ?: return HabitDetailState(false, period, habit)
        val byDay = data.entriesByHabitDay[habitId].orEmpty()
        val start = maxOf(period.startDate, habit.startDate)
        val end = Stats.effectiveEnd(period, DateUtils.today())
        if (end < start) return HabitDetailState(false, period, habit)
        return HabitDetailState(
            false, period, habit,
            Stats.habitStats(habit, byDay, start, end),
            Stats.dayRows(habit, byDay, start, end),
            Stats.habitScoreSeries(habit, byDay, start, end)
        )
    }

    suspend fun reportText(periodId: Long, habitId: Long): String =
        c.reports.habitReport(periodId, habitId, ReportOptions())
}

@Composable
fun HabitDetailScreen(habitId: Long, onBack: () -> Unit, onEdit: () -> Unit, onReport: (Long) -> Unit) {
    val vm = rasaViewModel(key = "habit-detail-$habitId") { HabitDetailViewModel(it) }
    val snack = LocalSnackbar.current
    CollectMessages(vm.messages) { snack.showSnackbar(it) }
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val st by produceState(HabitDetailState(), habitId) { value = vm.load(habitId) }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            RasaTopBar(st.habit?.name ?: "جزئیات عادت", onBack, actions = {
                IconButton(onClick = onEdit) { Icon(Icons.Rounded.Edit, "ویرایش") }
            })
        }
    ) { pad ->
        val h = st.habit
        val s = st.stats
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when {
                st.loading -> CircularProgressIndicator()
                h == null -> Text("عادت پیدا نشد.")
                st.period == null -> Text("برای دیدن آمار ابتدا یک دوره بسازید.")
                s == null -> Text("هنوز روزی از این عادت در دوره جاری شروع نشده است.")
                else -> {
                    val x = LocalRasaColors.current
                    GlassCard {
                        Text("دوره: ${st.period?.name}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatPill("پایبندی", Fa.percent(s.adherence), Color(h.colorArgb), Modifier.weight(1f))
                            StatPill("انجام‌شده", Fa.n(s.done), x.success, Modifier.weight(1f))
                            StatPill("انجام‌نشده", Fa.n(s.notDone), x.danger, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatPill("ناقص", Fa.n(s.partial), x.warning, Modifier.weight(1f))
                            StatPill("ثبت‌نشده", Fa.n(s.unrecorded), MaterialTheme.colorScheme.outline, Modifier.weight(1f))
                            StatPill("رکورد پیاپی", Fa.n(s.bestStreak), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                        }
                        Text(
                            "درصد پایبندی = روزهای انجام‌شده ÷ روزهای فعال عادت (تا امروز). روزهای ثبت‌نشده جزو «انجام‌شده» حساب نمی‌شوند.",
                            Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (s.weeks.isNotEmpty()) GlassCard {
                        Text("پایبندی هفتگی", style = MaterialTheme.typography.titleMedium)
                        BarChart(
                            s.weeks.mapIndexed { i, w -> ChartPoint("هفته ${Fa.n(i + 1)}", w.adherence) },
                            Color(h.colorArgb), Modifier.padding(top = 8.dp), maxValue = 100.0, unit = "٪"
                        )
                    }
                    if (st.series.isNotEmpty() && h.type != HabitType.BOOLEAN) GlassCard {
                        Text("روند مقدار روزانه", style = MaterialTheme.typography.titleMedium)
                        LineChart(
                            st.rows.map { ChartPoint(Fa.dateShort(it.date), st.series[it.date]) },
                            Color(h.colorArgb), Modifier.padding(top = 8.dp), target = h.dailyGoal, unit = habitUnit(h)
                        )
                    }
                    GlassCard {
                        Text("گزارش برای تحلیل در ChatGPT", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "گزارش متنی کامل این عادت (آمار کلی، جزئیات روزانه، علت‌ها و رویدادها) روی همین گوشی ساخته می‌شود و فقط وقتی خودتان آن را جای‌گذاری کنید به‌جایی می‌رود.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                        Button(modifier = Modifier.fillMaxWidth(), onClick = {
                            scope.launchCopy(clipboard, snack) { vm.reportText(st.period!!.id, h.id) }
                        }) {
                            Icon(Icons.Rounded.ContentCopy, null); Spacer(Modifier.width(8.dp)); Text("کپی گزارش برای تحلیل در ChatGPT")
                        }
                        OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { onReport(h.id) }) { Text("پیش‌نمایش و تنظیم گزارش") }
                    }
                }
            }
        }
    }
}

/** اجرای تولید گزارش و کپی آن در کلیپ‌بورد */
fun kotlinx.coroutines.CoroutineScope.launchCopy(
    clipboard: androidx.compose.ui.platform.ClipboardManager,
    snack: SnackbarHostState,
    produce: suspend () -> String
) {
    launch {
        try {
            val text = produce()
            clipboard.setText(AnnotatedString(text))
            snack.showSnackbar("گزارش کپی شد؛ در ChatGPT جای‌گذاری کنید")
        } catch (e: Exception) {
            snack.showSnackbar("تهیه گزارش انجام نشد: ${e.message}")
        }
    }
}
