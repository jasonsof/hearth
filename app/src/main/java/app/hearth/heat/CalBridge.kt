package app.hearth.heat

import android.Manifest
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject

/**
 * Exposed to the page as `window.Cal`. Reads the device's calendar store
 * (CalendarContract) — whatever is synced onto the tablet: the shared Family
 * iCloud calendar via DAVx5, plus the Google account's calendars. Read-only.
 *
 * `week(startMillis)` returns the events in [start, start+7 days) as clean JSON.
 * Recurring events are expanded for us by the Instances table.
 */
class CalBridge(private val act: MainActivity, private val web: WebView) {

    @JavascriptInterface
    fun ping(): String = "cal"

    @JavascriptInterface
    fun requestPermission() = act.requestCalendarPermission()

    @JavascriptInterface
    fun week(startMillis: String): String {
        if (ContextCompat.checkSelfPermission(act, Manifest.permission.READ_CALENDAR)
            != PackageManager.PERMISSION_GRANTED) {
            return JSONObject().put("error", "permission").toString()
        }
        val start = startMillis.toLongOrNull() ?: return JSONObject().put("error", "bad-range").toString()
        val end = start + 7L * 24 * 3600 * 1000

        val proj = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.ORGANIZER,
            CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
            CalendarContract.Instances.CALENDAR_COLOR
        )

        val events = JSONArray()
        try {
            CalendarContract.Instances.query(act.contentResolver, proj, start, end)?.use { c ->
                while (c.moveToNext()) {
                    val title = c.getString(3) ?: continue
                    val allDay = c.getInt(4) == 1
                    val organizer = c.getString(6)?.takeIf { it.isNotBlank() }
                    val calName = c.getString(7) ?: ""
                    val color = c.getInt(8)
                    events.put(JSONObject()
                        .put("id", c.getLong(0))
                        .put("start", c.getLong(1))
                        .put("end", c.getLong(2))
                        .put("title", title)
                        .put("allDay", allDay)
                        .put("location", c.getString(5) ?: "")
                        .put("calendar", calName)
                        .put("owner", organizer ?: calName)          // colour key: who created it
                        .put("color", String.format("#%06X", 0xFFFFFF and color)))
                }
            }
        } catch (e: Exception) {
            return JSONObject().put("error", e.message ?: "read").toString()
        }
        return JSONObject().put("events", events).toString()
    }
}
