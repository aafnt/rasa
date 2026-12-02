package com.rasa.app.feature.backup

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.rasa.app.core.common.BaseViewModel
import com.rasa.app.core.common.DateUtils
import com.rasa.app.core.common.Fa
import com.rasa.app.core.common.Jalali
import com.rasa.app.core.common.rasaViewModel
import com.rasa.app.core.design.*
import com.rasa.app.data.AppContainer
import com.rasa.app.data.AutoBackupConfig
import com.rasa.app.data.backup.*
import com.rasa.app.feature.common.CollectMessages
import com.rasa.app.feature.common.LocalSnackbar
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

data class RestorePreview(val file: BackupFile, val summary: BackupSummary)

class BackupViewModel(private val c: AppContainer) : BaseViewModel() {
    val auto: StateFlow<AutoBackupConfig> = c.settings.autoBackup
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AutoBackupConfig())

    var busy by mutableStateOf(false); private set
    var pendingBytes by mutableStateOf<ByteArray?>(null); private set
    var needPassword by mutableStateOf(false); private set
    var preview by mutableStateOf<RestorePreview?>(null); private set

    fun export(uri: Uri, password: String?) = launchSafe(onDone = { busy = false }) {
        busy = true
        try {
            val s = c.backup.exportTo(uri, password)
            say("پشتیبان تهیه شد: ${Fa.n(s.habits)} عادت، ${Fa.n(s.habitEntries + s.metricEntries)} ثبت، ${Fa.n(s.events)} واقعه")
        } catch (e: BackupException) { say(e.message ?: "تهیه پشتیبان انجام نشد") } finally { busy = false }
    }

    /** مرحله ۱ بازیابی: خواندن و اعتبارسنجی فایل بدون تغییر در داده‌های فعلی */
    fun openFile(uri: Uri) = launchSafe {
        busy = true
        try {
            val bytes = c.backup.readBytes(uri)
            if (c.backup.needsPassword(bytes)) { pendingBytes = bytes; needPassword = true } else parse(bytes, null)
        } catch (e: BackupException) { say(e.message ?: "فایل خوانده نشد") } finally { busy = false }
    }

    fun submitPassword(pw: String) = launchSafe {
        val bytes = pendingBytes ?: return@launchSafe
        try { parse(bytes, pw); needPassword = false } catch (e: BackupException) { say(e.message ?: "گذرواژه نادرست است") }
    }

    private fun parse(bytes: ByteArray, pw: String?) {
        val file = c.backup.fromBytes(bytes, pw)
        preview = RestorePreview(file, BackupCodec.summary(file))
        pendingBytes = null
    }

    fun cancelRestore() { pendingBytes = null; needPassword = false; preview = null }

    /** مرحله ۲: پس از تأیید کاربر */
    fun confirmRestore() = launchSafe {
        val p = preview ?: return@launchSafe
        busy = true
        try {
            c.backup.restore(p.file)
            preview = null
            say("اطلاعات با موفقیت بازیابی شد")
        } catch (e: Exception) { say("بازیابی انجام نشد و داده‌های فعلی دست‌نخورده ماندند: ${e.message}") } finally { busy = false }
    }

    fun setAutoEnabled(v: Boolean, context: android.content.Context) = launchSafe {
        c.settings.setAutoBackupEnabled(v)
        val cfg = auto.value
        AutoBackupWorker.schedule(context, v, cfg.intervalDays)
    }

    fun setInterval(days: Int, context: android.content.Context) = launchSafe {
        c.settings.setAutoBackupInterval(days)
        AutoBackupWorker.schedule(context, auto.value.enabled, days)
    }

    fun setFolder(uri: Uri, context: android.content.Context) = launchSafe {
        c.settings.setAutoBackupFolder(uri.toString())
        AutoBackupWorker.schedule(context, auto.value.enabled, auto.value.intervalDays)
        say("پوشه پشتیبان انتخاب شد")
    }
}

