package com.rasa.app.feature.journal

import com.rasa.app.core.common.CollectMessages
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rasa.app.core.common.BaseViewModel
import com.rasa.app.core.common.DateUtils
import com.rasa.app.core.common.Fa
import com.rasa.app.core.common.rasaViewModel
import com.rasa.app.core.database.entity.*
import com.rasa.app.core.design.*
import com.rasa.app.data.AppContainer
import com.rasa.app.domain.EventDetail
import com.rasa.app.feature.common.*
import kotlinx.coroutines.flow.first

class EventEditViewModel(private val c: AppContainer) : BaseViewModel() {
    suspend fun load(id: Long): EventDetail? = if (id == 0L) null else c.journal.detail(id)

    suspend fun periodIdFor(date: Long): Long? =
        c.periods.periods.first().firstOrNull { date in it.startDate..it.endDate && it.status != PeriodStatus.ARCHIVED }?.id

    fun save(event: Event, causeIds: Set<Long>, habitIds: Set<Long>, metricIds: Set<Long>, tags: List<String>, onSaved: () -> Unit) =
        launchSafe(onDone = onSaved) {
            val pid = periodIdFor(DateUtils.epochDayOfMillis(event.dateTime))
            c.journal.saveEvent(event.copy(periodId = pid), causeIds, habitIds, metricIds, tags)
        }

    suspend fun addCause(name: String, color: Int): Long? = try { c.journal.addCause(name, color) } catch (e: IllegalArgumentException) { say(e.message ?: "خطا"); null }

    val container: AppContainer get() = c
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EventEditScreen(eventId: Long, onBack: () -> Unit) {
    val vm = rasaViewModel(key = "event-edit-$eventId") { EventEditViewModel(it) }
    val snack = LocalSnackbar.current
    CollectMessages(vm.messages) { snack.showSnackbar(it) }
    val c = vm.container
    val causes by c.journal.causes.collectAsStateWithLifecycle(emptyList())
    val habits by c.habits.habits.collectAsStateWithLifecycle(emptyList())
    val metrics by c.metrics.metrics.collectAsStateWithLifecycle(emptyList())
    val allEvents by c.journal.events.collectAsStateWithLifecycle(emptyList())
    val loaded by produceState<Pair<Boolean, EventDetail?>>(false to null, eventId) { value = true to vm.load(eventId) }

    Scaffold(containerColor = Color.Transparent, topBar = { RasaTopBar(if (eventId == 0L) "ثبت واقعه" else "ویرایش واقعه", onBack) }) { pad ->
        if (!loaded.first) { Box(Modifier.padding(pad).fillMaxSize()) { CircularProgressIndicator(Modifier.padding(32.dp)) }; return@Scaffold }
        val d0 = loaded.second
        val now = remember { DateUtils.nowMillis() }
        val e0 = d0?.event
        val startMillis = e0?.dateTime ?: now

        var title by remember { mutableStateOf(e0?.title.orEmpty()) }
        var desc by remember { mutableStateOf(e0?.description.orEmpty()) }
        var day by remember { mutableLongStateOf(DateUtils.epochDayOfMillis(startMillis)) }
        var minutes by remember { mutableStateOf<Int?>(DateUtils.minutesOfDayOfMillis(startMillis)) }
        var mood by remember { mutableStateOf(e0?.mood.orEmpty()) }
        var intensity by remember { mutableStateOf(e0?.intensity) }
        var impact by remember { mutableStateOf(e0?.impact.orEmpty()) }
        var causeIds by remember { mutableStateOf(d0?.causes?.map { it.id }?.toSet() ?: emptySet()) }
        var habitIds by remember { mutableStateOf(d0?.links?.mapNotNull { it.habitId }?.toSet() ?: emptySet()) }
        var metricIds by remember { mutableStateOf(d0?.links?.mapNotNull { it.metricId }?.toSet() ?: emptySet()) }
        var tagsText by remember { mutableStateOf(d0?.tags?.joinToString("، ").orEmpty()) }
        val moods = remember(allEvents) { allEvents.map { it.event.mood }.filter { it.isNotBlank() }.distinct().take(8) }

        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp).imePadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            RasaTextField(title, { title = it }, "عنوان واقعه")
            RasaTextField(desc, { desc = it }, "توضیحات کامل", singleLine = false, minLines = 3)
            DateField("تاریخ", day, { day = it })
            TimeField("ساعت", minutes, { minutes = it ?: minutes })

            RasaTextField(mood, { mood = it }, "احساس یا وضعیت ذهنی", supporting = "هر عبارتی که دوست دارید")
            if (moods.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    moods.forEach { m -> AssistChip(onClick = { mood = m }, label = { Text(m) }) }
                }
            }
            Text("شدت احساس (اختیاری)", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (1..10).forEach { n ->
                    FilterChip(selected = intensity == n, onClick = { intensity = if (intensity == n) null else n }, label = { Text(Fa.n(n)) })
                }
            }

            Text("علت‌های احتمالی", style = MaterialTheme.typography.titleSmall)
            CauseSelector(causes, causeIds, { causeIds = it }, onAddCause = { vm.addCause(it, RasaPalette.colors[causes.size % RasaPalette.colors.size]) })

            RasaTextField(impact, { impact = it }, "اثر واقعه بر رفتارهای روزانه", singleLine = false, minLines = 2)

            val activeHabits = habits.filter { !it.isArchived || it.id in habitIds }
            if (activeHabits.isNotEmpty()) {
                Text("ارتباط با عادت (اختیاری)", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    activeHabits.forEach { h ->
                        FilterChip(selected = h.id in habitIds, onClick = { habitIds = if (h.id in habitIds) habitIds - h.id else habitIds + h.id }, label = { Text(h.name) })
                    }
                }
            }
            val activeMetrics = metrics.filter { !it.isArchived || it.id in metricIds }
            if (activeMetrics.isNotEmpty()) {
                Text("ارتباط با شاخص (اختیاری)", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    activeMetrics.forEach { m ->
                        FilterChip(selected = m.id in metricIds, onClick = { metricIds = if (m.id in metricIds) metricIds - m.id else metricIds + m.id }, label = { Text(m.name) })
                    }
                }
            }
            RasaTextField(tagsText, { tagsText = it }, "برچسب‌ها", supporting = "با ویرگول جدا کنید")

            Button(modifier = Modifier.fillMaxWidth(), onClick = {
                val tags = tagsText.split('،', ',', '\n').map { it.trim().removePrefix("#") }.filter { it.isNotEmpty() }
                val millis = DateUtils.millisOf(day, minutes ?: 0)
                vm.save(
                    (e0 ?: Event(title = "", dateTime = millis, date = day)).copy(
                        title = title, description = desc.trim(), dateTime = millis, date = day, mood = mood.trim(),
                        intensity = intensity, impact = impact.trim()
                    ),
                    causeIds, habitIds, metricIds, tags, onBack
                )
            }) { Text(if (eventId == 0L) "ثبت واقعه" else "ذخیره تغییرات") }
            Spacer(Modifier.height(24.dp))
        }
    }
}
