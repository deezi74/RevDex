package com.deezi.revdex.ui

import com.deezi.revdex.core.DueInfo
import com.deezi.revdex.core.DueStatus
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Fmt {
    private val date = SimpleDateFormat("MMM d, yyyy", Locale.US)
    private val num = NumberFormat.getIntegerInstance(Locale.US)
    private val money = NumberFormat.getCurrencyInstance(Locale.US)

    fun date(millis: Long?): String = millis?.let { date.format(Date(it)) } ?: "—"
    fun miles(m: Int?): String = m?.let { num.format(it) + " mi" } ?: "—"
    fun num(m: Int): String = num.format(m)
    fun money(v: Double?): String = v?.let { money.format(it) } ?: ""
    fun pct(c: Double?): String = c?.let { "${(it * 100).toInt()}%" } ?: ""

    /** Parses "45,000" or "45000 mi" into 45000. */
    fun parseMiles(s: String): Int? = s.filter { it.isDigit() }.takeIf { it.isNotEmpty() && it.length <= 7 }?.toInt()
    fun parseMoney(s: String): Double? = s.filter { it.isDigit() || it == '.' }.toDoubleOrNull()

    fun due(d: DueInfo): String = when (d.status) {
        DueStatus.UNKNOWN -> "Log the last one to start tracking"
        else -> {
            val parts = mutableListOf<String>()
            d.milesLeft?.let { parts += if (it <= 0) "${num(-it)} mi overdue" else "${num(it)} mi left" }
            d.daysLeft?.let {
                parts += when {
                    it < 0 -> "${-it} days overdue"
                    it == 0L -> "due today"
                    it < 60 -> "$it days left"
                    else -> "due ${date(d.dueDateMillis)}"
                }
            }
            parts.joinToString(" · ")
        }
    }
}
