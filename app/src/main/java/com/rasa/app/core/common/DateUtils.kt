package com.rasa.app.core.common

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

/** ابزارهای تاریخ: همه تاریخ‌ها به‌صورت epochDay (Long) ذخیره می‌شوند. */
object DateUtils {
    fun today(): Long = LocalDate.now().toEpochDay()

    /** شاخص روز هفته ایرانی: شنبه=۰ ... جمعه=۶ */
    fun weekdayIndex(epochDay: Long): Int {
        val dow = LocalDate.ofEpochDay(epochDay).dayOfWeek
        return when (dow) {
            DayOfWeek.SATURDAY -> 0
            DayOfWeek.SUNDAY -> 1
            DayOfWeek.MONDAY -> 2
            DayOfWeek.TUESDAY -> 3
            DayOfWeek.WEDNESDAY -> 4
            DayOfWeek.THURSDAY -> 5
            DayOfWeek.FRIDAY -> 6
        }
    }

    /** اولین شنبه‌ی (یا خود روز) هفته‌ی شامل این تاریخ */
    fun weekStart(epochDay: Long): Long = epochDay - weekdayIndex(epochDay)

    fun nowMillis(): Long = System.currentTimeMillis()

    fun epochDayOfMillis(millis: Long): Long =
        java.time.Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

    fun minutesOfDayOfMillis(millis: Long): Int {
        val t = java.time.Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalTime()
        return t.hour * 60 + t.minute
    }

    fun millisOf(epochDay: Long, minutesOfDay: Int): Long =
        LocalDate.ofEpochDay(epochDay).atStartOfDay(ZoneId.systemDefault())
            .plusMinutes(minutesOfDay.toLong()).toInstant().toEpochMilli()

    fun dayInRange(day: Long, start: Long, end: Long) = day in start..end
}

object Fa {
    private val digits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

    /** تبدیل ارقام لاتین به فارسی */
    fun digits(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) {
            if (c in '0'..'9') sb.append(digits[c - '0'])
            else if (c == '.') sb.append('٫')
            else sb.append(c)
        }
        return sb.toString()
    }

    fun n(v: Int) = digits(v.toString())
    fun n(v: Long) = digits(v.toString())

    /** عدد اعشاری با حداکثر [maxDecimals] رقم؛ اعداد صحیح بدون اعشار */
    fun n(v: Double, maxDecimals: Int = 1): String {
        if (v.isNaN() || v.isInfinite()) return "—"
        val rounded = "%.${maxDecimals}f".format(java.util.Locale.US, v)
        val trimmed = if (rounded.contains('.')) rounded.trimEnd('0').trimEnd('.') else rounded
        return digits(if (trimmed == "-0") "0" else trimmed)
    }

    /** تبدیل رقم‌های فارسی/عربی ورودی کاربر به لاتین برای تجزیه عدد */
    fun toLatinDigits(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) {
            when (c) {
                in '۰'..'۹' -> sb.append('0' + (c - '۰'))
                in '٠'..'٩' -> sb.append('0' + (c - '٠'))
                '٫', '،', ',' -> sb.append('.')
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    fun parseDouble(s: String): Double? = toLatinDigits(s.trim()).toDoubleOrNull()

    fun date(epochDay: Long): String {
        val j = Jalali.fromEpochDay(epochDay)
        return digits("${j.year}/${"%02d".format(j.month)}/${"%02d".format(j.day)}")
    }

    fun dateLong(epochDay: Long): String {
        val j = Jalali.fromEpochDay(epochDay)
        val wd = Jalali.weekdayNames[DateUtils.weekdayIndex(epochDay)]
        return "$wd ${n(j.day)} ${Jalali.monthNames[j.month - 1]} ${n(j.year)}"
    }

    fun dateShort(epochDay: Long): String {
        val j = Jalali.fromEpochDay(epochDay)
        return "${n(j.day)} ${Jalali.monthNames[j.month - 1]}"
    }

    fun time(minutesOfDay: Int): String =
        digits("%02d:%02d".format(minutesOfDay / 60, minutesOfDay % 60))

    fun duration(minutes: Double): String {
        val m = Math.round(minutes).toInt()
        return when {
            m < 60 -> "${n(m)} دقیقه"
            m % 60 == 0 -> "${n(m / 60)} ساعت"
            else -> "${n(m / 60)} ساعت و ${n(m % 60)} دقیقه"
        }
    }

    fun percent(v: Double?): String = if (v == null) "ثبت نشده" else "${n(Math.round(v).toInt())}٪"
}
