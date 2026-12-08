package com.pocketledger.app.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Date helpers. Transaction dates are stored as ISO-8601 strings
 * ("2026-12-04T14:30:00") so they sort and compare correctly as text.
 * Budgets use "yyyy-MM" month keys.
 */
object DateUtils {

    private val isoFormat =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
    private val monthKeyFormat = SimpleDateFormat("yyyy-MM", Locale.US)
    private val displayDateFormat =
        SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
    private val displayDateTimeFormat =
        SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault())
    private val monthLabelFormat =
        SimpleDateFormat("MMMM yyyy", Locale.getDefault())
    private val shortMonthFormat = SimpleDateFormat("MMM", Locale.getDefault())

    fun nowIso(): String = isoFormat.format(Date())

    fun toIso(date: Date): String = isoFormat.format(date)

    fun parseIso(value: String): Date? = try {
        isoFormat.parse(value)
    } catch (e: Exception) {
        null
    }

    fun currentMonthKey(): String = monthKeyFormat.format(Date())

    fun monthKeyOf(date: Date): String = monthKeyFormat.format(date)

    fun monthKeyFromIso(iso: String): String = iso.take(7)

    /** Start of a "yyyy-MM" month as ISO instant (inclusive). */
    fun monthStartIso(monthKey: String): String = "$monthKey-01T00:00:00"

    /** First day of the month *after* [monthKey] (exclusive end of range). */
    fun monthEndIso(monthKey: String): String {
        val parts = monthKey.split("-")
        val year = parts[0].toInt()
        val month = parts[1].toInt() // 1-based
        val cal = Calendar.getInstance()
        cal.clear()
        cal.set(year, month - 1, 1)
        cal.add(Calendar.MONTH, 1)
        return isoFormat.format(cal.time)
    }

    /** Last N month keys ending with the current month, oldest first. */
    fun lastNMonthKeys(n: Int): List<String> {
        val cal = Calendar.getInstance()
        val keys = mutableListOf<String>()
        for (i in n - 1 downTo 0) {
            val c = Calendar.getInstance()
            c.time = cal.time
            c.add(Calendar.MONTH, -i)
            keys += monthKeyFormat.format(c.time)
        }
        return keys
    }

    fun formatDisplayDate(iso: String): String {
        val d = parseIso(iso) ?: return iso
        return displayDateFormat.format(d)
    }

    fun formatDisplayDateTime(iso: String): String {
        val d = parseIso(iso) ?: return iso
        return displayDateTimeFormat.format(d)
    }

    fun formatMonthLabel(monthKey: String): String {
        val parts = monthKey.split("-")
        val cal = Calendar.getInstance()
        cal.clear()
        cal.set(parts[0].toInt(), parts[1].toInt() - 1, 1)
        return monthLabelFormat.format(cal.time)
    }

    fun formatShortMonth(monthKey: String): String {
        val parts = monthKey.split("-")
        val cal = Calendar.getInstance()
        cal.clear()
        cal.set(parts[0].toInt(), parts[1].toInt() - 1, 1)
        return shortMonthFormat.format(cal.time)
    }

    /** A safe file-name fragment for the given month, e.g. "2026-12". */
    fun fileStamp(): String = monthKeyFormat.format(Date())

    /** Moves a "yyyy-MM" key by [delta] months (negative moves backwards). */
    fun shiftMonth(monthKey: String, delta: Int): String {
        val parts = monthKey.split("-")
        val cal = Calendar.getInstance()
        cal.clear()
        cal.set(parts[0].toInt(), parts[1].toInt() - 1, 1)
        cal.add(Calendar.MONTH, delta)
        return monthKeyFormat.format(cal.time)
    }

    /**
     * Compact "how long ago" label for timestamps in the past —
     * "just now", "4m ago", "3h ago", "2d ago". Used by the update checker's
     * "last checked" line.
     */
    fun since(epochMillis: Long): String {
        val minutes = (System.currentTimeMillis() - epochMillis) / 60_000L
        return when {
            minutes < 1 -> "just now"
            minutes < 60 -> "${minutes}m ago"
            minutes < 60 * 24 -> "${minutes / 60}h ago"
            else -> "${minutes / (60 * 24)}d ago"
        }
    }
}
