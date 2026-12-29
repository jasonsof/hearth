package app.hearth.heat

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class SetupActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_setup)

        val host = findViewById<EditText>(R.id.host)
        val port = findViewById<EditText>(R.id.port)
        val user = findViewById<EditText>(R.id.user)
        val pass = findViewById<EditText>(R.id.pass)
        val status = findViewById<TextView>(R.id.status)

        // Prefill if editing existing credentials.
        if (Prefs.hasCredentials(this)) {
            host.setText(Prefs.host(this)); port.setText(Prefs.port(this).toString())
            user.setText(Prefs.user(this)); pass.setText(Prefs.pass(this))
        } else {
            host.setText("192.168.0.197"); port.setText("1223")
        }

        fun stash() = Prefs.saveCredentials(
            this,
            host.text.toString(), port.text.toString().toIntOrNull() ?: 1223,
            user.text.toString(), pass.text.toString()
        )

        findViewById<Button>(R.id.test).setOnClickListener {
            stash()
            status.text = "Testing…"
            lifecycleScope.launch {
                HubClient(this@SetupActivity).rawZones()
                    .onSuccess { status.text = "✓ Connected. " + it.take(120) + "…" }
                    .onFailure { status.text = "✗ " + (it.message ?: "Failed") }
            }
        }

        findViewById<Button>(R.id.save).setOnClickListener {
            if (user.text.isBlank() || pass.text.isBlank() || host.text.isBlank()) {
                Toast.makeText(this, "Fill in host, username and password", Toast.LENGTH_SHORT).show()
            } else {
                stash()
                startActivity(Intent(this, MainActivity::class.java))
                finish()
            }
        }
    }
}
