package com.rasa.app.feature.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.rasa.app.core.common.BaseViewModel
import com.rasa.app.core.common.rasaViewModel
import com.rasa.app.core.design.GlassCard
import com.rasa.app.core.design.SwitchRow
import com.rasa.app.core.design.ChoiceChips
import com.rasa.app.data.AppContainer
import com.rasa.app.data.ThemeMode
import com.rasa.app.feature.common.CollectMessages
import com.rasa.app.feature.common.LocalSnackbar
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class SettingsViewModel(private val c: AppContainer) : BaseViewModel() {
    val theme: StateFlow<ThemeMode> = c.settings.themeMode.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemeMode.SYSTEM)
    val reduceMotion: StateFlow<Boolean> = c.settings.reduceMotion.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    fun setTheme(m: ThemeMode) = launchSafe { c.settings.setThemeMode(m) }
    fun setReduceMotion(v: Boolean) = launchSafe { c.settings.setReduceMotion(v) }
}

data class SettingsLinks(
    val onPeriods: () -> Unit, val onHabits: () -> Unit, val onMetrics: () -> Unit, val onCategories: () -> Unit,
    val onCauses: () -> Unit, val onBackup: () -> Unit, val onReport: () -> Unit
)

@Composable
fun SettingsScreen(links: SettingsLinks) {
    val vm = rasaViewModel { SettingsViewModel(it) }
    val theme by vm.theme.collectAsStateWithLifecycle()
    val reduce by vm.reduceMotion.collectAsStateWithLifecycle()
    val snack = LocalSnackbar.current
    CollectMessages(vm.messages) { snack.showSnackbar(it) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("تنظیمات", style = MaterialTheme.typography.headlineSmall)

        GlassCard {
            Text("ظاهر برنامه", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            ChoiceChips(
                listOf(ThemeMode.SYSTEM to "پیرو سیستم", ThemeMode.LIGHT to "روشن", ThemeMode.DARK to "تاریک"), theme
            ) { vm.setTheme(it) }
            SwitchRow("کاهش انیمیشن‌ها", "رابط ساده‌تر و بدون حرکت‌های اضافی", reduce) { vm.setReduceMotion(it) }
        }

        GlassCard {
            Text("مدیریت داده‌ها", style = MaterialTheme.typography.titleMedium)
            LinkRow(Icons.Rounded.DateRange, "دوره‌های پیگیری", links.onPeriods)
            LinkRow(Icons.Rounded.Checklist, "عادت‌ها", links.onHabits)
            LinkRow(Icons.Rounded.Insights, "شاخص‌ها", links.onMetrics)
            LinkRow(Icons.Rounded.Category, "دسته‌بندی‌ها", links.onCategories)
            LinkRow(Icons.Rounded.Sell, "علت‌ها", links.onCauses)
        }

        GlassCard {
            Text("گزارش و پشتیبان", style = MaterialTheme.typography.titleMedium)
            LinkRow(Icons.Rounded.Description, "گزارش برای تحلیل در ChatGPT", links.onReport)
            LinkRow(Icons.Rounded.Backup, "پشتیبان‌گیری و بازیابی", links.onBackup)
        }

        GlassCard {
            Text("حریم خصوصی", style = MaterialTheme.typography.titleMedium)
            Text(
                "رَسا کاملاً آفلاین کار می‌کند، حساب کاربری ندارد و هیچ داده‌ای را به اینترنت نمی‌فرستد. همه اطلاعات فقط روی همین گوشی ذخیره می‌شوند و هر خروجی (پشتیبان یا گزارش) را خودتان می‌گیرید و خودتان جای دیگری می‌گذارید.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp)
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun LinkRow(icon: ImageVector, title: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Icon(icon, null)
        Spacer(Modifier.width(12.dp))
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, null)
    }
}
