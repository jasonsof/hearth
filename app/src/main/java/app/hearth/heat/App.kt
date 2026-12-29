package app.hearth.heat

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

class App : Application() {

    override fun onCreate() {
        super.onCreate()
        createChannel()
        scheduleMonitor()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL, "Heating alerts", NotificationManager.IMPORTANCE_DEFAULT)
            ch.description = "Frost risk and low valve battery"
            (getSystemService(NotificationManager::class.java)).createNotificationChannel(ch)
        }
    }

    private fun scheduleMonitor() {
        val work = PeriodicWorkRequestBuilder<MonitorWorker>(30, TimeUnit.MINUTES).build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "hearth-monitor", ExistingPeriodicWorkPolicy.KEEP, work)
    }

    companion object { const val CHANNEL = "heating" }
}
