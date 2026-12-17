package com.deezi.revdex.core

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/**
 * Built-in service types with common intervals. These are general guidelines, not the
 * maker's schedule: every reminder's interval can be changed in the app.
 */
enum class ServiceType(val label: String, val miles: Int?, val months: Int?, val remind: Boolean = true) {
    OIL_CHANGE("Oil & filter change", 5000, 6),
    TIRE_ROTATION("Tire rotation", 6000, 6),
    ENGINE_AIR_FILTER("Engine air filter", 15000, 12),
    CABIN_AIR_FILTER("Cabin air filter", 15000, 12),
    BRAKE_INSPECTION("Brake inspection", 12000, 12),
    BRAKE_PADS("Brake pads / rotors", null, null, remind = false),
    BRAKE_FLUID("Brake fluid flush", null, 24),
    COOLANT("Coolant flush", 60000, 60),
    TRANSMISSION_FLUID("Transmission fluid", 60000, 48),
    SPARK_PLUGS("Spark plugs", 60000, 60),
    BATTERY("Battery test", null, 12),
    WIPER_BLADES("Wiper blades", null, 12),
    ALIGNMENT("Wheel alignment", null, 24),
    NEW_TIRES("New tires", null, null, remind = false),
    INSPECTION("Inspection / registration", null, 12),
    INSURANCE("Insurance renewal", null, 6),
    REPAIR("Repair", null, null, remind = false),
    CAR_WASH("Wash / detail", null, null, remind = false),
    OTHER("Other", null, null, remind = false);

    companion object {
        fun of(code: String?): ServiceType = entries.firstOrNull { it.name == code } ?: OTHER
        val REMINDABLE get() = entries.filter { it.remind }
    }
}

enum class DueStatus { OK, SOON, OVERDUE, UNKNOWN }

data class DueInfo(
    val status: DueStatus,
    val dueMiles: Int?,
    val dueDateMillis: Long?,
    val milesLeft: Int?,
    val daysLeft: Long?,
)

data class Reading(val dateMillis: Long, val miles: Int)

object Mileage {
    private const val DAY = 86_400_000.0

    /** Average miles per day from the readings, or null until there are 7+ days between the first and last. */
    fun milesPerDay(readings: List<Reading>): Double? {
        val sorted = readings.sortedBy { it.dateMillis }
        if (sorted.size < 2) return null
        val first = sorted.first()
        val last = sorted.last()
        val days = (last.dateMillis - first.dateMillis) / DAY
        if (days < 7 || last.miles <= first.miles) return null
        return (last.miles - first.miles) / days
    }

    /** Last known odometer reading. */
    fun latest(readings: List<Reading>): Reading? = readings.maxWithOrNull(compareBy({ it.miles }, { it.dateMillis }))

    /** Today's odometer, estimated forward from the last reading at the average pace. */
    fun estimate(readings: List<Reading>, nowMillis: Long): Int? {
        val last = latest(readings) ?: return null
        val pace = milesPerDay(readings) ?: return last.miles
        val days = ((nowMillis - last.dateMillis) / DAY).coerceAtLeast(0.0)
        return last.miles + (pace * days).roundToInt()
    }
}

object Due {
    private val zone: ZoneId = ZoneId.systemDefault()

    fun addMonths(millis: Long, months: Int): Long =
        Instant.ofEpochMilli(millis).atZone(zone).plusMonths(months.toLong()).toInstant().toEpochMilli()

    /**
     * When a service is next due, by miles and/or months, whichever comes first.
     * @param currentMiles today's odometer (estimated is fine)
     */
    fun compute(
        intervalMiles: Int?,
        intervalMonths: Int?,
        lastDoneMiles: Int?,
        lastDoneMillis: Long?,
        currentMiles: Int?,
        nowMillis: Long,
        soonMiles: Int = 500,
        soonDays: Long = 14,
    ): DueInfo {
        val dueMiles = if (intervalMiles != null && lastDoneMiles != null) lastDoneMiles + intervalMiles else null
        val dueDate = if (intervalMonths != null && lastDoneMillis != null) addMonths(lastDoneMillis, intervalMonths) else null
        if (dueMiles == null && dueDate == null) return DueInfo(DueStatus.UNKNOWN, null, null, null, null)
        val milesLeft = if (dueMiles != null && currentMiles != null) dueMiles - currentMiles else null
        val daysLeft = dueDate?.let {
            ChronoUnit.DAYS.between(Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate(),
                Instant.ofEpochMilli(it).atZone(zone).toLocalDate())
        }
        val status = when {
            (milesLeft != null && milesLeft <= 0) || (daysLeft != null && daysLeft <= 0) -> DueStatus.OVERDUE
            (milesLeft != null && milesLeft <= soonMiles) || (daysLeft != null && daysLeft <= soonDays) -> DueStatus.SOON
            else -> DueStatus.OK
        }
        return DueInfo(status, dueMiles, dueDate, milesLeft, daysLeft)
    }

    /** 0-100: starts at 100, minus 15 per overdue item, 5 per item due soon, 10 per open recall. */
    fun healthScore(statuses: List<DueStatus>, openRecalls: Int = 0): Int {
        val overdue = statuses.count { it == DueStatus.OVERDUE }
        val soon = statuses.count { it == DueStatus.SOON }
        return (100 - overdue * 15 - soon * 5 - openRecalls * 10).coerceIn(0, 100)
    }
}
