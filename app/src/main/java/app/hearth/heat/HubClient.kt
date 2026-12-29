package app.hearth.heat

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Talks to a Genius Hub over its local v3 API.
 *
 *   Base URL : http://<hub-ip>:<port>/v3
 *   Auth     : HTTP Basic, username = hub user,
 *              password = sha256_hex(user + pass)   (verified against the live hub)
 *
 * The write payloads below (iMode / fBoostSP / iBoostTimeRemaining / objTimer) are
 * reverse-engineered from the v3 docs + the live /zones read. They are centralised
 * here on purpose: verify them against ONE zone (e.g. Spare Room) before trusting
 * them house-wide, and tweak in one place if the hub wants a different shape.
 *
 * Genius iMode:  1 = Off/Frost   2 = Timer   4 = Footprint   16 = Override/Boost
 */
class HubClient(private val ctx: Context) {

    private val http = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val JSON = "application/json; charset=utf-8".toMediaType()

    private fun base() = "http://${Prefs.host(ctx)}:${Prefs.port(ctx)}/v3"

    private fun authHeader(): String {
        val user = Prefs.user(ctx)
        val hash = sha256Hex(user + Prefs.pass(ctx))
        val token = Base64.encodeToString("$user:$hash".toByteArray(), Base64.NO_WRAP)
        return "Basic $token"
    }

    private fun get(path: String): String {
        val req = Request.Builder().url(base() + path)
            .header("Authorization", authHeader()).get().build()
        http.newCall(req).execute().use { r ->
            val body = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw RuntimeException("HTTP ${r.code}")
            if (body.contains("bad credentials", true)) throw RuntimeException("bad credentials")
            return body
        }
    }

    private fun patch(path: String, json: JSONObject): Boolean {
        val req = Request.Builder().url(base() + path)
            .header("Authorization", authHeader())
            .patch(json.toString().toRequestBody(JSON)).build()
        http.newCall(req).execute().use { r -> return r.isSuccessful }
    }

    // ---------- reads ----------

    /** Raw /zones response, for the Setup "Test connection" screen. */
    suspend fun rawZones(): Result<String> = io { get("/zones") }

    /** Fetch + translate the hub into the clean status shape the WebView expects. */
    suspend fun status(): Result<String> = io {
        val clean = translate(get("/zones"))
        Prefs.setCache(ctx, clean)          // cached for the widget + tile
        clean
    }

    // ---------- writes ----------

    suspend fun setTarget(id: Int, temp: Double): Result<Boolean> = io {
        patch("/zone/$id", JSONObject()
            .put("iMode", 16)
            .put("fBoostSP", temp)
            .put("iBoostTimeRemaining", 3600))     // 1h override at temp
    }

    suspend fun setMode(id: Int, mode: Int): Result<Boolean> = io {
        patch("/zone/$id", JSONObject().put("iMode", mode))
    }

    suspend fun boost(id: Int, temp: Double, minutes: Int): Result<Boolean> = io {
        patch("/zone/$id", JSONObject()
            .put("iMode", 16)
            .put("fBoostSP", temp)
            .put("iBoostTimeRemaining", minutes * 60))
    }

    /** Switch zones (smart plugs) toggle via override on/off. */
    suspend fun setPlug(id: Int, on: Boolean): Result<Boolean> = io {
        patch("/zone/$id", JSONObject()
            .put("iMode", if (on) 16 else 1)
            .put("fBoostSP", if (on) 1 else 0)
            .put("iBoostTimeRemaining", if (on) 3600 else 0))
    }

    /** EXPERIMENTAL weekly programme write. sched = 7 arrays of {s,e,t} (minutes from midnight, day 0=Sun). */
    suspend fun setSchedule(id: Int, schedJson: String, frost: Double = 4.0): Result<Boolean> = io {
        val week = JSONArray(schedJson)
        val timer = JSONArray()
        for (d in 0 until week.length()) {
            val bands = week.getJSONArray(d)
            // baseline at midnight
            timer.put(JSONObject().put("iDay", d).put("iTm", 0).put("fSP", frost))
            for (b in 0 until bands.length()) {
                val band = bands.getJSONObject(b)
                timer.put(JSONObject().put("iDay", d).put("iTm", band.getInt("s") * 60).put("fSP", band.getDouble("t")))
                timer.put(JSONObject().put("iDay", d).put("iTm", band.getInt("e") * 60).put("fSP", frost))
            }
        }
        patch("/zone/$id", JSONObject().put("objTimer", timer))
    }

