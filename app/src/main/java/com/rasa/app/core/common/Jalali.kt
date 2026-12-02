package com.rasa.app.core.common

/** تاریخ شمسی. ذخیره‌سازی در پایگاه داده همیشه به‌صورت epochDay میلادی است. */
data class JalaliDate(val year: Int, val month: Int, val day: Int)

/**
 * تبدیل دقیق تاریخ شمسی/میلادی بر پایه الگوریتم ۳۳ ساله (مناسب برای سال‌های ۱۱۷۸ تا ۱۶۳۳ شمسی).
 * پیاده‌سازی خالص Kotlin است تا در تست‌های JVM هم قابل آزمون باشد.
 */
object Jalali {
    val monthNames = listOf(
        "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"
    )

    /** ترتیب هفته ایرانی: شنبه تا جمعه */
    val weekdayNames = listOf("شنبه", "یکشنبه", "دوشنبه", "سه‌شنبه", "چهارشنبه", "پنجشنبه", "جمعه")
    val weekdayShort = listOf("ش", "ی", "د", "س", "چ", "پ", "ج")

    private val gDaysBeforeMonth = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)

    fun isGregorianLeap(y: Int) = (y % 4 == 0 && y % 100 != 0) || y % 400 == 0

    fun gregorianToJalali(gy: Int, gm: Int, gd: Int): JalaliDate {
        val gy2 = if (gm > 2) gy + 1 else gy
        var days = 355666 + 365 * gy + (gy2 + 3) / 4 - (gy2 + 99) / 100 + (gy2 + 399) / 400 + gd + gDaysBeforeMonth[gm - 1]
        var jy = -1595 + 33 * (days / 12053)
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            jy += (days - 1) / 365
            days = (days - 1) % 365
        }
        val jm: Int
        val jd: Int
        if (days < 186) {
            jm = 1 + days / 31
            jd = 1 + days % 31
        } else {
            jm = 7 + (days - 186) / 30
            jd = 1 + (days - 186) % 30
        }
        return JalaliDate(jy, jm, jd)
    }

    /** نتیجه: سه عدد (سال، ماه، روز) میلادی */
    fun jalaliToGregorian(jy0: Int, jm: Int, jd: Int): Triple<Int, Int, Int> {
        val jy = jy0 + 1595
        var days = -355668 + 365 * jy + (jy / 33) * 8 + ((jy % 33) + 3) / 4 + jd +
            (if (jm < 7) (jm - 1) * 31 else (jm - 7) * 30 + 186)
        var gy = 400 * (days / 146097)
        days %= 146097
        if (days > 36524) {
            days -= 1
            gy += 100 * (days / 36524)
            days %= 36524
            if (days >= 365) days += 1
        }
        gy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            gy += (days - 1) / 365
            days = (days - 1) % 365
        }
        var gd = days + 1
        val monthLengths = intArrayOf(
            0, 31, if (isGregorianLeap(gy)) 29 else 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31
        )
        var gm = 0
        while (gm < 13 && gd > monthLengths[gm]) {
            gd -= monthLengths[gm]
            gm++
        }
        return Triple(gy, gm, gd)
    }

    fun fromEpochDay(epochDay: Long): JalaliDate {
        val d = java.time.LocalDate.ofEpochDay(epochDay)
        return gregorianToJalali(d.year, d.monthValue, d.dayOfMonth)
    }

    fun toEpochDay(jy: Int, jm: Int, jd: Int): Long {
        val (gy, gm, gd) = jalaliToGregorian(jy, jm, jd)
        return java.time.LocalDate.of(gy, gm, gd).toEpochDay()
    }

    fun toEpochDay(d: JalaliDate) = toEpochDay(d.year, d.month, d.day)

    fun isLeap(jy: Int): Boolean = daysInMonth(jy, 12) == 30

    fun daysInMonth(jy: Int, jm: Int): Int = when {
        jm <= 6 -> 31
        jm <= 11 -> 30
        else -> {
            // اسفند: ۳۰ روز اگر روز اول فروردین سال بعد دقیقاً ۳۰ روز بعد از ۱ اسفند باشد
            val start = toEpochDay(jy, 12, 1)
            val next = toEpochDay(jy + 1, 1, 1)
            (next - start).toInt()
        }
    }
}
