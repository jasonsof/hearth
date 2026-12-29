package app.hearth.heat

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import org.json.JSONObject

/** Periodic check: refresh status, update the widget, warn on low battery / frost risk. */
class MonitorWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        if (!Prefs.hasCredentials(applicationContext)) return Result.success()
        val json = HubClient(applicationContext).status().getOrNull() ?: return Result.retry()

        // nudge the home-screen widget
        applicationContext.sendBroadcast(
            Intent(HeatWidgetProvider.ACTION_REFRESH).setPackage(applicationContext.packageName))

        try {
            val zones = JSONObject(json).optJSONArray("zones") ?: return Result.success()
            val lowBatt = ArrayList<Int>()
            var frost = false
            for (i in 0 until zones.length()) {
                val z = zones.getJSONObject(i)
                val b = z.optInt("battery", 100)
                if (b in 1..20) lowBatt.add(b)
                if (!z.isNull("measured") && z.optDouble("measured", 99.0) < 5.0) frost = true
            }
            when {
                frost -> notify(2, "Frost risk", "A room has dropped below 5°C.")
                lowBatt.isNotEmpty() -> notify(1, "Valve battery low",
                    "${lowBatt.size} radiator valve(s) under 20%.")
            }
        } catch (_: Exception) { }
        return Result.success()
    }

    private fun notify(id: Int, title: String, text: String) {
        val nm = NotificationManagerCompat.from(applicationContext)
        if (!nm.areNotificationsEnabled()) return
        val open = PendingIntent.getActivity(
            applicationContext, 0, Intent(applicationContext, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(applicationContext, App.CHANNEL)
            .setSmallIcon(R.drawable.ic_flame)
            .setContentTitle(title).setContentText(text)
            .setContentIntent(open).setAutoCancel(true).build()
        try { nm.notify(id, n) } catch (_: SecurityException) { }
    }
}
