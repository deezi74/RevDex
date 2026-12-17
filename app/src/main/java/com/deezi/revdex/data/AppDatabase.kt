package com.deezi.revdex.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [Garage::class, Vehicle::class, MileageEntry::class, ServiceRecord::class, Reminder::class, ScanLog::class],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): RevDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "revdex.db")
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        val now = System.currentTimeMillis()
                        db.execSQL("INSERT INTO garages (name, kind, createdAt) VALUES ('My Garage', 'OWNED', $now)")
                        db.execSQL("INSERT INTO garages (name, kind, createdAt) VALUES ('Spotted', 'SPOTTED', ${now + 1})")
                        db.execSQL("INSERT INTO garages (name, kind, createdAt) VALUES ('Dream Garage', 'WISHLIST', ${now + 2})")
                    }
                })
                .build()
    }
}
