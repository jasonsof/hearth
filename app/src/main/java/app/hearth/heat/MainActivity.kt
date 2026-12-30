package app.hearth.heat

import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.webkit.WebView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class MainActivity : AppCompatActivity() {

    private lateinit var web: WebView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // First run → native setup for the hub credentials.
        if (!Prefs.hasCredentials(this)) {
            startActivity(Intent(this, SetupActivity::class.java))
            finish()
            return
        }

        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            setBackgroundColor(0xFF0A0D14.toInt())
            addJavascriptInterface(HubBridge(this@MainActivity, this), "Hub")
            addJavascriptInterface(CalBridge(this@MainActivity, this), "Cal")
            // long-press anywhere opens the app's own Settings (the escape hatch).
            setOnLongClickListener {
                startActivity(Intent(this@MainActivity, SettingsActivity::class.java)); true
            }
            loadUrl("file:///android_asset/index.html")
        }
        setContentView(web)

        // Back goes back in history, otherwise stays put (use Home/Recents to leave).
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { if (web.canGoBack()) web.goBack() }
        })

        ensurePermissions()
    }

    fun requestCalendarPermission() =
        requestPermissions(arrayOf(android.Manifest.permission.READ_CALENDAR), 2)

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (::web.isInitialized) web.evaluateJavascript("window.Cal_onPerm&&Cal_onPerm()", null)
    }

    override fun onResume() {
        super.onResume()
        applyChrome()
    }

    private fun applyChrome() {
        // Immersive, edge-to-edge, no system bars.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_FULLSCREEN)

        // Dashboard mode: keep the screen awake while mounted.
        if (Prefs.flag(this, Prefs.K_DASHBOARD))
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // Kiosk (opt-in screen pinning). Standard unpin gesture still exits.
        try {
            if (Prefs.flag(this, Prefs.K_KIOSK)) startLockTask() else stopLockTask()
        } catch (_: Exception) { }
    }

    private fun ensurePermissions() {
        val want = ArrayList<String>()
        if (checkSelfPermission(android.Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED)
            want.add(android.Manifest.permission.READ_CALENDAR)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            want.add(android.Manifest.permission.POST_NOTIFICATIONS)
        if (want.isNotEmpty()) requestPermissions(want.toTypedArray(), 1)
    }
}
