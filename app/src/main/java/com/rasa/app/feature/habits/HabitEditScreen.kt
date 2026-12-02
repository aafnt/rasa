package com.rasa.app.feature.habits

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
import androidx.lifecycle.viewModelScope
import com.rasa.app.core.common.BaseViewModel
import com.rasa.app.core.common.DateUtils
import com.rasa.app.core.common.Fa
import com.rasa.app.core.common.Jalali
import com.rasa.app.core.common.rasaViewModel
import com.rasa.app.core.database.entity.*
import com.rasa.app.core.design.*
import com.rasa.app.data.AppContainer
import com.rasa.app.feature.common.*
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class HabitEditViewModel(private val c: AppContainer) : BaseViewModel() {
    val categories: StateFlow<List<HabitCategory>> = c.habits.categories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    suspend fun load(id: Long): Habit =
        (if (id == 0L) null else c.habits.get(id))
            ?: Habit(name = "", colorArgb = RasaPalette.colors.first(), startDate = DateUtils.today())

    fun save(h: Habit, onSaved: () -> Unit) = launchSafe(onDone = onSaved) { c.habits.save(h) }

    suspend fun addCategory(name: String, color: Int): Long? = try {
        c.habits.saveCategory(HabitCategory(name = name, colorArgb = color))
    } catch (e: IllegalArgumentException) { say(e.message ?: "خطا"); null }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HabitEditScreen(habitId: Long, onBack: () -> Unit) {
    val vm = rasaViewModel(key = "habit-edit-$habitId") { HabitEditViewModel(it) }
    val snack = LocalSnackbar.current
    CollectMessages(vm.messages) { snack.showSnackbar(it) }
    val cats by vm.categories.collectAsStateWithLifecycle()
    val initial by produceState<Habit?>(null, habitId) { value = vm.load(habitId) }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = { RasaTopBar(if (habitId == 0L) "عادت جدید" else "ویرایش عادت", onBack) }
    ) { pad ->
        val h0 = initial
        if (h0 == null) { Box(Modifier.padding(pad).fillMaxSize()) { CircularProgressIndicator(Modifier.padding(32.dp)) }; return@Scaffold }

        var name by remember { mutableStateOf(h0.name) }
        var desc by remember { mutableStateOf(h0.description) }
        var categoryId by remember { mutableStateOf(h0.categoryId) }
        var icon by remember { mutableStateOf(h0.icon) }
        var color by remember { mutableIntStateOf(h0.colorArgb) }
        var type by remember { mutableStateOf(h0.type) }
        var unit by remember { mutableStateOf(h0.unit) }
        var daily by remember { mutableStateOf(h0.dailyGoal) }
        var weekly by remember { mutableStateOf(h0.weeklyGoal) }
        var mask by remember { mutableIntStateOf(h0.activeDaysMask) }
        var suggested by remember { mutableStateOf(h0.suggestedMinutes) }
        var start by remember { mutableLongStateOf(h0.startDate) }
        var scaleMax by remember { mutableIntStateOf(h0.scaleMax) }
        var multi by remember { mutableStateOf(h0.multiplePerDay) }
        var active by remember { mutableStateOf(h0.isActive) }
        val numeric = type == HabitType.DURATION || type == HabitType.COUNT || type == HabitType.NUMBER

        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp).imePadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            RasaTextField(name, { name = it }, "نام عادت")
            RasaTextField(desc, { desc = it }, "توضیحات (اختیاری)", singleLine = false, minLines = 2)
            CategoryPicker(cats, categoryId, { categoryId = it }, vm::addCategory)

            Text("نوع ثبت", style = MaterialTheme.typography.labelLarge)
            ChoiceChips(HabitType.entries.map { it to habitTypeLabel(it) }, type) { type = it }

            if (type == HabitType.SCALE) {
                Text("بیشترین امتیاز", style = MaterialTheme.typography.labelLarge)
                ChoiceChips(listOf(3, 5, 7, 10).map { it to Fa.n(it) }, scaleMax) { scaleMax = it }
            }
            if (numeric) {
                RasaTextField(unit, { unit = it }, "واحد اندازه‌گیری", supporting = if (type == HabitType.DURATION) "اگر خالی بماند «دقیقه» در نظر گرفته می‌شود" else "مثلاً صفحه، لیوان، کیلومتر")
                NumberField(daily, { daily = it }, "هدف روزانه (اختیاری)", suffix = unit.ifBlank { if (type == HabitType.DURATION) "دقیقه" else "" })
                NumberField(weekly, { weekly = it }, "هدف هفتگی (اختیاری)", suffix = unit.ifBlank { if (type == HabitType.DURATION) "دقیقه" else "" })
            }
            if (type != HabitType.TEXT) {
                SwitchRow("ثبت چندباره در طول روز", "هر بار انجام جداگانه ثبت می‌شود و مجموع روز محاسبه می‌شود", multi) { multi = it }
            }

            Text("روزهای فعال هفته", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Jalali.weekdayNames.forEachIndexed { i, d ->
                    val on = (mask shr i) and 1 == 1
                    FilterChip(selected = on, onClick = { mask = mask xor (1 shl i) }, label = { Text(d) })
                }
            }
            TimeField("زمان پیشنهادی انجام", suggested, { suggested = it })
            DateField("تاریخ شروع", start, { start = it })

            Text("رنگ", style = MaterialTheme.typography.labelLarge)
            ColorPickerRow(color) { color = it }
            Text("آیکون", style = MaterialTheme.typography.labelLarge)
            IconPickerGrid(icon, Color(color)) { icon = it }
            SwitchRow("عادت فعال باشد", checked = active) { active = it }

            Button(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    vm.save(
                        h0.copy(
                            name = name, description = desc.trim(), categoryId = categoryId, icon = icon, colorArgb = color,
                            type = type, unit = if (numeric) unit.trim() else "",
                            dailyGoal = if (numeric) daily else null, weeklyGoal = if (numeric) weekly else null,
                            activeDaysMask = mask, suggestedMinutes = suggested, startDate = start,
                            scaleMax = scaleMax, multiplePerDay = multi && type != HabitType.TEXT, isActive = active
                        ), onBack
                    )
                }
            ) { Text(if (habitId == 0L) "ساخت عادت" else "ذخیره تغییرات") }
            Spacer(Modifier.height(24.dp))
        }
    }
}
