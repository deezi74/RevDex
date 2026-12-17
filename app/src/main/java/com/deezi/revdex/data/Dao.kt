package com.deezi.revdex.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class GarageWithCount(val id: Long, val name: String, val kind: String, val count: Int)

@Dao
interface RevDao {
    // Garages
    @Query("SELECT g.id, g.name, g.kind, (SELECT COUNT(*) FROM vehicles v WHERE v.garageId = g.id) AS count FROM garages g ORDER BY g.createdAt")
    fun garages(): Flow<List<GarageWithCount>>
    @Query("SELECT * FROM garages ORDER BY createdAt") suspend fun garageList(): List<Garage>
    @Query("SELECT * FROM garages WHERE id = :id") fun garage(id: Long): Flow<Garage?>
    @Insert suspend fun insert(g: Garage): Long
    @Update suspend fun update(g: Garage)
    @Delete suspend fun delete(g: Garage)

    // Vehicles
    @Query("SELECT * FROM vehicles WHERE garageId = :garageId ORDER BY createdAt DESC") fun vehicles(garageId: Long): Flow<List<Vehicle>>
    @Query("SELECT * FROM vehicles ORDER BY createdAt DESC") fun allVehicles(): Flow<List<Vehicle>>
    @Query("SELECT v.* FROM vehicles v JOIN garages g ON g.id = v.garageId WHERE g.kind = 'OWNED'") suspend fun ownedVehicles(): List<Vehicle>
    @Query("SELECT * FROM vehicles WHERE id = :id") fun vehicle(id: Long): Flow<Vehicle?>
    @Query("SELECT * FROM vehicles WHERE id = :id") suspend fun vehicleNow(id: Long): Vehicle?
    @Insert suspend fun insert(v: Vehicle): Long
    @Update suspend fun update(v: Vehicle)
    @Delete suspend fun delete(v: Vehicle)

    // Mileage
    @Query("SELECT * FROM mileage WHERE vehicleId = :vehicleId ORDER BY date DESC") fun mileage(vehicleId: Long): Flow<List<MileageEntry>>
    @Query("SELECT * FROM mileage WHERE vehicleId = :vehicleId") suspend fun mileageNow(vehicleId: Long): List<MileageEntry>
    @Insert suspend fun insert(m: MileageEntry): Long
    @Delete suspend fun delete(m: MileageEntry)

    // Services
    @Query("SELECT * FROM services WHERE vehicleId = :vehicleId ORDER BY date DESC") fun services(vehicleId: Long): Flow<List<ServiceRecord>>
    @Query("SELECT * FROM services WHERE vehicleId = :vehicleId ORDER BY date DESC") suspend fun servicesNow(vehicleId: Long): List<ServiceRecord>
    @Query("SELECT * FROM services WHERE id = :id") suspend fun service(id: Long): ServiceRecord?
    @Insert suspend fun insert(s: ServiceRecord): Long
    @Update suspend fun update(s: ServiceRecord)
    @Delete suspend fun delete(s: ServiceRecord)

    // Reminders
    @Query("SELECT * FROM reminders WHERE vehicleId = :vehicleId ORDER BY title") fun reminders(vehicleId: Long): Flow<List<Reminder>>
    @Query("SELECT * FROM reminders WHERE vehicleId = :vehicleId") suspend fun remindersNow(vehicleId: Long): List<Reminder>
    @Query("SELECT * FROM reminders WHERE enabled = 1") suspend fun enabledReminders(): List<Reminder>
    @Query("SELECT * FROM reminders") fun allReminders(): Flow<List<Reminder>>
    @Query("SELECT * FROM reminders WHERE id = :id") suspend fun reminder(id: Long): Reminder?
    @Insert suspend fun insert(r: Reminder): Long
    @Update suspend fun update(r: Reminder)
    @Delete suspend fun delete(r: Reminder)

    // Scan log
    @Insert suspend fun insert(s: ScanLog): Long
    @Query("SELECT COUNT(*) FROM scans") fun scanCount(): Flow<Int>
    @Query("SELECT * FROM scans ORDER BY date DESC LIMIT 50") fun recentScans(): Flow<List<ScanLog>>
}
