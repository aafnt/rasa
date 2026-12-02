package com.rasa.app.feature.journal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Sell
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
import com.rasa.app.core.common.rasaViewModel
import com.rasa.app.core.database.entity.Cause
import com.rasa.app.core.design.*
import com.rasa.app.data.AppContainer
import com.rasa.app.feature.common.CollectMessages
import com.rasa.app.feature.common.LocalSnackbar
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class CausesViewModel(private val c: AppContainer) : BaseViewModel() {
    val causes: StateFlow<List<Cause>> = c.journal.causes.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun add(name: String, color: Int) = launchSafe { c.journal.addCause(name, color) }
    fun rename(cause: Cause, name: String, color: Int) = launchSafe {
        c.journal.renameCause(cause, name)
        c.journal.updateCause(cause.copy(name = name.trim(), colorArgb = color))
    }
    fun setArchived(cause: Cause, v: Boolean) = launchSafe { c.journal.updateCause(cause.copy(isArchived = v)) }
    fun delete(cause: Cause) = launchSafe(onDone = { say("علت حذف شد") }) { c.journal.deleteCause(cause.id) }
}

/** مدیریت علت‌ها: هیچ علتی از پیش تعریف نشده است؛ همه را کاربر می‌سازد و ویرایش می‌کند */
@Composable
fun CausesScreen(onBack: () -> Unit) {
    val vm = rasaViewModel { CausesViewModel(it) }
    val causes by vm.causes.collectAsStateWithLifecycle()
    val snack = LocalSnackbar.current
    CollectMessages(vm.messages) { snack.showSnackbar(it) }
    var edit by remember { mutableStateOf<Cause?>(null) }
    var deleting by remember { mutableStateOf<Cause?>(null) }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = { RasaTopBar("علت‌ها", onBack) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { edit = Cause(name = "", colorArgb = RasaPalette.colors[causes.size % RasaPalette.colors.size]) },
                icon = { Icon(Icons.Rounded.Add, null) }, text = { Text("علت جدید") }
            )
        }
    ) { pad ->
        if (causes.isEmpty()) {
            Box(Modifier.padding(pad)) {
                EmptyState(Icons.Rounded.Sell, "علتی تعریف نشده است",
                    "علت‌ها (مثل خستگی یا فشار کار) را خودتان می‌سازید و هنگام ثبت واقعه یا انجام‌ندادن یک عادت انتخاب می‌کنید.")
            }
        } else LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(causes, key = { it.id }) { cause ->
                GlassCard(onClick = { edit = cause }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(20.dp).clip(CircleShape).background(Color(cause.colorArgb)))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(cause.name, style = MaterialTheme.typography.titleSmall)
                            if (cause.isArchived) Text("بایگانی‌شده", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { vm.setArchived(cause, !cause.isArchived) }) { Text(if (cause.isArchived) "بازیابی" else "بایگانی") }
                        IconButton(onClick = { deleting = cause }) { Icon(Icons.Rounded.Delete, "حذف", tint = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }

    edit?.let { cause ->
        var name by remember(cause) { mutableStateOf(cause.name) }
        var color by remember(cause) { mutableIntStateOf(cause.colorArgb) }
        AlertDialog(
            onDismissRequest = { edit = null },
            title = { Text(if (cause.id == 0L) "علت جدید" else "ویرایش علت") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    RasaTextField(name, { name = it }, "نام علت")
                    ColorPickerRow(color) { color = it }
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    if (cause.id == 0L) vm.add(name, color) else vm.rename(cause, name, color)
                    edit = null
                }) { Text("ذخیره") }
            },
            dismissButton = { TextButton(onClick = { edit = null }) { Text("انصراف") } }
        )
    }
    deleting?.let { cause ->
        ConfirmDialog("حذف علت «${cause.name}»",
            "این علت از تمام واقعه‌ها و ثبت‌هایی که به آن وصل بودند برداشته می‌شود (خود آن‌ها حذف نمی‌شوند). برای حفظ آمار گذشته بهتر است بایگانی کنید.",
            "حذف", danger = true, onConfirm = { vm.delete(cause); deleting = null }, onDismiss = { deleting = null })
    }
}
