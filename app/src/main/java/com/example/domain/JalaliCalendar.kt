package com.example.domain

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class JalaliDate(val year: Int, val month: Int, val day: Int)

object JalaliCalendar {
    private val persianDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

    val monthNames = arrayOf(
        "فروردین", "اردیبهشت", "خرداد",
        "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر",
        "دی", "بهمن", "اسفند"
    )

    val weekDaysPersian = arrayOf(
        "یک‌شنبه", "دوشنبه", "سه‌شنبه", "چهارشنبه", "پنج‌شنبه", "جمعه", "شنبه"
    )

    val weekDaysShortOrder = arrayOf(
        Calendar.SATURDAY to "ش",
        Calendar.SUNDAY to "ی",
        Calendar.MONDAY to "د",
        Calendar.TUESDAY to "س",
        Calendar.WEDNESDAY to "چ",
        Calendar.THURSDAY to "پ",
        Calendar.FRIDAY to "ج"
    )

    fun toPersianDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            if (ch in '0'..'9') {
                sb.append(persianDigits[ch - '0'])
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun toPersianDigits(number: Int): String = toPersianDigits(number.toString())

    fun toPersianDigits(number: Long): String = toPersianDigits(number.toString())

    fun todayIso(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return fmt.format(Calendar.getInstance().time)
    }

    fun offsetDaysIso(offsetDays: Int, baseIso: String = todayIso()): String {
        val cal = parseIsoToCalendar(baseIso)
        cal.add(Calendar.DAY_OF_MONTH, offsetDays)
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    fun parseIsoToCalendar(iso: String): Calendar {
        val cal = Calendar.getInstance()
        val parts = iso.split("-")
        if (parts.size == 3) {
            val y = parts[0].toIntOrNull()
            val m = parts[1].toIntOrNull()
            val d = parts[2].toIntOrNull()
            if (y != null && m != null && d != null) {
                cal.set(y, m - 1, d, 12, 0, 0)
                cal.set(Calendar.MILLISECOND, 0)
            }
        }
        return cal
    }

    fun gregorianToJalali(gy: Int, gm: Int, gd: Int): JalaliDate {
        val gdm = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        val gy2 = if (gm > 2) gy + 1 else gy
        var days = 355666 + (365 * gy) + ((gy2 + 3) / 4) - ((gy2 + 99) / 100) +
            ((gy2 + 399) / 400) + gd + gdm[gm - 1]
        var jy = -1595 + (33 * (days / 12053))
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
            jm = 1 + (days / 31)
            jd = 1 + (days % 31)
        } else {
            jm = 7 + ((days - 186) / 30)
            jd = 1 + ((days - 186) % 30)
        }
        return JalaliDate(jy, jm, jd)
    }

    fun formatFullPersianDate(iso: String = todayIso()): String {
        val cal = parseIsoToCalendar(iso)
        val j = gregorianToJalali(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
        val dayName = weekDaysPersian[cal.get(Calendar.DAY_OF_WEEK) - 1]
        val monthName = monthNames[(j.month - 1).coerceIn(0, 11)]
        return "$dayName ${toPersianDigits(j.day)} $monthName ${toPersianDigits(j.year)}"
    }

    fun formatShortPersianDate(iso: String): String {
        val cal = parseIsoToCalendar(iso)
        val j = gregorianToJalali(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
        val monthName = monthNames[(j.month - 1).coerceIn(0, 11)]
        return "${toPersianDigits(j.day)} $monthName"
    }

    fun formatCompactNumeric(iso: String): String {
        val cal = parseIsoToCalendar(iso)
        val j = gregorianToJalali(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
        return toPersianDigits(String.format(Locale.US, "%02d/%02d", j.month, j.day))
    }

    fun formatDurationPersian(totalMinutes: Int): String {
        if (totalMinutes <= 0) return "۰ دقیقه"
        val h = totalMinutes / 60
        val m = totalMinutes % 60
        return when {
            h > 0 && m > 0 -> "${toPersianDigits(h)} ساعت و ${toPersianDigits(m)} دقیقه"
            h > 0 -> "${toPersianDigits(h)} ساعت"
            else -> "${toPersianDigits(m)} دقیقه"
        }
    }

    fun formatDurationCompact(totalMinutes: Int): String {
        if (totalMinutes <= 0) return "۰ دقیقه"
        val h = totalMinutes / 60
        val m = totalMinutes % 60
        return when {
            h > 0 && m > 0 -> "${toPersianDigits(h)} ساعت و ${toPersianDigits(m)} دقیقه"
            h > 0 -> "${toPersianDigits(h)} ساعت"
            else -> "${toPersianDigits(m)} دقیقه"
        }
    }

    fun formatTimerClock(elapsedSeconds: Long): String {
        val safe = elapsedSeconds.coerceAtLeast(0L)
        val h = safe / 3600
        val m = (safe % 3600) / 60
        val s = safe % 60
        val raw = if (h > 0) {
            String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%02d:%02d", m, s)
        }
        return toPersianDigits(raw)
    }

    fun formatTimeAgo(timestampMs: Long): String {
        if (timestampMs <= 0L) return "همین الان"
        val diffSec = ((System.currentTimeMillis() - timestampMs) / 1000L).coerceAtLeast(0L)
        return when {
            diffSec < 60 -> "لحظاتی پیش"
            diffSec < 3600 -> "${toPersianDigits(diffSec / 60)} دقیقه پیش"
            diffSec < 86400 -> "${toPersianDigits(diffSec / 3600)} ساعت پیش"
            else -> "${toPersianDigits(diffSec / 86400)} روز پیش"
        }
    }

    fun formatClockHHmm(timestampMs: Long): String {
        val cal = Calendar.getInstance().apply {
            timeInMillis = if (timestampMs > 0) timestampMs else System.currentTimeMillis()
        }
        val raw = String.format(
            Locale.US,
            "%02d:%02d",
            cal.get(Calendar.HOUR_OF_DAY),
            cal.get(Calendar.MINUTE)
        )
        return toPersianDigits(raw)
    }

    fun dayOfWeekIndex(iso: String): Int = parseIsoToCalendar(iso).get(Calendar.DAY_OF_WEEK)
}