    // ---------- translation ----------

    private fun translate(raw: String): String {
        val zonesArr = findZones(JSONObject(raw))
        val outZones = JSONArray()
        val outPlugs = JSONArray()
        var outside: Double? = null

        for (i in 0 until zonesArr.length()) {
            val z = zonesArr.optJSONObject(i) ?: continue
            val id = z.optInt("iID", z.optInt("id", -1))
            if (id < 0) continue
            val type = z.optInt("iType", 0)
            val mode = z.optInt("iMode", z.optInt("mode", 2))
            val sp = z.optDouble("fSP", Double.NaN)
            val pv = z.optDouble("fPV", Double.NaN)
            val battery = minBattery(z)
            val name = z.optString("strName", "")

            // crude "has its own room sensor" heuristic — ControlSP zones do.
            val hasSensor = type == 3
            val heating = !sp.isNaN() && !pv.isNaN() && sp > pv + 0.3

            // iType 5/6-ish on/off switches surface as plugs; everything else is a heating zone.
            if (isSwitch(z)) {
                outPlugs.put(JSONObject().put("id", id).put("on", mode == 16 || sp >= 1.0))
            } else {
                val zo = JSONObject().put("id", id).put("mode", mode)
                if (battery != null) zo.put("battery", battery)
                if (hasSensor && !pv.isNaN()) zo.put("measured", pv) else zo.put("measured", JSONObject.NULL)
                if (!sp.isNaN()) zo.put("target", sp)
                zo.put("heating", heating)
                outZones.put(zo)
            }
            if (name.contains("outside", true) || name.contains("weather", true)) {
                if (!pv.isNaN()) outside = pv
            }
        }

        val out = JSONObject().put("zones", outZones).put("plugs", outPlugs)
        if (outside != null) out.put("outside", outside)
        return out.toString()
    }

    private fun isSwitch(z: JSONObject): Boolean {
        val name = z.optString("strName", "")
        // Genius plugs/switches; refine to your hub's iType for switches if needed.
        return z.optBoolean("bIsSwitch", false) ||
               name.contains("plug", true) || name.contains("switch", true) || name.contains("plants", true)
    }

    private fun minBattery(z: JSONObject): Int? {
        var min: Int? = null
        val nodes = z.optJSONArray("nodes") ?: z.optJSONArray("objNodes")
        if (nodes != null) {
            for (i in 0 until nodes.length()) {
                val n = nodes.optJSONObject(i) ?: continue
                val b = n.optInt("Battery", n.optInt("iBattery", -1))
                if (b in 0..100) min = if (min == null) b else minOf(min!!, b)
            }
        }
        val direct = z.optInt("iBattery", -1)
        if (direct in 0..100) min = if (min == null) direct else minOf(min!!, direct)
        return min
    }

    /** The zones list can sit at the root array, or under data / data.data. Find it tolerantly. */
    private fun findZones(root: JSONObject): JSONArray {
        root.optJSONArray("data")?.let { return it }
        root.optJSONObject("data")?.optJSONArray("data")?.let { return it }
        root.optJSONObject("data")?.optJSONArray("zones")?.let { return it }
        root.optJSONArray("zones")?.let { return it }
        // fall back: first array of objects that look like zones
        val keys = root.keys()
        while (keys.hasNext()) {
            val a = root.optJSONArray(keys.next()) ?: continue
            if (a.length() > 0 && a.optJSONObject(0)?.has("iID") == true) return a
        }
        return JSONArray()
    }

    private fun sha256Hex(s: String): String =
        MessageDigest.getInstance("SHA-256").digest(s.toByteArray())
            .joinToString("") { "%02x".format(it) }

    private suspend fun <T> io(block: () -> T): Result<T> = withContext(Dispatchers.IO) {
        try { Result.success(block()) } catch (e: Exception) { Result.failure(e) }
    }
}
