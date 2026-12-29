package app.hearth.heat

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Keystore-backed settings. The hub password is held in an
 * EncryptedSharedPreferences file (AES256, key sealed in the Android Keystore),
 * so it is never stored in plaintext and never exposed to the WebView/JS.
 */
object Prefs {
    private const val SECURE = "hearth_secure"
    private const val PLAIN = "hearth_prefs"

    private const val K_HOST = "hub_host"
    private const val K_PORT = "hub_port"
    private const val K_USER = "hub_user"
    private const val K_PASS = "hub_pass"

    const val K_DASHBOARD = "dashboard_mode"     // keep screen on, immersive
    const val K_BOOT = "launch_on_boot"
    const val K_KIOSK = "kiosk_mode"             // opt-in screen pinning
    const val K_SCHED_WRITE = "schedule_writes"  // experimental: write programmes to hub
    const val K_CACHE = "status_cache"           // last clean status JSON (for widget/tile)

    private fun secure(ctx: Context): SharedPreferences {
        val key = MasterKey.Builder(ctx)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            ctx, SECURE, key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    private fun plain(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences(PLAIN, Context.MODE_PRIVATE)

    // ---- hub credentials (secure) ----
    fun hasCredentials(ctx: Context): Boolean =
        secure(ctx).getString(K_HOST, null)?.isNotBlank() == true &&
        secure(ctx).getString(K_USER, null)?.isNotBlank() == true &&
        secure(ctx).getString(K_PASS, null)?.isNotBlank() == true

    fun saveCredentials(ctx: Context, host: String, port: Int, user: String, pass: String) {
        secure(ctx).edit()
            .putString(K_HOST, host.trim())
            .putInt(K_PORT, port)
            .putString(K_USER, user.trim())
            .putString(K_PASS, pass)
            .apply()
    }

    fun host(ctx: Context) = secure(ctx).getString(K_HOST, "") ?: ""
    fun port(ctx: Context) = secure(ctx).getInt(K_PORT, 1223)
    fun user(ctx: Context) = secure(ctx).getString(K_USER, "") ?: ""
    fun pass(ctx: Context) = secure(ctx).getString(K_PASS, "") ?: ""

    // ---- behaviour flags (plain is fine; not sensitive) ----
    fun flag(ctx: Context, key: String, def: Boolean = false) = plain(ctx).getBoolean(key, def)
    fun setFlag(ctx: Context, key: String, value: Boolean) =
        plain(ctx).edit().putBoolean(key, value).apply()

    fun cache(ctx: Context): String? = plain(ctx).getString(K_CACHE, null)
    fun setCache(ctx: Context, json: String) = plain(ctx).edit().putString(K_CACHE, json).apply()
}
