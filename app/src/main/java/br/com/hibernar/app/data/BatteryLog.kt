package br.com.hibernar.app.data

import android.content.Context
import org.json.JSONArray

/**
 * Guarda as leituras de bateria com o carregador desconectado para estimar
 * a taxa real de consumo do aparelho (%/h) em vez de usar um chute genérico.
 */
object BatteryLog {

    private const val FILE = "hibernar_log"
    private const val KEY = "samples"
    private const val MAX_SAMPLES = 400
    private const val WINDOW_MS = 24L * 60 * 60 * 1000

    data class Sample(val time: Long, val level: Int)

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun samples(context: Context): List<Sample> {
        val raw = prefs(context).getString(KEY, null) ?: return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val out = ArrayList<Sample>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(Sample(o.optLong("t"), o.optInt("l")))
        }
        return out
    }

    /** Grava apenas quando o nível muda, para não encher a base à toa. */
    fun record(context: Context, level: Int) {
        val current = samples(context).toMutableList()
        if (current.lastOrNull()?.level == level) return
        current.add(Sample(System.currentTimeMillis(), level))
        val cutoff = System.currentTimeMillis() - WINDOW_MS
        val trimmed = current.filter { it.time >= cutoff }.takeLast(MAX_SAMPLES)
        val arr = JSONArray()
        trimmed.forEach {
            arr.put(org.json.JSONObject().put("t", it.time).put("l", it.level))
        }
        prefs(context).edit().putString(KEY, arr.toString()).apply()
    }

    fun clear(context: Context) {
        prefs(context).edit().remove(KEY).apply()
    }

    /**
     * Taxa de descarga em %/h nas últimas [hours] horas.
     * Retorna null quando ainda não há histórico suficiente para confiar.
     */
    fun drainRate(context: Context, hours: Int = 8): Double? {
        val cutoff = System.currentTimeMillis() - hours * 3600_000L
        val window = samples(context).filter { it.time >= cutoff }
        if (window.size < 3) return null

        val first = window.first()
        val last = window.last()
        val elapsedH = (last.time - first.time) / 3600_000.0
        if (elapsedH < 0.5) return null

        val drop = first.level - last.level
        if (drop <= 0) return null

        return drop / elapsedH
    }

    /** Quantas horas o nível atual ainda aguenta na taxa medida. */
    fun autonomyHours(level: Int, rate: Double, reserve: Int = 3): Double? {
        if (rate <= 0.0) return null
        val usable = (level - reserve).coerceAtLeast(0)
        return usable / rate
    }
}
