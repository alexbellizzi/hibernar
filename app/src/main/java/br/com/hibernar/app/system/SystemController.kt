package br.com.hibernar.app.system

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import java.io.DataOutputStream

/**
 * Toda a conversa com o sistema fica aqui. Cada ação tenta, na ordem:
 * root -> WRITE_SECURE_SETTINGS (concedida por ADB) -> falha explícita.
 */
object SystemController {

    enum class Via { ROOT, ADB, NENHUM }

    data class Outcome(val ok: Boolean, val via: Via, val detail: String)

    // ---------- capacidades ----------

    @Volatile
    private var rootCache: Boolean? = null

    fun hasRoot(force: Boolean = false): Boolean {
        if (!force) rootCache?.let { return it }
        val result = runCatching {
            val p = Runtime.getRuntime().exec(arrayOf("su", "-c", "id"))
            p.waitFor() == 0
        }.getOrDefault(false)
        rootCache = result
        return result
    }

    fun hasSecureSettings(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED

    fun ignoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(PowerManager::class.java)
        return pm?.isIgnoringBatteryOptimizations(context.packageName) == true
    }

    val adbCommand: String
        get() = "adb shell pm grant br.com.hibernar.app android.permission.WRITE_SECURE_SETTINGS"

    // ---------- execução ----------

    private fun runRoot(vararg cmds: String): Boolean = runCatching {
        val p = Runtime.getRuntime().exec("su")
        DataOutputStream(p.outputStream).use { out ->
            cmds.forEach { out.writeBytes(it + "\n") }
            out.writeBytes("exit\n")
            out.flush()
        }
        p.waitFor() == 0
    }.getOrDefault(false)

    private fun putGlobal(context: Context, key: String, value: Int): Boolean = runCatching {
        Settings.Global.putInt(context.contentResolver, key, value)
    }.getOrDefault(false)

    // ---------- ações ----------

    fun isAirplaneOn(context: Context): Boolean =
        Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1

    fun setAirplane(context: Context, on: Boolean): Outcome {
        if (hasRoot()) {
            val cmd = if (Build.VERSION.SDK_INT >= 30) {
                "cmd connectivity airplane-mode " + if (on) "enable" else "disable"
            } else {
                "settings put global airplane_mode_on ${if (on) 1 else 0}; " +
                    "am broadcast -a android.intent.action.AIRPLANE_MODE --ez state $on"
            }
            if (runRoot(cmd)) return Outcome(true, Via.ROOT, "Modo avião via root")
        }
        if (hasSecureSettings(context)) {
            val wrote = putGlobal(context, Settings.Global.AIRPLANE_MODE_ON, if (on) 1 else 0)
            // Alguns aparelhos só reagem depois do broadcast; sem permissão de
            // sistema ele é ignorado em silêncio, então não tratamos como erro.
            runCatching {
                context.sendBroadcast(
                    Intent(Intent.ACTION_AIRPLANE_MODE_CHANGED).putExtra("state", on)
                )
            }
            return if (wrote) {
                Outcome(true, Via.ADB, "Modo avião via WRITE_SECURE_SETTINGS")
            } else {
                Outcome(false, Via.ADB, "O sistema recusou a alteração")
            }
        }
        return Outcome(false, Via.NENHUM, "Falta root ou WRITE_SECURE_SETTINGS")
    }

    fun isBatterySaverOn(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true

    fun setBatterySaver(context: Context, on: Boolean): Outcome {
        val value = if (on) 1 else 0
        if (hasRoot() && runRoot("settings put global low_power $value")) {
            return Outcome(true, Via.ROOT, "Economia de bateria via root")
        }
        if (hasSecureSettings(context)) {
            val wrote = putGlobal(context, "low_power", value)
            return if (wrote) {
                Outcome(true, Via.ADB, "Economia de bateria via WRITE_SECURE_SETTINGS")
            } else {
                Outcome(false, Via.ADB, "O sistema recusou a alteração")
            }
        }
        return Outcome(false, Via.NENHUM, "Falta root ou WRITE_SECURE_SETTINGS")
    }

    /** Só com root: a partir do Android 13 nenhum app comum desliga o Bluetooth. */
    fun setBluetooth(on: Boolean): Outcome {
        if (!hasRoot()) return Outcome(false, Via.NENHUM, "Exige root")
        val ok = runRoot("svc bluetooth " + if (on) "enable" else "disable")
        return Outcome(ok, Via.ROOT, if (ok) "Bluetooth alterado" else "Comando falhou")
    }

    /**
     * Grava o horário de religamento no RTC do kernel. Depende do aparelho:
     * muitos expõem o nó, mas nem todos religam de fato a partir dele.
     */
    fun scheduleRtcWake(epochSeconds: Long): Outcome {
        if (!hasRoot()) return Outcome(false, Via.NENHUM, "Exige root")
        val ok = runRoot(
            "echo 0 > /sys/class/rtc/rtc0/wakealarm",
            "echo $epochSeconds > /sys/class/rtc/rtc0/wakealarm"
        )
        return Outcome(ok, Via.ROOT, if (ok) "RTC armado" else "Este kernel não aceitou o RTC")
    }

    fun rtcWakeSupported(): Boolean =
        java.io.File("/sys/class/rtc/rtc0/wakealarm").exists()

    /** Desligamento real. Não existe caminho sem root. */
    fun shutdown(): Outcome {
        if (!hasRoot()) return Outcome(false, Via.NENHUM, "Desligar exige root")
        val ok = runRoot("svc power shutdown")
        return Outcome(ok, Via.ROOT, if (ok) "Desligando" else "Comando recusado")
    }
}
