package br.com.hibernar.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import br.com.hibernar.app.alarm.AlarmScheduler
import br.com.hibernar.app.data.ConfigRepo
import br.com.hibernar.app.service.BatteryMonitorService

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        ConfigRepo.init(context)
        val cfg = ConfigRepo.get(context)
        if (!cfg.enabled) return

        AlarmScheduler.schedule(context)
        BatteryMonitorService.start(context)
    }
}
