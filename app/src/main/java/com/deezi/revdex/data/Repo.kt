package com.deezi.revdex.data

import android.content.Context
import com.deezi.revdex.core.Due
import com.deezi.revdex.core.DueInfo
import com.deezi.revdex.core.Mileage
import com.deezi.revdex.core.Reading
import com.deezi.revdex.core.ServiceType
import java.io.File

/** Everything the screens need to know about one car's upkeep. */
data class VehicleStatus(
    val currentMiles: Int?,
    val estimated: Boolean,
    val milesPerDay: Double?,
    val reminders: List<Pair<Reminder, DueInfo>>,
    val health: Int,
)

class Repo(private val context: Context, val dao: RevDao) {

    fun readings(mileage: List<MileageEntry>, services: List<ServiceRecord>, vehicle: Vehicle?): List<Reading> =
        mileage.map { Reading(it.date, it.miles) } +
            services.mapNotNull { s -> s.miles?.let { Reading(s.date, it) } } +
            listOfNotNull(vehicle?.purchaseMiles?.let { m -> vehicle.purchaseDate?.let { Reading(it, m) } })

    fun status(vehicle: Vehicle?, mileage: List<MileageEntry>, services: List<ServiceRecord>, reminders: List<Reminder>, now: Long = System.currentTimeMillis()): VehicleStatus {
        val readings = readings(mileage, services, vehicle)
        val last = Mileage.latest(readings)?.miles
        val est = Mileage.estimate(readings, now)
        val due = reminders.filter { it.enabled }.map { r ->
            r to Due.compute(r.intervalMiles, r.intervalMonths, r.lastDoneMiles, r.lastDoneDate, est, now)
        }
        return VehicleStatus(
            currentMiles = est,
            estimated = est != null && last != null && est != last,
            milesPerDay = Mileage.milesPerDay(readings),
            reminders = due,
            health = Due.healthScore(due.map { it.second.status }),
        )
    }

    /** Adds the standard reminder set to a car you own. */
    suspend fun addDefaultReminders(vehicleId: Long) {
        val existing = dao.remindersNow(vehicleId).map { it.type }.toSet()
        ServiceType.REMINDABLE.filter { it.name !in existing }.forEach {
            dao.insert(Reminder(vehicleId = vehicleId, type = it.name, title = it.label, intervalMiles = it.miles, intervalMonths = it.months))
        }
    }

    /** Saving a service also logs the mileage and resets that service's reminder. */
    suspend fun saveService(record: ServiceRecord) {
        if (record.id == 0L) dao.insert(record) else dao.update(record)
        val r = dao.remindersNow(record.vehicleId).firstOrNull { it.type == record.type } ?: return
        val newer = r.lastDoneDate == null || record.date >= r.lastDoneDate
        if (newer) dao.update(r.copy(lastDoneDate = record.date, lastDoneMiles = record.miles ?: r.lastDoneMiles, lastNotifiedAt = null))
    }

    suspend fun deleteVehicle(v: Vehicle) {
        v.photoPath?.let { File(it).delete() }
        dao.delete(v)
    }

    fun photoDir(): File = File(context.filesDir, "photos").apply { mkdirs() }
}
