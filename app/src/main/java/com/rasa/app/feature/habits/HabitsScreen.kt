package com.rasa.app.feature.habits

import com.rasa.app.core.common.CollectMessages
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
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

data class HabitsState(val habits: List<Habit> = emptyList(), val categories: List<HabitCategory> = emptyList())

class HabitsViewModel(private val c: AppContainer) : BaseViewModel() {
    val state: StateFlow<HabitsState> = combine(c.habits.habits, c.habits.categories) { h, cat -> HabitsState(h, cat) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HabitsState())

    fun setActive(h: Habit, v: Boolean) = launchSafe { c.habits.setActive(h.id, v) }
    fun setArchived(h: Habit, v: Boolean) = launchSafe(onDone = { say(if (v) "عادت بایگانی شد؛ تاریخچه حفظ شده است" else "عادت بازیابی شد") }) {
        c.habits.setArchived(h.id, v)
    }
    fun delete(h: Habit) = launchSafe(onDone = { say("عادت و تاریخچه‌اش حذف شد") }) { c.habits.deletePermanently(h.id) }
    fun move(h: Habit, up: Boolean) = launchSafe { c.habits.move(h.id, up) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HabitsScreen(onBack: () -> Unit, onAdd: () -> Unit, onEdit: (Long) -> Unit, onDetail: (Long) -> Unit) {
    val vm = rasaViewModel { HabitsViewModel(it) }
    val st by vm.state.collectAsStateWithLifecycle()
    val snack = LocalSnackbar.current
    CollectMessages(vm.messages) { snack.showSnackbar(it) }
    var tab by remember { mutableIntStateOf(0) }
    var deleting by remember { mutableStateOf<Habit?>(null) }

    val shown = st.habits.filter { it.isArchived == (tab == 1) }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = { RasaTopBar("عادت‌ها", onBack) },
        floatingActionButton = { ExtendedFloatingActionButton(onClick = onAdd, icon = { Icon(Icons.Rounded.Add, null) }, text = { Text("افزودن عادت") }) }
    ) { pad ->
        Column(Modifier.padding(pad)) {
            TabRow(selectedTabIndex = tab, containerColor = Color.Transparent) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("فعال") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("بایگانی") })
            }
            if (shown.isEmpty()) {
                EmptyState(
                    Icons.Rounded.Checklist,
                    if (tab == 0) "هنوز عادتی تعریف نکرده‌اید" else "عادت بایگانی‌شده‌ای وجود ندارد",
                    if (tab == 0) "هر رفتاری را که می‌خواهید دنبال کنید خودتان بسازید؛ هیچ عادت پیش‌فرضی وجود ندارد." else "عادت‌های بایگانی‌شده با تمام تاریخچه‌شان اینجا می‌مانند.",
                    if (tab == 0) "افزودن عادت" else null, if (tab == 0) onAdd else null
                )
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(shown, key = { it.id }) { h ->
                        HabitCard(h, st.categories.firstOrNull { it.id == h.categoryId }?.name, vm,
                            onEdit = { onEdit(h.id) }, onDetail = { onDetail(h.id) }, onDelete = { deleting = h })
                    }
                }
            }
        }
    }

    deleting?.let { h ->
        ConfirmDialog(
            "حذف کامل «${h.name}»",
            "با این کار خود عادت و تمام سوابق ثبت‌شده‌اش برای همیشه پاک می‌شود و بازگشت‌پذیر نیست. اگر فقط نمی‌خواهید آن را ببینید، بهتر است بایگانی کنید.",
            "حذف کامل", danger = true, onConfirm = { vm.delete(h); deleting = null }, onDismiss = { deleting = null }
        )
    }
}

