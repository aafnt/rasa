package com.rasa.app.data.backup

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.room.withTransaction
import com.rasa.app.core.common.DateUtils
import com.rasa.app.core.common.Jalali
import com.rasa.app.core.database.RasaDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class BackupManager(private val context: Context, private val db: RasaDatabase) {

    /** تصویر کامل پایگاه داده در یک تراکنش خواندنی */
    suspend fun snapshot(): BackupFile = db.withTransaction {
        val d = db.backupDao()
        BackupFile(
            schemaVersion = RasaDatabase.VERSION,
            appVersion = appVersion(),
            createdAt = DateUtils.nowMillis(),
            periods = d.periods(), periodItems = d.periodItems(), categories = d.categories(),
            habits = d.habits(), metrics = d.metrics(),
            habitEntries = d.habitEntries(), habitEntryCauses = d.habitEntryCauses(),
            metricEntries = d.metricEntries(), causes = d.causes(), events = d.events(),
            eventCauses = d.eventCauses(), eventLinks = d.eventLinks(), eventTags = d.eventTags(),
            weeklyReviews = d.weeklyReviews(), preferences = d.preferences()
        )
    }

    private fun appVersion(): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
    } catch (e: Exception) { "" }

    fun toBytes(file: BackupFile, password: String?): ByteArray {
        val plain = BackupCodec.encode(file).toByteArray(Charsets.UTF_8)
        return if (password.isNullOrEmpty()) plain else BackupCrypto.encrypt(plain, password)
    }

    fun fromBytes(bytes: ByteArray, password: String?): BackupFile {
        val plain = if (BackupCrypto.isEncrypted(bytes)) {
            if (password.isNullOrEmpty()) throw BackupException("این پشتیبان رمزگذاری شده است؛ گذرواژه را وارد کنید")
            BackupCrypto.decrypt(bytes, password)
        } else bytes
        return BackupCodec.decode(plain.toString(Charsets.UTF_8))
    }

    fun needsPassword(bytes: ByteArray) = BackupCrypto.isEncrypted(bytes)

    suspend fun exportTo(uri: Uri, password: String?): BackupSummary = withContext(Dispatchers.IO) {
        val file = snapshot()
        val bytes = toBytes(file, password)
        // بازخوانی و اعتبارسنجی نسخه تولیدشده پیش از نوشتن
        fromBytes(bytes, password)
        val out = context.contentResolver.openOutputStream(uri, "wt") ?: throw BackupException("امکان نوشتن در محل انتخابی نیست")
        out.use { it.write(bytes) }
        BackupCodec.summary(file)
    }

    suspend fun readBytes(uri: Uri): ByteArray = withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(uri) ?: throw BackupException("امکان خواندن فایل نیست")
        input.use { it.readBytes() }
    }

    /**
     * بازیابی کامل. پیش از هر تغییر یک نسخه ایمنی از وضعیت فعلی در حافظه داخلی برنامه ذخیره می‌شود
     * و خود بازیابی در یک تراکنش انجام می‌شود؛ در صورت خطا داده‌های فعلی دست‌نخورده می‌مانند.
     */
    suspend fun restore(file: BackupFile) = withContext(Dispatchers.IO) {
        BackupCodec.validate(file)
        saveSafetyCopy()
        db.withTransaction {
            val d = db.backupDao()
            d.clearEvents(); d.clearPeriods(); d.clearHabits(); d.clearMetrics()
            d.clearCategories(); d.clearCauses(); d.clearPreferences()
            d.putCategories(file.categories)
            d.putPeriods(file.periods)
            d.putPeriodItems(file.periodItems)
            d.putHabits(file.habits)
            d.putMetrics(file.metrics)
            d.putCauses(file.causes)
            d.putHabitEntries(file.habitEntries)
            d.putHabitEntryCauses(file.habitEntryCauses)
            d.putMetricEntries(file.metricEntries)
            d.putEvents(file.events)
            d.putEventCauses(file.eventCauses)
            d.putEventLinks(file.eventLinks)
            d.putEventTags(file.eventTags)
            d.putWeeklyReviews(file.weeklyReviews)
            d.putPreferences(file.preferences)
        }
    }

    private suspend fun saveSafetyCopy() {
        val dir = File(context.filesDir, "pre-restore").apply { mkdirs() }
        val f = File(dir, "pre-restore-${System.currentTimeMillis()}.json")
        f.writeText(BackupCodec.encode(snapshot()), Charsets.UTF_8)
        dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(3)?.forEach { it.delete() }
    }

    /** پشتیبان خودکار در پوشه انتخابی کاربر؛ ۱۰ نسخه آخر نگه داشته می‌شوند */
    suspend fun autoBackupTo(folderUri: Uri): String = withContext(Dispatchers.IO) {
        val folder = DocumentFile.fromTreeUri(context, folderUri)
        if (folder == null || !folder.canWrite()) throw BackupException("پوشه پشتیبان در دسترس نیست؛ پوشه را دوباره انتخاب کنید")
        val j = Jalali.fromEpochDay(DateUtils.today())
        val now = java.time.LocalTime.now()
        val name = "Rasa-backup-%04d-%02d-%02d-%02d%02d.json".format(j.year, j.month, j.day, now.hour, now.minute)
        val target = folder.createFile("application/json", name) ?: throw BackupException("ساخت فایل پشتیبان ممکن نشد")
        val bytes = toBytes(snapshot(), null)
        (context.contentResolver.openOutputStream(target.uri, "wt") ?: throw BackupException("نوشتن فایل ممکن نشد"))
            .use { it.write(bytes) }
        // اعتبارسنجی فایل نوشته‌شده
        fromBytes(readBytes(target.uri), null)
        folder.listFiles().filter { it.name?.startsWith("Rasa-backup-") == true }
            .sortedByDescending { it.name }.drop(10).forEach { it.delete() }
        name
    }
}
