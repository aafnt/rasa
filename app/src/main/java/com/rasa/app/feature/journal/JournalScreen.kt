package com.rasa.app.feature.journal

import com.rasa.app.core.common.CollectMessages
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Sell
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
import com.rasa.app.domain.EventDetail
import com.rasa.app.feature.common.*
import kotlinx.coroutines.flow.*

data class JournalState(
    val events: List<EventDetail> = emptyList(),
    val causes: List<Cause> = emptyList(),
    val habits: List<Habit> = emptyList(),
    val metrics: List<MetricDefinition> = emptyList()
)

class JournalViewModel(private val c: AppContainer) : BaseViewModel() {
    val state: StateFlow<JournalState> = combine(c.journal.events, c.journal.causes, c.habits.habits, c.metrics.metrics) { e, ca, h, m ->
        JournalState(e, ca, h, m)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), JournalState())

    fun delete(id: Long) = launchSafe(onDone = { say("واقعه حذف شد") }) { c.journal.deleteEvent(id) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JournalScreen(onAdd: () -> Unit, onEdit: (Long) -> Unit, onCauses: () -> Unit) {
    val vm = rasaViewModel { JournalViewModel(it) }
    val st by vm.state.collectAsStateWithLifecycle()
    val snack = LocalSnackbar.current
    CollectMessages(vm.messages) { snack.showSnackbar(it) }
    var causeFilter by remember { mutableStateOf<Long?>(null) }
    var deleting by remember { mutableStateOf<EventDetail?>(null) }

    val filtered = st.events.filter { ev -> causeFilter == null || ev.causes.any { it.id == causeFilter } }
    val grouped = filtered.groupBy { it.event.date }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            RasaTopBar("وقایع", actions = {
                TextButton(onClick = onCauses) { Icon(Icons.Rounded.Sell, null); Spacer(Modifier.width(4.dp)); Text("علت‌ها") }
            })
        },
        floatingActionButton = { ExtendedFloatingActionButton(onClick = onAdd, icon = { Icon(Icons.Rounded.Add, null) }, text = { Text("ثبت واقعه") }) }
    ) { pad ->
        Column(Modifier.padding(pad)) {
            if (st.causes.isNotEmpty()) {
                FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    st.causes.forEach { c ->
                        FilterChip(selected = causeFilter == c.id, onClick = { causeFilter = if (causeFilter == c.id) null else c.id }, label = { Text(c.name) })
                    }
                }
            }
            if (filtered.isEmpty()) {
                EmptyState(
                    Icons.Rounded.AutoStories,
                    if (st.events.isEmpty()) "هنوز واقعه‌ای ثبت نکرده‌اید" else "واقعه‌ای با این علت پیدا نشد",
                    "هر اتفاق یا حالتی را که روی رفتارهایتان اثر دارد با ساعت، احساس و علت ثبت کنید تا الگوها در گزارش‌ها دیده شوند.",
                    if (st.events.isEmpty()) "ثبت اولین واقعه" else null, if (st.events.isEmpty()) onAdd else null
                )
            } else LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                grouped.forEach { (day, list) ->
                    item(key = "d$day") { SectionTitle(Fa.dateLong(day)) }
                    items(list, key = { it.event.id }) { ev ->
                        EventCard(ev, st, onClick = { onEdit(ev.event.id) }, onDelete = { deleting = ev })
                    }
                }
            }
        }
    }
    deleting?.let { ev ->
        ConfirmDialog("حذف واقعه", "«${ev.event.title}» برای همیشه حذف می‌شود.", "حذف", danger = true,
            onConfirm = { vm.delete(ev.event.id); deleting = null }, onDismiss = { deleting = null })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EventCard(ev: EventDetail, st: JournalState, onClick: () -> Unit, onDelete: () -> Unit) {
    val e = ev.event
    GlassCard(onClick = onClick) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(e.title, style = MaterialTheme.typography.titleSmall)
                val meta = listOfNotNull(
                    Fa.time(DateUtils.minutesOfDayOfMillis(e.dateTime)),
                    e.mood.ifBlank { null }?.let { m -> if (e.intensity != null) "$m (${Fa.n(e.intensity)})" else m }
                ).joinToString(" · ")
                Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, "حذف", tint = MaterialTheme.colorScheme.error) }
        }
        if (e.description.isNotBlank()) Text(e.description, style = MaterialTheme.typography.bodyMedium, maxLines = 3, modifier = Modifier.padding(top = 4.dp))
        if (ev.causes.isNotEmpty()) {
            FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ev.causes.forEach { c -> AssistChip(onClick = {}, label = { Text(c.name) }) }
            }
        }
        val linked = ev.links.mapNotNull { l ->
            l.habitId?.let { id -> st.habits.firstOrNull { it.id == id }?.name } ?: l.metricId?.let { id -> st.metrics.firstOrNull { it.id == id }?.name }
        }
        if (linked.isNotEmpty()) Text("مرتبط با: ${linked.joinToString("، ")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        if (ev.tags.isNotEmpty()) Text(ev.tags.joinToString("  ") { "#$it" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
