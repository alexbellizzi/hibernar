package br.com.hibernar.app.ui

import android.app.TimePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.hibernar.app.alarm.AlarmActivity
import br.com.hibernar.app.alarm.AlarmScheduler
import br.com.hibernar.app.data.BatteryLog
import br.com.hibernar.app.data.Config
import br.com.hibernar.app.data.ConfigRepo
import br.com.hibernar.app.service.BatteryMonitorService
import br.com.hibernar.app.system.HibernationManager
import br.com.hibernar.app.system.SystemController
import br.com.hibernar.app.vpn.SurfsharkClicker
import br.com.hibernar.app.vpn.VpnLinkService
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

private fun readBattery(context: Context): Pair<Int, Boolean> {
    val i = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        ?: return 0 to false
    val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
    val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
        status == BatteryManager.BATTERY_STATUS_FULL
    return (if (level >= 0 && scale > 0) level * 100 / scale else 0) to charging
}

private fun hhmm(h: Int, m: Int) = String.format(Locale.getDefault(), "%02d:%02d", h, m)

@Composable
fun HomeScreen() {
    val context = LocalContext.current
    var cfg by remember { mutableStateOf(ConfigRepo.get(context)) }
    var level by remember { mutableIntStateOf(0) }
    var charging by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    fun save(block: (Config) -> Config) {
        ConfigRepo.update(context, block)
        cfg = ConfigRepo.get(context)
        if (cfg.enabled) {
            BatteryMonitorService.start(context)
            AlarmScheduler.schedule(context)
        } else {
            BatteryMonitorService.stop(context)
            AlarmScheduler.cancel(context)
        }
    }

    LaunchedEffect(tick) {
        val (l, c) = readBattery(context)
        level = l
        charging = c
        delay(5000)
        tick++
    }

    val rate = remember(tick) { BatteryLog.drainRate(context) }
    // A checagem de root roda "su": nunca na thread principal.
    val hasRoot by produceState(initialValue = false) {
        value = withContext(Dispatchers.IO) { SystemController.hasRoot() }
    }
    val hasAdb = SystemController.hasSecureSettings(context)
    val notifAccess = remember(tick) { VpnLinkService.isEnabled(context) }
    val accessAccess = remember(tick) { SurfsharkClicker.isEnabled(context) }
    val tailscaleOn by VpnLinkService.tailscaleOn.collectAsStateWithLifecycle()
    val surfsharkOn by VpnLinkService.surfsharkOn.collectAsStateWithLifecycle()
    val lastVpnAction by SurfsharkClicker.lastAction.collectAsStateWithLifecycle()
    val optimized = SystemController.ignoringBatteryOptimizations(context)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 28.dp, bottom = 40.dp)
    ) {

        // ---------- estado ----------
        StatusCard(
            level = level,
            charging = charging,
            cfg = cfg,
            rate = rate,
            context = context
        )

        // ---------- interruptor mestre ----------
        Spacer(Modifier.height(16.dp))
        Card {
            ToggleRow(
                title = "Proteção ativa",
                subtitle = "Observa a bateria em segundo plano e age sozinho no limiar.",
                checked = cfg.enabled,
                onChange = { on -> save { it.copy(enabled = on) } }
            )
        }

        // ---------- limiar ----------
        SectionLabel("Quando hibernar")
        Card {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Limiar de bateria", color = Ink.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text(
                    "${cfg.threshold}%",
                    color = Ink.Mint,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Slider(
                value = cfg.threshold.toFloat(),
                onValueChange = { v -> save { it.copy(threshold = v.roundToInt()) } },
                valueRange = 5f..50f,
                steps = 44,
                colors = SliderDefaults.colors(
                    thumbColor = Ink.Mint,
                    activeTrackColor = Ink.Mint,
                    inactiveTrackColor = Ink.Raised,
                )
            )
            Text(
                thresholdAdvice(cfg, rate),
                color = Ink.Muted,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )

            HorizontalDivider(color = Ink.Line, modifier = Modifier.padding(vertical = 8.dp))

            ToggleRow(
                title = "Só à noite",
                subtitle = "Fora da janela o celular fica normal, mesmo com bateria baixa.",
                checked = cfg.windowOnly,
                onChange = { on -> save { it.copy(windowOnly = on) } }
            )
            if (cfg.windowOnly) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    Box(Modifier.weight(1f)) {
                        ActionRow("Início", hhmm(cfg.windowStart, 0)) {
                            pickHour(context, cfg.windowStart) { h ->
                                save { it.copy(windowStart = h) }
                            }
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    Box(Modifier.weight(1f)) {
                        ActionRow("Fim", hhmm(cfg.windowEnd, 0)) {
                            pickHour(context, cfg.windowEnd) { h ->
                                save { it.copy(windowEnd = h) }
                            }
                        }
                    }
                }
            }
        }

        // ---------- alarme ----------
        SectionLabel("Alarme garantido")
        Card {
            ToggleRow(
                title = "Tocar de manhã",
                subtitle = "Usa alarme de despertador, que o Doze não adia.",
                checked = cfg.alarmEnabled,
                onChange = { on -> save { it.copy(alarmEnabled = on) } }
            )
            if (cfg.alarmEnabled) {
                ActionRow("Horário", hhmm(cfg.alarmHour, cfg.alarmMinute)) {
                    pickTime(context, cfg.alarmHour, cfg.alarmMinute) { h, m ->
                        save { it.copy(alarmHour = h, alarmMinute = m) }
                    }
                }
                HorizontalDivider(color = Ink.Line)
                ToggleRow(
                    title = "Volume máximo",
                    subtitle = "Sobe o volume de alarme no toque e devolve ao valor antigo depois.",
                    checked = cfg.alarmMaxVolume,
                    onChange = { on -> save { it.copy(alarmMaxVolume = on) } }
                )
                ToggleRow(
                    title = "Vibrar",
                    checked = cfg.alarmVibrate,
                    onChange = { on -> save { it.copy(alarmVibrate = on) } }
                )
                OutlinedButton(
                    onClick = {
                        context.startActivity(
                            Intent(context, AlarmActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    shape = RoundedCornerShape(14.dp)
                ) { Text("Testar o alarme agora", color = Ink.Amber) }
            }
        }

        // ---------- ações ----------
        SectionLabel("O que a hibernação faz")
        Card {
            ToggleRow(
                title = "Modo avião",
                subtitle = "É o que mais economiza. Rádio procurando sinal é o maior gasto da noite.",
                checked = cfg.useAirplane,
                onChange = { on -> save { it.copy(useAirplane = on) } }
            )
            ToggleRow(
                title = "Economia de bateria",
                subtitle = "Corta sincronização e trabalho em segundo plano.",
                checked = cfg.useBatterySaver,
                onChange = { on -> save { it.copy(useBatterySaver = on) } }
            )
            ToggleRow(
                title = "Manter Bluetooth ligado",
                subtitle = "Deixa o aparelho localizável pela rede do Encontre Meu Dispositivo mesmo sem internet.",
                checked = cfg.keepBluetooth,
                onChange = { on ->
                    save { it.copy(keepBluetooth = on, cutBluetooth = if (on) false else it.cutBluetooth) }
                }
            )
            if (!cfg.keepBluetooth) {
                ToggleRow(
                    title = "Desligar o Bluetooth",
                    subtitle = if (hasRoot) "Economiza um pouco mais, mas some do rastreio por Bluetooth."
                    else "Exige root: desde o Android 13 nenhum app comum desliga o Bluetooth.",
                    checked = cfg.cutBluetooth,
                    enabled = hasRoot,
                    onChange = { on -> save { it.copy(cutBluetooth = on) } }
                )
            }
            ToggleRow(
                title = "Sair ao carregar",
                subtitle = "Restaura tudo assim que você põe na tomada.",
                checked = cfg.wakeOnCharge,
                onChange = { on -> save { it.copy(wakeOnCharge = on) } }
            )
        }

        // ---------- vpn ----------
        SectionLabel("Tailscale e Surfshark")
        Card {
            Text(
                "O Android só deixa uma VPN ativa por vez, então ligar o Tailscale já derruba o Surfshark sozinho. O que o app faz é religar o Surfshark quando o Tailscale sai do ar.",
                color = Ink.Muted,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            ToggleRow(
                title = "Religar o Surfshark",
                subtitle = "Espera 5 s depois que o Tailscale cai e reconecta o Surfshark. Fica em silêncio por 90 s sempre que você abre o Tailscale.",
                checked = cfg.vpnLinkEnabled,
                enabled = notifAccess && accessAccess,
                onChange = { on -> save { it.copy(vpnLinkEnabled = on) } }
            )

            HorizontalDivider(color = Ink.Line, modifier = Modifier.padding(vertical = 6.dp))

            PermissionRow(
                label = "Acesso às notificações",
                ok = notifAccess,
                detail = "É assim que o app sabe qual VPN está ativa, sem precisar de root.",
                actionLabel = if (notifAccess) null else "Conceder",
                onAction = {
                    runCatching {
                        context.startActivity(
                            Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
            )
            PermissionRow(
                label = "Acessibilidade",
                ok = accessAccess,
                detail = "Toca no botão do Surfshark e detecta quando você abre o Tailscale. Limitado a esses dois apps.",
                actionLabel = if (accessAccess) null else "Conceder",
                onAction = {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
            )

            HorizontalDivider(color = Ink.Line, modifier = Modifier.padding(vertical = 6.dp))

            Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Metric(
                    "Tailscale",
                    if (tailscaleOn) "ligado" else "desligado",
                    Modifier.weight(1f)
                )
                Metric(
                    "Surfshark",
                    if (surfsharkOn) "ligado" else "desligado",
                    Modifier.weight(1f)
                )
            }
            if (lastVpnAction.isNotBlank()) {
                Text(
                    lastVpnAction,
                    color = Ink.Muted,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            Text(
                "Se os dois indicadores acima nunca mudarem, os nomes de pacote não batem com a sua versão dos apps — me avise para eu ajustar.",
                color = Ink.Muted,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        // ---------- root ----------
        SectionLabel("Desligamento real")
        Card {
            Text(
                if (hasRoot) "Root disponível neste aparelho."
                else "Sem root. Desligar o celular por app é impossível: a permissão SHUTDOWN é reservada a apps de sistema. A hibernação acima é a alternativa que funciona.",
                color = if (hasRoot) Ink.Mint else Ink.Muted,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            ToggleRow(
                title = "Desligar de vez",
                subtitle = "Executa svc power shutdown depois de aplicar as demais ações.",
                checked = cfg.rootShutdown,
                enabled = hasRoot,
                onChange = { on -> save { it.copy(rootShutdown = on) } }
            )
            if (cfg.rootShutdown) {
                ToggleRow(
                    title = "Religar pelo RTC",
                    subtitle = if (SystemController.rtcWakeSupported())
                        "Arma /sys/class/rtc/rtc0/wakealarm 90 s antes do alarme. Nem todo kernel obedece: teste uma vez antes de confiar."
                    else "Este aparelho não expõe o nó de RTC wake.",
                    checked = cfg.rtcWake,
                    enabled = hasRoot && SystemController.rtcWakeSupported(),
                    onChange = { on -> save { it.copy(rtcWake = on) } }
                )
            }
        }

        // ---------- permissões ----------
        SectionLabel("Permissões")
        Card {
            PermissionRow(
                label = "Alterar ajustes do sistema",
                ok = hasAdb || hasRoot,
                detail = if (hasAdb) "Concedida via ADB."
                else if (hasRoot) "Suprida pelo root."
                else "Sem ela o modo avião e a economia de bateria não podem ser acionados.",
                actionLabel = if (hasAdb || hasRoot) null else "Copiar comando ADB",
                onAction = {
                    val cm = context.getSystemService(ClipboardManager::class.java)
                    cm?.setPrimaryClip(ClipData.newPlainText("adb", SystemController.adbCommand))
                    Toast.makeText(context, "Comando copiado", Toast.LENGTH_SHORT).show()
                }
            )
            HorizontalDivider(color = Ink.Line, modifier = Modifier.padding(vertical = 6.dp))
            PermissionRow(
                label = "Ignorar otimização de bateria",
                ok = optimized,
                detail = if (optimized) "O sistema não vai matar o monitor."
                else "Sem isso o Android pode encerrar o monitoramento antes do limiar.",
                actionLabel = if (optimized) null else "Abrir ajustes",
                onAction = {
                    runCatching {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                Uri.parse("package:" + context.packageName)
                            )
                        )
                    }
                }
            )
        }

        // ---------- testes ----------
        SectionLabel("Testes")
        Card {
            Text(
                "Antes de confiar, rode uma noite de medição: durma com o app ligado e veja aqui a taxa real do seu aparelho no dia seguinte.",
                color = Ink.Muted,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    scope.launch {
                        val report = withContext(Dispatchers.IO) {
                            if (cfg.hibernating) HibernationManager.exit(context)
                            else HibernationManager.enter(context, manual = true)
                        }
                        cfg = ConfigRepo.get(context)
                        Toast.makeText(
                            context,
                            report.lines.joinToString("\n").ifBlank { "Estado alterado" },
                            Toast.LENGTH_LONG
                        ).show()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (cfg.hibernating) Ink.Amber else Ink.Mint,
                    contentColor = Ink.Night
                )
            ) {
                Text(
                    if (cfg.hibernating) "Sair da hibernação" else "Entrar em hibernação agora",
                    fontWeight = FontWeight.SemiBold
                )
            }
            OutlinedButton(
                onClick = {
                    BatteryLog.clear(context)
                    tick++
                    Toast.makeText(context, "Histórico apagado", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                shape = RoundedCornerShape(14.dp)
            ) { Text("Zerar histórico de consumo", color = Ink.Muted) }
        }
    }
}

@Composable
private fun StatusCard(
    level: Int,
    charging: Boolean,
    cfg: Config,
    rate: Double?,
    context: Context,
) {
    val autonomy = rate?.let { BatteryLog.autonomyHours(level, it) }
    val nextAlarm = AlarmScheduler.scheduledFor(context)
    val hoursToAlarm = nextAlarm?.let {
        (it - System.currentTimeMillis()) / 3600_000.0
    }

    Card {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column {
                Text(
                    "$level%",
                    color = Ink.Text,
                    fontSize = 56.sp,
                    fontWeight = FontWeight.Light
                )
                Text(
                    when {
                        charging -> "Carregando"
                        cfg.hibernating -> "Hibernando"
                        cfg.enabled -> "Monitorando"
                        else -> "Proteção desligada"
                    },
                    color = Ink.Muted,
                    fontSize = 13.sp
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                when {
                    cfg.hibernating -> StatusPill("HIBERNANDO", Ink.Amber)
                    cfg.enabled -> StatusPill("ATIVO", Ink.Mint)
                    else -> StatusPill("INATIVO", Ink.Muted)
                }
                if (nextAlarm != null) {
                    Text(
                        "Alarme " + hhmm(cfg.alarmHour, cfg.alarmMinute),
                        color = Ink.Amber,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(top = 10.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        ThresholdTrack(level = level, threshold = cfg.threshold, hibernating = cfg.hibernating)
        Spacer(Modifier.height(8.dp))
        Text(
            "A marca no trilho é o limiar de ${cfg.threshold}%.",
            color = Ink.Muted,
            fontSize = 11.sp
        )

        Spacer(Modifier.height(14.dp))
        HorizontalDivider(color = Ink.Line)
        Spacer(Modifier.height(12.dp))

        Row(modifier = Modifier.fillMaxWidth()) {
            Metric(
                "Consumo medido",
                if (rate != null) "%.1f %%/h".format(rate) else "—",
                Modifier.weight(1f)
            )
            Metric(
                "Autonomia",
                if (autonomy != null) "%.1f h".format(autonomy) else "—",
                Modifier.weight(1f)
            )
            Metric(
                "Até o alarme",
                if (hoursToAlarm != null) "%.1f h".format(hoursToAlarm) else "—",
                Modifier.weight(1f)
            )
        }

        if (rate == null) {
            Text(
                "Ainda coletando leituras. A taxa aparece depois de algumas horas fora da tomada.",
                color = Ink.Muted,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                modifier = Modifier.padding(top = 10.dp)
            )
        }
    }
}

@Composable
private fun Metric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(label, color = Ink.Muted, fontSize = 11.sp)
        Text(
            value,
            color = Ink.Text,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

@Composable
private fun PermissionRow(
    label: String,
    ok: Boolean,
    detail: String,
    actionLabel: String?,
    onAction: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = Ink.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            StatusPill(if (ok) "OK" else "FALTA", if (ok) Ink.Mint else Ink.Danger)
        }
        Text(detail, color = Ink.Muted, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 2.dp))
        if (actionLabel != null) {
            OutlinedButton(
                onClick = onAction,
                modifier = Modifier.padding(top = 8.dp),
                shape = RoundedCornerShape(12.dp)
            ) { Text(actionLabel, color = Ink.Mint, fontSize = 13.sp) }
        }
    }
}

/** Traduz a taxa medida em uma recomendação de limiar para a noite do usuário. */
private fun thresholdAdvice(cfg: Config, rate: Double?): String {
    if (!cfg.alarmEnabled) return "Sem alarme configurado, o limiar serve só para preservar carga."
    val worstCaseHours = if (cfg.windowOnly) {
        val span = if (cfg.windowStart <= cfg.windowEnd) cfg.windowEnd - cfg.windowStart
        else 24 - cfg.windowStart + cfg.windowEnd
        val toAlarm = (cfg.alarmHour - cfg.windowStart + 24) % 24
        maxOf(span, toAlarm)
    } else 12
    if (rate == null) {
        return "Pior caso: até ${worstCaseHours}h de espera até o alarme. Sem medição ainda, ${cfg.threshold}% é um palpite — confirme depois de uma noite."
    }
    val needed = (rate * worstCaseHours + 3).roundToInt()
    val rateText = "%.1f".format(rate)
    val verdict = if (cfg.threshold >= needed) "Folga suficiente."
    else "Apertado: subir para $needed% cobre a noite."
    return "Pior caso ${worstCaseHours}h x $rateText %/h mais 3% de reserva = $needed%. $verdict"
}

private fun pickTime(context: Context, hour: Int, minute: Int, onPick: (Int, Int) -> Unit) {
    TimePickerDialog(context, { _, h, m -> onPick(h, m) }, hour, minute, true).show()
}

private fun pickHour(context: Context, hour: Int, onPick: (Int) -> Unit) {
    TimePickerDialog(context, { _, h, _ -> onPick(h) }, hour, 0, true).show()
}
