package app.hearth.heat

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Exposed to the page as `window.Hub`. The UI calls these; native does the hub I/O
 * off the main thread and pushes results back into the page via window.Hearth.*.
 * No credentials ever cross into JS.
 */
class HubBridge(
    private val ctx: Context,
    private val web: WebView
) {
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val hub = HubClient(ctx)

    @JavascriptInterface
    fun ping(): String = "hearth"

    @JavascriptInterface
    fun refresh() = scope.launch {
        hub.status()
            .onSuccess { pushStatus(it) }
            .onFailure { result(false, it.message ?: "Hub unreachable") }
    }

    @JavascriptInterface
    fun setZone(id: Int, temp: Double) = scope.launch {
        hub.setTarget(id, temp).reportThen(id)
    }

    @JavascriptInterface
    fun setMode(id: Int, mode: Int) = scope.launch {
        hub.setMode(id, mode).reportThen(id)
    }

    @JavascriptInterface
    fun boost(id: Int, temp: Double, minutes: Int) = scope.launch {
        hub.boost(id, temp, minutes).reportThen(id)
    }

    @JavascriptInterface
    fun setPlug(id: Int, on: Boolean) = scope.launch {
        hub.setPlug(id, on).reportThen(id)
    }

    @JavascriptInterface
    fun setSchedule(id: Int, schedJson: String) = scope.launch {
        if (!Prefs.flag(ctx, Prefs.K_SCHED_WRITE)) {
            result(true, "Saved to twin (schedule writes off)")
            return@launch
        }
        hub.setSchedule(id, schedJson).reportThen(id)
    }

    @JavascriptInterface
    fun haptic() = tick()

    // ---- helpers ----

    private suspend fun Result<Boolean>.reportThen(id: Int) {
        this.onSuccess { ok ->
            if (ok) { result(true, "Updated"); hub.status().onSuccess { pushStatus(it) } }
            else result(false, "Hub refused")
        }.onFailure { result(false, it.message ?: "Hub error") }
    }

    private fun pushStatus(json: String) =
        web.post { web.evaluateJavascript("window.Hearth&&Hearth.onStatus($json)", null) }

    private fun result(ok: Boolean, msg: String) = web.post {
        val safe = org.json.JSONObject.quote(msg)
        web.evaluateJavascript("window.Hearth&&Hearth.onResult($ok,$safe)", null)
    }

    private fun tick() {
        try {
            val v = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                v.vibrate(VibrationEffect.createOneShot(12, 60))
        } catch (_: Exception) { }
    }
}
