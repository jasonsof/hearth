package app.hearth.heat

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import org.json.JSONObject

/** Home-screen widget: a few rooms with their current target. Reads the cached status. */
class HeatWidgetProvider : AppWidgetProvider() {

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        if (intent.action == ACTION_REFRESH) {
            val mgr = AppWidgetManager.getInstance(ctx)
            onUpdate(ctx, mgr, mgr.getAppWidgetIds(ComponentName(ctx, HeatWidgetProvider::class.java)))
        }
    }

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val views = RemoteViews(ctx.packageName, R.layout.widget_heat)
        val lines = buildLines(ctx)
        views.setTextViewText(R.id.w_row1, lines.getOrElse(0) { "" })
        views.setTextViewText(R.id.w_row2, lines.getOrElse(1) { "" })
        views.setTextViewText(R.id.w_row3, lines.getOrElse(2) { "" })
        views.setTextViewText(R.id.w_row4, lines.getOrElse(3) { "" })

        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        views.setOnClickPendingIntent(R.id.w_root, open)

        ids.forEach { mgr.updateAppWidget(it, views) }
    }

    private fun buildLines(ctx: Context): List<String> {
        val cache = Prefs.cache(ctx) ?: return listOf("Open Hearth to connect")
        return try {
            val map = HashMap<Int, JSONObject>()
            val zones = JSONObject(cache).optJSONArray("zones") ?: return listOf("No data yet")
            for (i in 0 until zones.length()) {
                val z = zones.getJSONObject(i); map[z.getInt("id")] = z
            }
            NAMES.entries.take(4).map { (id, name) ->
                val z = map[id]
                if (z == null) "$name  —"
                else {
                    val t = if (z.has("target")) "${z.optDouble("target")}°" else "off"
                    val fire = if (z.optBoolean("heating")) "  🔥" else ""
                    "$name   $t$fire"
                }
            }
        } catch (e: Exception) { listOf("—") }
    }

    companion object {
        const val ACTION_REFRESH = "app.hearth.heat.WIDGET_REFRESH"
        val NAMES = linkedMapOf(3 to "Lounge", 4 to "Kitchen & Hall", 2 to "Main Bedroom", 8 to "Spare Room")
    }
}
