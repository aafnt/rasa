package com.rasa.app

import com.rasa.app.core.common.Jalali
import com.rasa.app.core.database.entity.*
import com.rasa.app.domain.DayStatus
import com.rasa.app.domain.Stats
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class StatsTest {
    private val day0 = LocalDate.of(2025, 1, 4).toEpochDay() // شنبه

    private fun habit(type: HabitType = HabitType.BOOLEAN, goal: Double? = null) =
        Habit(id = 1, name = "تست", colorArgb = 0xFF7B5CFF.toInt(), type = type, dailyGoal = goal, startDate = day0)

    private fun entry(day: Long, status: EntryStatus = EntryStatus.DONE, value: Double? = null) =
        DailyHabitEntry(id = day, habitId = 1, periodId = 1, date = day, status = status, valueNumber = value)

    @Test fun jalaliConversion() {
        val j = Jalali.fromEpochDay(LocalDate.of(2024, 3, 20).toEpochDay())
        assertEquals(1403, j.year); assertEquals(1, j.month); assertEquals(1, j.day)
        assertEquals(LocalDate.of(2024, 3, 20).toEpochDay(), Jalali.toEpochDay(1403, 1, 1))
    }

    @Test fun jalaliRoundTripOverManyDays() {
        for (d in LocalDate.of(2000, 1, 1).toEpochDay()..LocalDate.of(2040, 1, 1).toEpochDay() step 7) {
            assertEquals(d, Jalali.toEpochDay(Jalali.fromEpochDay(d)))
        }
    }

    @Test fun booleanDayResults() {
        val h = habit()
        assertEquals(DayStatus.UNRECORDED, Stats.dayResult(h, emptyList()).status)
        assertEquals(DayStatus.DONE, Stats.dayResult(h, listOf(entry(day0))).status)
        assertEquals(DayStatus.NOT_DONE, Stats.dayResult(h, listOf(entry(day0, EntryStatus.NOT_DONE))).status)
        assertEquals(DayStatus.PARTIAL, Stats.dayResult(h, listOf(entry(day0, EntryStatus.PARTIAL))).status)
    }

    @Test fun adherenceDistinguishesNotDoneFromUnrecorded() {
        val h = habit()
        val byDay = (0L..20L).associate { i ->
            val d = day0 + i
            d to when {
                i < 12 -> listOf(entry(d))
                i < 21 - 3 -> listOf(entry(d, EntryStatus.NOT_DONE))
                else -> emptyList() // سه روز آخر ثبت نشده
            }
        }.filterValues { it.isNotEmpty() }
        val s = Stats.habitStats(h, byDay, day0, day0 + 20)
        assertEquals(21, s.applicableDays)
        assertEquals(12, s.done)
        assertEquals(6, s.notDone)
        assertEquals(3, s.unrecorded)
        assertEquals(12 * 100.0 / 21, s.adherence!!, 0.001)
    }

    @Test fun twentyOneDayExampleFromSpec() {
        val h = habit()
        val byDay = (0L..20L).associate { i ->
            val d = day0 + i
            d to listOf(entry(d, if (i < 12) EntryStatus.DONE else EntryStatus.NOT_DONE))
        }
        val s = Stats.habitStats(h, byDay, day0, day0 + 20)
        assertEquals(12, s.done); assertEquals(9, s.notDone)
        assertEquals(57.14, s.adherence!!, 0.01)
    }

    @Test fun multipleEntriesPerDaySum() {
        val h = habit(HabitType.DURATION, goal = 20.0)
        val d = day0
        val r = Stats.dayResult(h, listOf(
            DailyHabitEntry(id = 1, habitId = 1, periodId = 1, date = d, valueNumber = 8.0),
            DailyHabitEntry(id = 2, habitId = 1, periodId = 1, date = d, valueNumber = 15.0)
        ))
        assertEquals(23.0, r.total!!, 0.0001)
        assertEquals(2, r.entryCount)
        assertEquals(DayStatus.DONE, r.status)
    }

    @Test fun partialWhenBelowGoal() {
        val h = habit(HabitType.COUNT, goal = 5.0)
        assertEquals(DayStatus.PARTIAL, Stats.dayResult(h, listOf(entry(day0, value = 3.0))).status)
    }

    @Test fun inactiveWeekdaysAreNotApplicable() {
        val h = habit().copy(activeDaysMask = 0b0000001) // فقط شنبه
        val s = Stats.habitStats(h, emptyMap(), day0, day0 + 13)
        assertEquals(2, s.applicableDays)
    }

    @Test fun pearson() {
        val a = (1L..20L).associateWith { it.toDouble() }
        val b = (1L..20L).associateWith { it * 2.0 + 1 }
        val r = Stats.pearson(a, b)!!
        assertEquals(1.0, r.r, 1e-9); assertTrue(r.reliable)
        assertNull(Stats.pearson(mapOf(1L to 1.0, 2L to 2.0), mapOf(1L to 1.0, 2L to 2.0)))
        assertFalse(Stats.pearson((1L..5L).associateWith { it.toDouble() }, (1L..5L).associateWith { -it.toDouble() })!!.reliable)
    }

    @Test fun summaryAndTrend() {
        val s = Stats.summarize((1L..10L).associateWith { it.toDouble() })
        assertEquals(10, s.count); assertEquals(5.5, s.avg!!, 1e-9)
        assertEquals(1.0, s.min!!, 0.0); assertEquals(10.0, s.max!!, 0.0)
    }
}
