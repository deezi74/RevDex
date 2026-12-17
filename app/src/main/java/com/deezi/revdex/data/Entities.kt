package com.deezi.revdex.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** A collection of cars. kind: OWNED (your cars), WISHLIST (dream cars) or SPOTTED (cars you scanned out in the world). */
@Entity(tableName = "garages")
data class Garage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: String = KIND_OWNED,
    val createdAt: Long = System.currentTimeMillis(),
) {
    companion object {
        const val KIND_OWNED = "OWNED"
        const val KIND_WISHLIST = "WISHLIST"
        const val KIND_SPOTTED = "SPOTTED"
    }
}

@Entity(
    tableName = "vehicles",
    foreignKeys = [ForeignKey(entity = Garage::class, parentColumns = ["id"], childColumns = ["garageId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("garageId")],
)
data class Vehicle(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val garageId: Long,
    val nickname: String? = null,
    val year: Int? = null,
    val make: String? = null,
    val model: String? = null,
    val trim: String? = null,
    val vin: String? = null,
    val plate: String? = null,
    val color: String? = null,
    val bodyClass: String? = null,
    val engine: String? = null,
    val fuel: String? = null,
    val drive: String? = null,
    val transmission: String? = null,
    val purchaseDate: Long? = null,
    val purchaseMiles: Int? = null,
    val photoPath: String? = null,
    val notes: String? = null,
    /** How it was identified: SCAN_BADGE, SCAN_AI, VIN, MANUAL. */
    val source: String = "MANUAL",
    /** 0..1 for scans, null when entered or decoded from a VIN. */
    val confidence: Double? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

/** Name to show: the nickname, else "year make model". */
val Vehicle.title: String get() = nickname?.takeIf { it.isNotBlank() } ?: listOfNotNull(year?.toString(), make, model).joinToString(" ").ifBlank { "Unknown vehicle" }

val Vehicle.subtitle: String get() = listOfNotNull(
    if (!nickname.isNullOrBlank()) listOfNotNull(year?.toString(), make, model).joinToString(" ") else null,
    trim,
).filter { it.isNotBlank() }.joinToString(" · ")

@Entity(
    tableName = "mileage",
    foreignKeys = [ForeignKey(entity = Vehicle::class, parentColumns = ["id"], childColumns = ["vehicleId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("vehicleId")],
)
data class MileageEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val vehicleId: Long,
    val date: Long,
    val miles: Int,
    val note: String? = null,
)

@Entity(
    tableName = "services",
    foreignKeys = [ForeignKey(entity = Vehicle::class, parentColumns = ["id"], childColumns = ["vehicleId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("vehicleId")],
)
data class ServiceRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val vehicleId: Long,
    /** A core ServiceType name. */
    val type: String,
    val title: String? = null,
    val date: Long,
    val miles: Int? = null,
    val cost: Double? = null,
    val shop: String? = null,
    val notes: String? = null,
)

@Entity(
    tableName = "reminders",
    foreignKeys = [ForeignKey(entity = Vehicle::class, parentColumns = ["id"], childColumns = ["vehicleId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("vehicleId")],
)
data class Reminder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val vehicleId: Long,
    val type: String,
    val title: String,
    val intervalMiles: Int? = null,
    val intervalMonths: Int? = null,
    val lastDoneMiles: Int? = null,
    val lastDoneDate: Long? = null,
    val enabled: Boolean = true,
    val lastNotifiedAt: Long? = null,
)

/** Every successful scan, kept as a log even when the car isn't saved. */
@Entity(tableName = "scans")
data class ScanLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: Long = System.currentTimeMillis(),
    val label: String,
    val method: String,
    val confidence: Double? = null,
)
