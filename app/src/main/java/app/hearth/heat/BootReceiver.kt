package app.hearth.heat

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Launch the dashboard on boot — only if the user turned it on in Settings. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_LOCKED_BOOT_COMPLETED) {
            if (Prefs.flag(ctx, Prefs.K_BOOT) && Prefs.hasCredentials(ctx)) {
                ctx.startActivity(Intent(ctx, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }
}
