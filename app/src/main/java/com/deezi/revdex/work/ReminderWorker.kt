package com.deezi.revdex.work

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.deezi.revdex.MainActivity
import com.deezi.revdex.R
import com.deezi.revdex.RevDexApp
import com.deezi.revdex.core.DueStatus
import java.util.concurrent.TimeUnit
import com.deezi.revdex.data.title
import com.deezi.revdex.data.subtitle

/**
 * Runs about once a day. For each car you own, checks every reminder by date and by
 * estimated mileage, and posts a notification when something is due soon or overdue.
 * The same reminder is repeated at most every 3 days until you log the service.
 */
class ReminderWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as RevDexApp
        val dao = app.repo.dao
        val now = System.currentTimeMillis()
        val canNotify = android.os.Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        for (v in dao.ownedVehicles()) {
            val reminders = dao.remindersNow(v.id)
            val status = app.repo.status(v, dao.mileageNow(v.id), dao.servicesNow(v.id), reminders, now)
            for ((r, due) in status.reminders) {
                if (due.status != DueStatus.SOON && due.status != DueStatus.OVERDUE) continue
                if (r.lastNotifiedAt != null && now - r.lastNotifiedAt < TimeUnit.DAYS.toMillis(3)) continue
                if (canNotify) notify(v.id, v.title, r.id, r.title, due.status == DueStatus.OVERDUE, describe(due))
                dao.update(r.copy(lastNotifiedAt = now))
            }
        }
        return Result.success()
    }

    private fun describe(d: com.deezi.revdex.core.DueInfo): String {
        val parts = mutableListOf<String>()
        d.milesLeft?.let { parts += if (it <= 0) "${-it} mi past due" else "in about $it mi" }
        d.daysLeft?.let { parts += if (it <= 0) "${-it} days past due" else "in $it days" }
        return parts.joinToString(" or ")
    }

    private fun notify(vehicleId: Long, car: String, reminderId: Long, what: String, overdue: Boolean, detail: String) {
        val intent = Intent(applicationContext, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_VEHICLE, vehicleId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(applicationContext, vehicleId.toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (overdue) "$what overdue · $car" else "$what due soon · $car")
            .setContentText(detail.ifBlank { "Open RevDex to log it" })
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(applicationContext).notify(reminderId.toInt(), n)
        } catch (_: SecurityException) { }
    }

    companion object {
        const val CHANNEL = "maintenance"
        private const val NAME = "reminder-check"

        fun schedule(context: Context) {
            val req = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, req)
        }

        fun runNow(context: Context) {
            WorkManager.getInstance(context).enqueue(OneTimeWorkRequestBuilder<ReminderWorker>().build())
        }
    }
}
