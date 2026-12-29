package app.hearth.heat

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat

class SettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        bindSwitch(R.id.sw_dashboard, Prefs.K_DASHBOARD)
        bindSwitch(R.id.sw_boot, Prefs.K_BOOT)
        bindSwitch(R.id.sw_kiosk, Prefs.K_KIOSK)
        bindSwitch(R.id.sw_sched, Prefs.K_SCHED_WRITE)

        findViewById<Button>(R.id.edit_hub).setOnClickListener {
            startActivity(Intent(this, SetupActivity::class.java))
        }
        findViewById<Button>(R.id.back_dash).setOnClickListener {
            startActivity(Intent(this, MainActivity::class.java)); finish()
        }
        findViewById<Button>(R.id.exit).setOnClickListener {
            // Leave to the OS launcher — full escape hatch.
            try { stopLockTask() } catch (_: Exception) {}
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(home)
            finishAffinity()
        }
    }

    private fun bindSwitch(id: Int, key: String) {
        val sw = findViewById<SwitchCompat>(id)
        sw.isChecked = Prefs.flag(this, key)
        sw.setOnCheckedChangeListener { _, v -> Prefs.setFlag(this, key, v) }
    }
}
