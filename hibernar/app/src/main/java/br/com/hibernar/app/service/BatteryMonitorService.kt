package br.com.hibernar.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import br.com.hibernar.app.MainActivity
import br.com.hibernar.app.R
import br.com.hibernar.app.alarm.AlarmScheduler
import br.com.hibernar.app.data.BatteryLog
import br.com.hibernar.app.data.ConfigRepo
import br.com.hibernar.app.system.HibernationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class BatteryMonitorService : Service() {

    companion object {
        private const val CHANNEL = "hibernar_monitor"
        private const val NOTIF_ID = 42

        fun start(context: Context) {
            val i = Intent(context, BatteryMonitorService::class.java)
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(i)
            else context.startService(i)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, BatteryMonitorService::class.java))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var lastLevel = -1

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_BATTERY_CHANGED -> handleBattery(intent)
                Intent.ACTION_POWER_CONNECTED -> handleCharger(true)
                Intent.ACTION_POWER_DISCONNECTED -> handleCharger(false)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        ConfigRepo.init(this)
        createChannel()
        startForeground(NOTIF_ID, buildNotification("Monitorando a bateria"))

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(batteryReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(batteryReceiver, filter)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        AlarmScheduler.schedule(this)
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        runCatching { unregisterReceiver(batteryReceiver) }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    // ---------- lógica ----------

    private fun handleBattery(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (level < 0 || scale <= 0) return
        val pct = level * 100 / scale

        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        if (pct == lastLevel) return
        lastLevel = pct

        if (!charging) BatteryLog.record(this, pct)

        val cfg = ConfigRepo.get(this)
        if (HibernationManager.shouldEnter(cfg, pct, charging)) {
            // Comandos de root podem demorar: nunca na thread principal do serviço.
            scope.launch {
                val report = HibernationManager.enter(this@BatteryMonitorService)
                notify(
                    "Hibernação ativa em $pct%",
                    report.lines.joinToString(" · ").ifBlank { "Conectividade reduzida" }
                )
            }
        } else {
            updateNotification(pct, cfg.threshold, cfg.hibernating)
        }
    }

    private fun handleCharger(connected: Boolean) {
        val cfg = ConfigRepo.get(this)
        if (connected && cfg.hibernating && cfg.wakeOnCharge) {
            scope.launch {
                HibernationManager.exit(this@BatteryMonitorService)
                notify("Hibernação encerrada", "Carregador conectado, conectividade restaurada")
            }
        }
    }

    // ---------- notificações ----------

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val ch = NotificationChannel(
            CHANNEL, "Monitoramento", NotificationManager.IMPORTANCE_LOW
        ).apply { description = "Estado da bateria e da hibernação" }
        getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    private fun contentIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun buildNotification(text: String, title: String = "Hibernar"): Notification =
        Notification.Builder(this, CHANNEL)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setOngoing(true)
            .setContentIntent(contentIntent())
            .build()

    private fun updateNotification(pct: Int, threshold: Int, hibernating: Boolean) {
        val rate = BatteryLog.drainRate(this)
        val autonomy = rate?.let { BatteryLog.autonomyHours(pct, it) }
        val text = buildString {
            append("$pct% · limiar $threshold%")
            if (hibernating) append(" · hibernando")
            if (autonomy != null) append(" · ~${"%.1f".format(autonomy)} h restantes")
        }
        notify(if (hibernating) "Hibernação ativa" else "Hibernar", text)
    }

    private fun notify(title: String, text: String) {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIF_ID, buildNotification(text, title))
    }
}
