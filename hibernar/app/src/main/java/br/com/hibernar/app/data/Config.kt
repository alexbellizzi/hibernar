package br.com.hibernar.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class Config(
    /** Proteção ligada: o serviço observa a bateria. Já vem ativa. */
    val enabled: Boolean = true,
    /** Nível em que a hibernação entra. */
    val threshold: Int = 15,
    /** Só hiberna dentro da janela noturna. */
    val windowOnly: Boolean = true,
    val windowStart: Int = 20,
    val windowEnd: Int = 6,
    /** Alarme garantido. */
    val alarmEnabled: Boolean = true,
    val alarmHour: Int = 8,
    val alarmMinute: Int = 0,
    val alarmMaxVolume: Boolean = true,
    val alarmVibrate: Boolean = true,
    /** Ações da hibernação. */
    val useAirplane: Boolean = true,
    val useBatterySaver: Boolean = true,
    val keepBluetooth: Boolean = true,
    val cutBluetooth: Boolean = false,
    /** Desligamento real (exige root). */
    val rootShutdown: Boolean = false,
    val rtcWake: Boolean = true,
    /** Religa o Surfshark quando o Tailscale é desligado. */
    val vpnLinkEnabled: Boolean = false,
    /** Sai da hibernação sozinho ao conectar o carregador. */
    val wakeOnCharge: Boolean = true,
    /** Estado. */
    val hibernating: Boolean = false,
    val hibernatedAt: Long = 0L,
)

object ConfigRepo {

    private const val FILE = "hibernar_config"
    private lateinit var appContext: Context

    private val _state = MutableStateFlow(Config())
    val state: StateFlow<Config> = _state

    fun init(context: Context) {
        if (::appContext.isInitialized) return
        appContext = context.applicationContext
        _state.value = read()
    }

    fun get(context: Context): Config {
        init(context)
        return _state.value
    }

    private fun prefs() = appContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun read(): Config {
        val p = prefs()
        val d = Config()
        return Config(
            enabled = p.getBoolean("enabled", d.enabled),
            threshold = p.getInt("threshold", d.threshold),
            windowOnly = p.getBoolean("windowOnly", d.windowOnly),
            windowStart = p.getInt("windowStart", d.windowStart),
            windowEnd = p.getInt("windowEnd", d.windowEnd),
            alarmEnabled = p.getBoolean("alarmEnabled", d.alarmEnabled),
            alarmHour = p.getInt("alarmHour", d.alarmHour),
            alarmMinute = p.getInt("alarmMinute", d.alarmMinute),
            alarmMaxVolume = p.getBoolean("alarmMaxVolume", d.alarmMaxVolume),
            alarmVibrate = p.getBoolean("alarmVibrate", d.alarmVibrate),
            useAirplane = p.getBoolean("useAirplane", d.useAirplane),
            useBatterySaver = p.getBoolean("useBatterySaver", d.useBatterySaver),
            keepBluetooth = p.getBoolean("keepBluetooth", d.keepBluetooth),
            cutBluetooth = p.getBoolean("cutBluetooth", d.cutBluetooth),
            rootShutdown = p.getBoolean("rootShutdown", d.rootShutdown),
            rtcWake = p.getBoolean("rtcWake", d.rtcWake),
            vpnLinkEnabled = p.getBoolean("vpnLinkEnabled", d.vpnLinkEnabled),
            wakeOnCharge = p.getBoolean("wakeOnCharge", d.wakeOnCharge),
            hibernating = p.getBoolean("hibernating", d.hibernating),
            hibernatedAt = p.getLong("hibernatedAt", d.hibernatedAt),
        )
    }

    fun update(context: Context, block: (Config) -> Config) {
        init(context)
        val next = block(_state.value)
        prefs().edit().apply {
            putBoolean("enabled", next.enabled)
            putInt("threshold", next.threshold)
            putBoolean("windowOnly", next.windowOnly)
            putInt("windowStart", next.windowStart)
            putInt("windowEnd", next.windowEnd)
            putBoolean("alarmEnabled", next.alarmEnabled)
            putInt("alarmHour", next.alarmHour)
            putInt("alarmMinute", next.alarmMinute)
            putBoolean("alarmMaxVolume", next.alarmMaxVolume)
            putBoolean("alarmVibrate", next.alarmVibrate)
            putBoolean("useAirplane", next.useAirplane)
            putBoolean("useBatterySaver", next.useBatterySaver)
            putBoolean("keepBluetooth", next.keepBluetooth)
            putBoolean("cutBluetooth", next.cutBluetooth)
            putBoolean("rootShutdown", next.rootShutdown)
            putBoolean("rtcWake", next.rtcWake)
            putBoolean("vpnLinkEnabled", next.vpnLinkEnabled)
            putBoolean("wakeOnCharge", next.wakeOnCharge)
            putBoolean("hibernating", next.hibernating)
            putLong("hibernatedAt", next.hibernatedAt)
        }.apply()
        _state.value = next
    }
}