@Composable
fun BackupScreen(onBack: () -> Unit) {
    val vm = rasaViewModel { BackupViewModel(it) }
    val auto by vm.auto.collectAsStateWithLifecycle()
    val snack = LocalSnackbar.current
    CollectMessages(vm.messages) { snack.showSnackbar(it) }
    val context = LocalContext.current

    var usePassword by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var password2 by remember { mutableStateOf("") }
    var restorePw by remember { mutableStateOf("") }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.export(uri, if (usePassword) password else null)
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.openFile(uri) }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            vm.setFolder(uri, context)
        }
    }
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    val passwordsOk = !usePassword || (password.length >= 6 && password == password2)

    Scaffold(containerColor = Color.Transparent, topBar = { RasaTopBar("پشتیبان‌گیری و بازیابی", onBack) }) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())

            GlassCard {
                Text("پشتیبان دستی", style = MaterialTheme.typography.titleMedium)
                Text("یک فایل JSON نسخه‌دار از همه اطلاعات شما ساخته می‌شود. محل ذخیره را خودتان انتخاب می‌کنید و می‌توانید آن را به گوشی دیگری منتقل کنید.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 6.dp))
                SwitchRow("رمزگذاری با گذرواژه", "بدون گذرواژه، فایل پشتیبان بازیابی نمی‌شود؛ آن را فراموش نکنید", usePassword) { usePassword = it }
                if (usePassword) {
                    OutlinedTextField(password, { password = it }, label = { Text("گذرواژه (حداقل ۶ نویسه)") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(password2, { password2 = it }, label = { Text("تکرار گذرواژه") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
                        isError = password2.isNotEmpty() && password != password2)
                }
                Spacer(Modifier.height(8.dp))
                Button(enabled = passwordsOk && !vm.busy, modifier = Modifier.fillMaxWidth(), onClick = {
                    val j = Jalali.fromEpochDay(DateUtils.today())
                    exporter.launch("Rasa-backup-%04d-%02d-%02d.json".format(j.year, j.month, j.day))
                }) { Icon(Icons.Rounded.Backup, null); Spacer(Modifier.width(8.dp)); Text("تهیه فایل پشتیبان") }
            }

            GlassCard {
                Text("بازیابی از فایل", style = MaterialTheme.typography.titleMedium)
                Text("فایل ابتدا بررسی می‌شود و قبل از هر تغییری، خلاصه‌اش را می‌بینید و تأیید می‌دهید. پیش از جایگزینی هم یک نسخه ایمنی از داده‌های فعلی در حافظه برنامه نگه‌داری می‌شود.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 6.dp))
                OutlinedButton(enabled = !vm.busy, modifier = Modifier.fillMaxWidth(),
                    onClick = { importer.launch(arrayOf("application/json", "application/octet-stream", "text/plain", "*/*")) }) {
                    Icon(Icons.Rounded.Restore, null); Spacer(Modifier.width(8.dp)); Text("انتخاب فایل پشتیبان")
                }
            }

            GlassCard {
                Text("پشتیبان‌گیری خودکار", style = MaterialTheme.typography.titleMedium)
                SwitchRow("فعال‌سازی", "فایل پشتیبان بدون رمز در پوشه انتخابی شما ذخیره می‌شود (۱۰ نسخه آخر نگه داشته می‌شود)", auto.enabled) { on ->
                    if (on && auto.folderUri == null) {
                        folderPicker.launch(null)
                    }
                    if (on && Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    vm.setAutoEnabled(on, context)
                }
                Text("تناوب", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
                ChoiceChips(listOf(1 to "روزانه", 7 to "هفتگی"), auto.intervalDays) { vm.setInterval(it, context) }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { folderPicker.launch(null) }) {
                    Text(if (auto.folderUri == null) "انتخاب پوشه ذخیره" else "تغییر پوشه ذخیره")
                }
                if (auto.folderUri == null && auto.enabled) {
                    Text("هنوز پوشه‌ای انتخاب نشده است؛ تا انتخاب پوشه، پشتیبان خودکار انجام نمی‌شود.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                if (auto.lastStatus.isNotBlank()) {
                    Text("آخرین وضعیت: ${auto.lastStatus}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp),
                        color = if (auto.lastStatus.startsWith("ناموفق")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (auto.lastSuccessAt > 0) {
                    Text("آخرین پشتیبان موفق: ${Fa.dateLong(DateUtils.epochDayOfMillis(auto.lastSuccessAt))}", style = MaterialTheme.typography.bodySmall)
                }
                Text("اندروید گاهی اجرای کارهای پس‌زمینه را به تأخیر می‌اندازد؛ زمان دقیق اجرا تضمین‌شده نیست.", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }

    if (vm.needPassword) {
        AlertDialog(
            onDismissRequest = { vm.cancelRestore(); restorePw = "" },
            title = { Text("گذرواژه پشتیبان") },
            text = {
                OutlinedTextField(restorePw, { restorePw = it }, label = { Text("گذرواژه") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
            },
            confirmButton = { TextButton(enabled = restorePw.isNotEmpty(), onClick = { vm.submitPassword(restorePw) }) { Text("باز کردن") } },
            dismissButton = { TextButton(onClick = { vm.cancelRestore(); restorePw = "" }) { Text("انصراف") } }
        )
    }
    vm.preview?.let { p ->
        val s = p.summary
        ConfirmDialog(
            "جایگزینی اطلاعات فعلی؟",
            "این فایل شامل ${Fa.n(s.periods)} دوره، ${Fa.n(s.habits)} عادت، ${Fa.n(s.metrics)} شاخص، ${Fa.n(s.habitEntries)} ثبت عادت، ${Fa.n(s.metricEntries)} ثبت شاخص و ${Fa.n(s.events)} واقعه است " +
                "(ساخته‌شده در ${Fa.dateLong(DateUtils.epochDayOfMillis(s.createdAt))}).\n\nتمام اطلاعات فعلی برنامه با محتوای این فایل جایگزین می‌شود.",
            "جایگزین کن", danger = true, onConfirm = { vm.confirmRestore(); restorePw = "" }, onDismiss = { vm.cancelRestore() }
        )
    }
}
