package com.rasa.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.rasa.app.core.common.DateUtils
import com.rasa.app.core.database.RasaDatabase
import com.rasa.app.core.database.entity.*
import com.rasa.app.data.AppContainer
import com.rasa.app.data.ThemeMode
import com.rasa.app.domain.ReportOptions
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.Executors

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RepositoryTest {
    private lateinit var db: RasaDatabase
    private lateinit var c: AppContainer
    private val today = DateUtils.today()

    @Before fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, RasaDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor(Executors.newSingleThreadExecutor())
            .setTransactionExecutor(Executors.newSingleThreadExecutor())
            .build()
        c = AppContainer(ctx, db)
    }

    @After fun tearDown() { db.close() }

    private fun run(block: suspend () -> Unit) = runBlocking { block() }
    private suspend fun newPeriod(days: Int = 21) = c.periods.create("دوره آزمایشی", today, days)
    private suspend fun newHabit(name: String = "مطالعه", type: HabitType = HabitType.BOOLEAN, goal: Double? = null) =
        c.habits.save(Habit(name = name, colorArgb = 1, type = type, dailyGoal = goal, startDate = today))

    @Test fun freshInstallHasNoDefaults() = run {
        assertTrue(c.habits.habits.first().isEmpty())
        assertTrue(c.metrics.metrics.first().isEmpty())
        assertTrue(c.habits.categories.first().isEmpty())
        assertTrue(c.journal.causes.first().isEmpty())
        assertTrue(c.periods.periods.first().isEmpty())
    }

    @Test fun createEditArchiveDeleteHabit() = run {
        val id = newHabit("ورزش")
        assertEquals("ورزش", c.habits.get(id)!!.name)
        c.habits.save(c.habits.get(id)!!.copy(name = "پیاده‌روی"))
        assertEquals("پیاده‌روی", c.habits.get(id)!!.name)

        val p = newPeriod()
        c.entries.saveHabitEntry(DailyHabitEntry(habitId = id, periodId = p, date = today), emptySet(), true)
        c.habits.setArchived(id, true)
        assertTrue(c.habits.get(id)!!.isArchived)
        assertEquals(1, c.entries.habitEntriesOfDay(id, p, today).size) // تاریخچه حفظ شد

        c.habits.deletePermanently(id)
        assertNull(c.habits.get(id))
    }

    @Test fun blankNameIsRejected() = run {
        try { c.habits.save(Habit(name = "  ", colorArgb = 1, startDate = today)); fail() } catch (_: IllegalArgumentException) {}
    }

    @Test fun renameKeepsHistory() = run {
        val h = newHabit("قدیمی"); val p = newPeriod()
        c.entries.saveHabitEntry(DailyHabitEntry(habitId = h, periodId = p, date = today), emptySet(), true)
        c.habits.save(c.habits.get(h)!!.copy(name = "جدید"))
        assertEquals(1, c.entries.habitEntriesOfDay(h, p, today).size)
    }

    @Test fun metricCreationAndMultipleEntriesPerDay() = run {
        val p = newPeriod()
        val m = c.metrics.save(MetricDefinition(name = "چای", type = MetricType.COUNT, colorArgb = 1, multiplePerDay = true))
        val metric = c.metrics.get(m)!!
        c.entries.saveMetricEntry(DailyMetricEntry(metricId = m, periodId = p, date = today, valueNumber = 1.0), metric)
        c.entries.saveMetricEntry(DailyMetricEntry(metricId = m, periodId = p, date = today, valueNumber = 1.0), metric)
        c.entries.saveMetricEntry(DailyMetricEntry(metricId = m, periodId = p, date = today, valueNumber = 1.0), metric)
        val entries = c.entries.metricEntriesOfDay(m, p, today)
        assertEquals(3, entries.size)
        assertEquals(3.0, entries.sumOf { it.valueNumber ?: 0.0}, 0.0)
    }

    @Test fun singlePerDayDoesNotDuplicate() = run {
        val h = newHabit(); val p = newPeriod()
        c.entries.saveHabitEntry(DailyHabitEntry(habitId = h, periodId = p, date = today), emptySet(), true)
        c.entries.saveHabitEntry(DailyHabitEntry(habitId = h, periodId = p, date = today, status = EntryStatus.PARTIAL), emptySet(), true)
        val list = c.entries.habitEntriesOfDay(h, p, today)
        assertEquals(1, list.size); assertEquals(EntryStatus.PARTIAL, list[0].status)
    }

    @Test fun cycleBooleanCyclesThroughStates() = run {
        val h = newHabit(); val p = newPeriod()
        c.entries.cycleBoolean(h, p, today)
        assertEquals(EntryStatus.DONE, c.entries.habitEntriesOfDay(h, p, today).single().status)
        c.entries.cycleBoolean(h, p, today)
        assertEquals(EntryStatus.NOT_DONE, c.entries.habitEntriesOfDay(h, p, today).single().status)
        c.entries.cycleBoolean(h, p, today)
        assertTrue(c.entries.habitEntriesOfDay(h, p, today).isEmpty())
    }

    @Test fun eventWithMultipleCausesAndLinks() = run {
        val h = newHabit("ورزش"); val m = c.metrics.save(MetricDefinition(name = "انرژی", colorArgb = 1))
        val c1 = c.journal.addCause("خستگی", 1); val c2 = c.journal.addCause("فشار کاری", 2)
        assertEquals(c1, c.journal.addCause("خستگی", 3)) // تکراری ساخته نمی‌شود
        val id = c.journal.saveEvent(
            Event(title = "روز سخت", dateTime = DateUtils.nowMillis(), date = today, mood = "کسل"),
            setOf(c1, c2), setOf(h), setOf(m), listOf("کار", "شب")
        )
        val d = c.journal.detail(id)!!
        assertEquals(setOf("خستگی", "فشار کاری"), d.causes.map { it.name }.toSet())
        assertEquals(h, d.links.mapNotNull { it.habitId }.single())
        assertEquals(m, d.links.mapNotNull { it.metricId }.single())
        assertEquals(setOf("کار", "شب"), d.tags.toSet())
    }

    @Test fun newPeriodKeepsOldPeriodData() = run {
        val h = newHabit(); val p1 = newPeriod(7)
        c.entries.saveHabitEntry(DailyHabitEntry(habitId = h, periodId = p1, date = today), emptySet(), true)
        val p2 = c.periods.create("دوره دوم", today + 10, 30, copyFromPeriodId = p1)
        assertEquals(2, c.periods.periods.first().size)
        assertEquals(today + 10 + 29, c.periods.get(p2)!!.endDate)
        assertEquals(1, c.entries.habitEntriesOfDay(h, p1, today).size)
    }

    @Test fun habitReportKeepsUserTextAndMarksMissing() = run {
        val h = newHabit("خواندن قرآن", HabitType.DURATION, 20.0); val p = newPeriod(3)
        val cause = c.journal.addCause("بی‌حوصلگی", 1)
        c.entries.saveHabitEntry(
            DailyHabitEntry(habitId = h, periodId = p, date = today, status = EntryStatus.NOT_DONE, note = "یادداشت شخصی من"),
            setOf(cause), true
        )
        val text = c.reports.habitReport(p, h, ReportOptions())
        assertTrue(text.contains("گزارش تحلیلی رفتار از اپلیکیشن رَسا"))
        assertTrue(text.contains("خواندن قرآن"))
        assertTrue(text.contains("بی‌حوصلگی"))
        assertTrue(text.contains("یادداشت شخصی من"))
        assertTrue(text.contains("ثبت نشده"))
    }

    @Test fun backupAndRestoreRoundTrip() = run {
        val h = newHabit("مطالعه"); val p = newPeriod()
        val cause = c.journal.addCause("خستگی", 1)
        c.entries.saveHabitEntry(DailyHabitEntry(habitId = h, periodId = p, date = today, status = EntryStatus.NOT_DONE), setOf(cause), true)
        c.journal.saveEvent(Event(title = "واقعه", dateTime = DateUtils.nowMillis(), date = today), setOf(cause), setOf(h), emptySet(), emptyList())

        val snapshot = c.backup.snapshot()
        val bytes = c.backup.toBytes(snapshot, "pass-1234")
        assertTrue(c.backup.needsPassword(bytes))
        val parsed = c.backup.fromBytes(bytes, "pass-1234")

        // تغییر داده‌ها، سپس بازیابی
        c.habits.deletePermanently(h)
        assertTrue(c.habits.habits.first().isEmpty())
        c.backup.restore(parsed)

        assertEquals(1, c.habits.habits.first().size)
        assertEquals(1, c.entries.habitEntriesOfDay(h, p, today).size)
        assertEquals(setOf(cause), c.entries.causeIdsOf(c.entries.habitEntriesOfDay(h, p, today).single().id))
        assertEquals(1, c.journal.events.first().size)
    }

    @Test fun invalidBackupDoesNotTouchData() = run {
        newHabit("باید بماند")
        val bad = c.backup.snapshot().copy(format = "x")
        try { c.backup.restore(bad); fail() } catch (_: Exception) {}
        assertEquals(1, c.habits.habits.first().size)
    }

    @Test fun themePreferencePersists() = run {
        c.settings.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, c.settings.themeMode.first())
        c.settings.setThemeMode(ThemeMode.LIGHT)
        assertEquals(ThemeMode.LIGHT, c.settings.themeMode.first())
    }
}
