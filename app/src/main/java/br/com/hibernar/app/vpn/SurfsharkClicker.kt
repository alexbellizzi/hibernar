package br.com.hibernar.app.vpn

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

/**
 * O Surfshark não publica intent de automação, então a única via é tocar no
 * botão. Este serviço só enxerga o app do Surfshark: o filtro de pacote está
 * declarado em res/xml/accessibility_service.xml.
 */
class SurfsharkClicker : AccessibilityService() {

    companion object {
        /** Janela em que um pedido de conexão continua válido. */
        private const val REQUEST_TTL_MS = 20_000L

        /** Rótulos aceitos, em português e inglês, minúsculos. */
        private val CONNECT_LABELS = listOf(
            "conectar", "conexão rápida", "conectar rápido", "conectar-se",
            "connect", "quick connect", "fastest server"
        )

        /** Se aparecer algum destes, já está conectado: não tocar em nada. */
        private val CONNECTED_LABELS = listOf(
            "desconectar", "conectado", "disconnect", "connected", "protegido", "protected"
        )

        @Volatile
        private var requestedAt = 0L

        private val _serviceRunning = MutableStateFlow(false)
        val serviceRunning: StateFlow<Boolean> = _serviceRunning

        private val _lastAction = MutableStateFlow("")
        val lastAction: StateFlow<String> = _lastAction

        fun requestConnect(context: Context) {
            requestedAt = SystemClock.elapsedRealtime()
            _lastAction.value = "Aguardando a tela do Surfshark"
        }

        fun isEnabled(context: Context): Boolean {
            val flat = android.provider.Settings.Secure.getString(
                context.contentResolver,
                android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            return flat.contains(context.packageName)
        }

        private fun requestActive(): Boolean =
            requestedAt != 0L &&
                SystemClock.elapsedRealtime() - requestedAt < REQUEST_TTL_MS

        private fun clearRequest() {
            requestedAt = 0L
        }

        /** Cancela qualquer religamento pendente, de fora da classe. */
        fun cancelRequest() {
            requestedAt = 0L
        }

        fun report(text: String) {
            _lastAction.value = text
        }
    }

    override fun onServiceConnected() {
        _serviceRunning.value = true
    }

    override fun onDestroy() {
        _serviceRunning.value = false
        super.onDestroy()
    }

    override fun onInterrupt() {}

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // O usuário abriu o Tailscale: sair da frente e não disputar o slot de VPN.
        if (event?.packageName == VpnLinkService.PKG_TAILSCALE) {
            VpnLinkService.suppress("Tailscale em uso — religamento pausado")
            return
        }

        if (!requestActive()) return
        if (event?.packageName != VpnLinkService.PKG_SURFSHARK) return

        val root = rootInActiveWindow ?: return
        val texts = collectTexts(root)

        // Já conectado: encerra sem tocar em nada.
        if (texts.any { t -> CONNECTED_LABELS.any { t.contains(it) } }) {
            _lastAction.value = "Surfshark já estava conectado"
            clearRequest()
            return
        }

        val target = findClickable(root)
        if (target != null) {
            target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            _lastAction.value = "Toque no botão de conectar enviado"
            clearRequest()
        }
    }

    private fun collectTexts(node: AccessibilityNodeInfo): List<String> {
        val out = mutableListOf<String>()
        fun walk(n: AccessibilityNodeInfo?) {
            if (n == null) return
            n.text?.toString()?.lowercase(Locale.ROOT)?.let { out.add(it) }
            n.contentDescription?.toString()?.lowercase(Locale.ROOT)?.let { out.add(it) }
            for (i in 0 until n.childCount) walk(n.getChild(i))
        }
        walk(node)
        return out
    }

    /** Procura um nó clicável cujo rótulo bata com a lista de conexão. */
    private fun findClickable(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null

        val label = ((node.text?.toString() ?: "") + " " +
            (node.contentDescription?.toString() ?: "")).lowercase(Locale.ROOT).trim()

        if (label.isNotEmpty() && CONNECT_LABELS.any { label.contains(it) }) {
            // O texto costuma estar num rótulo dentro do botão: sobe até achar o clicável.
            var candidate: AccessibilityNodeInfo? = node
            var hops = 0
            while (candidate != null && hops < 5) {
                if (candidate.isClickable) return candidate
                candidate = candidate.parent
                hops++
            }
        }

        for (i in 0 until node.childCount) {
            findClickable(node.getChild(i))?.let { return it }
        }
        return null
    }
}
