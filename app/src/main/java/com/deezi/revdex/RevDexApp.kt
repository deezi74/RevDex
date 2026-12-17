package com.deezi.revdex

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.deezi.revdex.data.AppDatabase
import com.deezi.revdex.data.Repo
import com.deezi.revdex.work.ReminderWorker

class RevDexApp : Application() {
    lateinit var repo: Repo
        private set
    lateinit var settings: Settings
        private set

    override fun onCreate() {
        super.onCreate()
        repo = Repo(this, AppDatabase.build(this).dao())
        settings = Settings(this)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(ReminderWorker.CHANNEL, "Maintenance reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Oil changes, tire rotations and other service that's due"
            }
        )
        ReminderWorker.schedule(this)
    }
}
