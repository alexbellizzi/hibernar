package br.com.hibernar.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.Modifier
import br.com.hibernar.app.alarm.AlarmScheduler
import br.com.hibernar.app.data.ConfigRepo
import br.com.hibernar.app.service.BatteryMonitorService
import br.com.hibernar.app.system.SystemController
import br.com.hibernar.app.ui.HibernarTheme
import br.com.hibernar.app.ui.HomeScreen
import br.com.hibernar.app.ui.Ink

class MainActivity : ComponentActivity() {

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        ConfigRepo.init(this)
        askNotificationPermission()
        askBatteryExemptionOnce()

        if (ConfigRepo.get(this).enabled) {
            BatteryMonitorService.start(this)
            AlarmScheduler.schedule(this)
        }

        setContent {
            HibernarTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Ink.Night)
                        .windowInsetsPadding(WindowInsets.systemBars)
                ) {
                    HomeScreen()
                }
            }
        }
    }

    /**
     * A Motorola encerra serviços em segundo plano com agressividade.
     * Pedimos a isenção uma única vez, na primeira abertura.
     */
    private fun askBatteryExemptionOnce() {
        val prefs = getSharedPreferences("hibernar_first_run", MODE_PRIVATE)
        if (prefs.getBoolean("asked", false)) return
        prefs.edit().putBoolean("asked", true).apply()
        if (SystemController.ignoringBatteryOptimizations(this)) return
        runCatching {
            startActivity(
                Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:$packageName")
                )
            )
        }
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT < 33) return
        val granted = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
