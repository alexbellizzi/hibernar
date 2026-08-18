package br.com.hibernar.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import br.com.hibernar.app.MainActivity
import br.com.hibernar.app.data.ConfigRepo
import java.util.Calendar

object AlarmScheduler {

    const val ACTION_FIRE = "br.com.hibernar.app.ALARME"
    private const val REQ_ALARM = 1001
    private const val REQ_SHOW = 1002

    fun nextTrigger(hour: Int, minute: Int, from: Long = System.currentTimeMillis()): Long {
        val c = Calendar.getInstance().apply {
            timeInMillis = from
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (c.timeInMillis <= from) c.add(Calendar.DAY_OF_YEAR, 1)
        return c.timeInMillis
    }

    private fun firePending(context: Context): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).setAction(ACTION_FIRE)
        return PendingIntent.getBroadcast(
            context, REQ_ALARM, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun schedule(context: Context): Long? {
        val cfg = ConfigRepo.get(context)
        val am = context.getSystemService(AlarmManager::class.java) ?: return null
        cancel(context)
        if (!cfg.alarmEnabled) return null

        val at = nextTrigger(cfg.alarmHour, cfg.alarmMinute)
        val show = PendingIntent.getActivity(
            context, REQ_SHOW, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        // setAlarmClock é a única categoria que o Doze não adia.
        am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), firePending(context))
        return at
    }

    fun scheduledFor(context: Context): Long? {
        val cfg = ConfigRepo.get(context)
        if (!cfg.alarmEnabled) return null
        return nextTrigger(cfg.alarmHour, cfg.alarmMinute)
    }

    fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(firePending(context))
    }
}
