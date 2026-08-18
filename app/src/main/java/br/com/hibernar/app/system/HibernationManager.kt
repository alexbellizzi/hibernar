package br.com.hibernar.app.system

import android.content.Context
import br.com.hibernar.app.alarm.AlarmScheduler
import br.com.hibernar.app.data.Config
import br.com.hibernar.app.data.ConfigRepo
import java.util.Calendar

object HibernationManager {

    data class Report(val entered: Boolean, val lines: List<String>)

    /** Verdadeiro se agora está dentro da janela noturna configurada. */
    fun insideWindow(cfg: Config, now: Calendar = Calendar.getInstance()): Boolean {
        if (!cfg.windowOnly) return true
        val h = now.get(Calendar.HOUR_OF_DAY)
        return if (cfg.windowStart <= cfg.windowEnd) {
            h in cfg.windowStart until cfg.windowEnd
        } else {
            h >= cfg.windowStart || h < cfg.windowEnd
        }
    }

    fun shouldEnter(cfg: Config, level: Int, charging: Boolean): Boolean =
        cfg.enabled && !cfg.hibernating && !charging &&
            level <= cfg.threshold && insideWindow(cfg)

    fun enter(context: Context, manual: Boolean = false): Report {
        val cfg = ConfigRepo.get(context)
        val log = mutableListOf<String>()

        // O alarme vem primeiro: se algo abaixo falhar, ele já está armado.
        AlarmScheduler.schedule(context)?.let {
            log += "Alarme armado para " + android.text.format.DateFormat
                .format("dd/MM HH:mm", it)
        }

        if (cfg.cutBluetooth && !cfg.keepBluetooth) {
            log += SystemController.setBluetooth(false).detail
        }

        if (cfg.useBatterySaver) {
            log += SystemController.setBatterySaver(context, true).detail
        }

        if (cfg.useAirplane) {
            log += SystemController.setAirplane(context, true).detail
        }

        ConfigRepo.update(context) {
            it.copy(hibernating = true, hibernatedAt = System.currentTimeMillis())
        }

        if (cfg.rootShutdown && SystemController.hasRoot()) {
            if (cfg.rtcWake) {
                val at = AlarmScheduler.scheduledFor(context)
                if (at != null) {
                    // 90 s de folga para o boot terminar antes do horário do alarme.
                    val wakeAt = at / 1000 - 90
                    log += SystemController.scheduleRtcWake(wakeAt).detail
                }
            }
            log += SystemController.shutdown().detail
        }

        if (manual) log += "Teste manual"
        return Report(true, log)
    }

    fun exit(context: Context): Report {
        val cfg = ConfigRepo.get(context)
        val log = mutableListOf<String>()

        if (cfg.useAirplane && SystemController.isAirplaneOn(context)) {
            log += SystemController.setAirplane(context, false).detail
        }
        if (cfg.cutBluetooth && SystemController.hasRoot()) {
            log += SystemController.setBluetooth(true).detail
        }
        if (cfg.useBatterySaver) {
            log += SystemController.setBatterySaver(context, false).detail
        }

        ConfigRepo.update(context) { it.copy(hibernating = false, hibernatedAt = 0L) }
        return Report(false, log)
    }
}
