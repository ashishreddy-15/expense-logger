package dev.expenselogger.probe

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.expenselogger.probe.ui.NotificationsScreen
import dev.expenselogger.probe.ui.ProbeViewModel
import dev.expenselogger.probe.ui.SendersScreen
import dev.expenselogger.probe.ui.SetupScreen
import dev.expenselogger.probe.ui.SmsScreen

class MainActivity : ComponentActivity() {
    private val vm: ProbeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val ctx = LocalContext.current
            val dark = isSystemInDarkTheme()
            MaterialTheme(colorScheme = if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)) {
                val state by vm.state.collectAsStateWithLifecycle()
                var tab by rememberSaveable { mutableIntStateOf(0) }

                val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
                    vm.refreshEnvironment()
                }
                val openListener = {
                    startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
                val openBattery = {
                    startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }

                val tabs = listOf("⚙" to "Setup", "✉" to "SMS", "☰" to "Senders", "🔔" to "Notifs")
                Scaffold(
                    bottomBar = {
                        NavigationBar {
                            tabs.forEachIndexed { i, (icon, label) ->
                                NavigationBarItem(
                                    selected = tab == i,
                                    onClick = { tab = i },
                                    icon = { Text(icon) },
                                    label = { Text(label) },
                                )
                            }
                        }
                    },
                ) { pad ->
                    when (tab) {
                        0 -> SetupScreen(
                            s = state, vm = vm, pad = pad,
                            requestSms = { askPermission.launch(Manifest.permission.READ_SMS) },
                            requestPhone = { askPermission.launch(Manifest.permission.READ_PHONE_STATE) },
                            openListenerSettings = openListener,
                            openBatterySettings = openBattery,
                            goToSms = { tab = 1 },
                        )
                        1 -> SmsScreen(state, vm, pad)
                        2 -> SendersScreen(state, vm, pad)
                        else -> NotificationsScreen(state, vm, pad, openListener)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Permissions or notification access may have changed in Settings.
        vm.refreshEnvironment()
    }
}
