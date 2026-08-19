package br.com.hibernar.app.vpn

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import br.com.hibernar.app.data.ConfigRepo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * O Android só permite uma VPN ativa por vez: ligar o Tailscale já derruba o
 * Surfshark sozinho. O que falta é religar o Surfshark quando o Tailscale sai.
 *
 * Para saber *qual* VPN está no ar usamos a notificação persistente de cada app.
 * É mais confiável que o callback de rede, que não diz de quem é o túnel.
 */
class VpnLinkService : NotificationListenerService() {

    companion object {
        const val PKG_TAILSCALE = "com.tailscale.ipn"
        const val PKG_SURFSHARK = "com.surfshark.vpnclient.android"

        /** Espera antes de religar: o túnel anterior precisa terminar de cair. */
        private const val RECONNECT_DELAY_MS = 5_000L

        /** Silêncio depois de agir, ou quando o usuário abre o Tailscale. */
        private const val SUPPRESS_MS = 90_000L

        @Volatile
        private var suppressUntil = 0L

        /**
         * Chamado quando o Tailscale vem para o primeiro plano. Enquanto o
         * usuário está mexendo nele, o app não disputa o slot de VPN.
         */
        fun suppress(reason: String) {
            suppressUntil = android.os.SystemClock.elapsedRealtime() + SUPPRESS_MS
            SurfsharkClicker.cancelRequest()
            SurfsharkClicker.report(reason)
        }

        fun suppressed(): Boolean =
            android.os.SystemClock.elapsedRealtime() < suppressUntil

        private val _tailscaleOn = MutableStateFlow(false)
        val tailscaleOn: StateFlow<Boolean> = _tailscaleOn

        private val _surfsharkOn = MutableStateFlow(false)
        val surfsharkOn: StateFlow<Boolean> = _surfsharkOn

        private val _connected = MutableStateFlow(false)
        val listenerConnected: StateFlow<Boolean> = _connected

        fun isEnabled(context: Context): Boolean {
            val flat = android.provider.Settings.Secure.getString(
                context.contentResolver, "enabled_notification_listeners"
            ) ?: return false
            return flat.contains(context.packageName)
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var wasTailscaleOn = false
    private var pendingReconnect: Runnable? = null

    override fun onListenerConnected() {
        _connected.value = true
        evaluate()
    }

    override fun onListenerDisconnected() {
        _connected.value = false
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = evaluate()

    override fun onNotificationRemoved(sbn: StatusBarNotification?) = evaluate()

    private fun evaluate() {
        val packages = runCatching {
            activeNotifications?.map { it.packageName }?.toSet() ?: emptySet()
        }.getOrDefault(emptySet())

        val tailscale = PKG_TAILSCALE in packages
        val surfshark = PKG_SURFSHARK in packages

        _tailscaleOn.value = tailscale
        _surfsharkOn.value = surfshark

        val cfg = ConfigRepo.get(this)
        val tailscaleJustLeft = wasTailscaleOn && !tailscale
        wasTailscaleOn = tailscale

        if (!cfg.vpnLinkEnabled) return
        if (suppressed()) {
            cancelReconnect()
            return
        }

        if (tailscaleJustLeft && !surfshark) {
            scheduleReconnect()
        } else if (tailscale) {
            // Tailscale voltou: cancela religamento pendente para não brigar com ele.
            cancelReconnect()
        }
    }

    private fun scheduleReconnect() {
        cancelReconnect()
        val task = Runnable {
            // Reconfirma: o usuário pode ter religado o Tailscale nesses segundos.
            if (_tailscaleOn.value || _surfsharkOn.value || suppressed()) return@Runnable
            // Silencia já ao agir: evita disputar o slot se o usuário voltar ao Tailscale.
            suppressUntil = android.os.SystemClock.elapsedRealtime() + SUPPRESS_MS
            SurfsharkClicker.requestConnect(this)
            runCatching {
                packageManager.getLaunchIntentForPackage(PKG_SURFSHARK)?.let {
                    startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }
        pendingReconnect = task
        handler.postDelayed(task, RECONNECT_DELAY_MS)
    }

    private fun cancelReconnect() {
        pendingReconnect?.let { handler.removeCallbacks(it) }
        pendingReconnect = null
    }
}
