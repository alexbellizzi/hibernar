package br.com.hibernar.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import br.com.hibernar.app.data.ConfigRepo
import br.com.hibernar.app.system.HibernationManager

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AlarmScheduler.ACTION_FIRE) return

        val pm = context.getSystemService(PowerManager::class.java)
        val wl = pm?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "hibernar:alarme"
        )
        wl?.acquire(60_000L)

        try {
            // Sair da hibernação antes de tocar: o celular acorda já conectado.
            if (ConfigRepo.get(context).hibernating) {
                HibernationManager.exit(context)
            }

            context.startActivity(
                Intent(context, AlarmActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            )

            // Reagenda para o dia seguinte.
            AlarmScheduler.schedule(context)
        } finally {
            if (wl?.isHeld == true) wl.release()
        }
    }
}