@Composable
private fun HabitCard(h: Habit, category: String?, vm: HabitsViewModel, onEdit: () -> Unit, onDetail: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val color = Color(h.colorArgb)
    GlassCard(onClick = onDetail) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(color.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                Icon(RasaIcons.get(h.icon), null, tint = color)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(h.name, style = MaterialTheme.typography.titleSmall)
                val sub = listOfNotNull(
                    habitTypeLabel(h.type), category,
                    h.dailyGoal?.let { "هدف ${goalText(h)}" }
                ).joinToString(" · ")
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!h.isActive && !h.isArchived) Text("غیرفعال", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "گزینه‌ها") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("جزئیات و گزارش") }, onClick = { menu = false; onDetail() })
                    DropdownMenuItem(text = { Text("ویرایش") }, onClick = { menu = false; onEdit() })
                    if (!h.isArchived) {
                        DropdownMenuItem(text = { Text("انتقال به بالا") }, onClick = { menu = false; vm.move(h, true) })
                        DropdownMenuItem(text = { Text("انتقال به پایین") }, onClick = { menu = false; vm.move(h, false) })
                        DropdownMenuItem(text = { Text(if (h.isActive) "غیرفعال کردن" else "فعال کردن") }, onClick = { menu = false; vm.setActive(h, !h.isActive) })
                        DropdownMenuItem(text = { Text("بایگانی") }, onClick = { menu = false; vm.setArchived(h, true) })
                    } else {
                        DropdownMenuItem(text = { Text("بازیابی از بایگانی") }, onClick = { menu = false; vm.setArchived(h, false) })
                    }
                    DropdownMenuItem(text = { Text("حذف کامل…", color = MaterialTheme.colorScheme.error) }, onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}

// ============================================================ دسته‌بندی‌ها

class CategoriesViewModel(private val c: AppContainer) : BaseViewModel() {
    val categories: StateFlow<List<HabitCategory>> = c.habits.categories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun save(cat: HabitCategory) = launchSafe { c.habits.saveCategory(cat) }
    fun delete(cat: HabitCategory) = launchSafe(onDone = { say("دسته‌بندی حذف شد؛ موارد آن بدون دسته ماندند") }) { c.habits.deleteCategory(cat.id) }
}

@Composable
fun CategoriesScreen(onBack: () -> Unit) {
    val vm = rasaViewModel { CategoriesViewModel(it) }
    val cats by vm.categories.collectAsStateWithLifecycle()
    val snack = LocalSnackbar.current
    CollectMessages(vm.messages) { snack.showSnackbar(it) }
    var edit by remember { mutableStateOf<HabitCategory?>(null) }
    var deleting by remember { mutableStateOf<HabitCategory?>(null) }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = { RasaTopBar("دسته‌بندی‌ها", onBack) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { edit = HabitCategory(name = "", colorArgb = RasaPalette.colors[cats.size % RasaPalette.colors.size]) },
                icon = { Icon(Icons.Rounded.Add, null) }, text = { Text("دسته جدید") }
            )
        }
    ) { pad ->
        if (cats.isEmpty()) {
            Box(Modifier.padding(pad)) {
                EmptyState(Icons.Rounded.Category, "دسته‌بندی‌ای وجود ندارد", "برای گروه‌بندی عادت‌ها و شاخص‌ها در جدول، دسته‌بندی دلخواه بسازید.")
            }
        } else LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(cats, key = { it.id }) { cat ->
                GlassCard(onClick = { edit = cat }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(20.dp).clip(CircleShape).background(Color(cat.colorArgb)))
                        Spacer(Modifier.width(12.dp))
                        Text(cat.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        IconButton(onClick = { deleting = cat }) { Icon(Icons.Rounded.Delete, "حذف", tint = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }

    edit?.let { cat ->
        var name by remember(cat) { mutableStateOf(cat.name) }
        var color by remember(cat) { mutableIntStateOf(cat.colorArgb) }
        AlertDialog(
            onDismissRequest = { edit = null },
            title = { Text(if (cat.id == 0L) "دسته‌بندی جدید" else "ویرایش دسته‌بندی") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    RasaTextField(name, { name = it }, "نام دسته‌بندی")
                    ColorPickerRow(color) { color = it }
                }
            },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { vm.save(cat.copy(name = name, colorArgb = color)); edit = null }) { Text("ذخیره") } },
            dismissButton = { TextButton(onClick = { edit = null }) { Text("انصراف") } }
        )
    }
    deleting?.let { cat ->
        ConfirmDialog("حذف دسته‌بندی «${cat.name}»", "عادت‌ها و شاخص‌های این دسته حذف نمی‌شوند و فقط بدون دسته‌بندی می‌مانند.", "حذف", danger = true,
            onConfirm = { vm.delete(cat); deleting = null }, onDismiss = { deleting = null })
    }
}
