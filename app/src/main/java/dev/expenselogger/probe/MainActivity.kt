package dev.expenselogger.probe

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.expenselogger.probe.ui.AppShell
import dev.expenselogger.probe.ui.AppTheme
import dev.expenselogger.probe.ui.EXTRA_OPEN
import dev.expenselogger.probe.ui.PermissionActions
import dev.expenselogger.probe.ui.ProbeViewModel
import dev.expenselogger.probe.ui.Tab

class MainActivity : ComponentActivity() {
    private val vm: ProbeViewModel by viewModels()

    /** Tab requested by a notification tap; consumed by the UI. */
    private var requestedTab by mutableStateOf<Tab?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestedTab = tabFrom(intent)
        setContent {
            AppTheme {
                val state by vm.state.collectAsStateWithLifecycle()
                var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
                requestedTab?.let { tab = it; requestedTab = null }

                val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.refreshEnvironment() }
                val askMany = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.refreshEnvironment() }
                val perms = PermissionActions(
                    requestSms = { ask.launch(Manifest.permission.READ_SMS) },
                    requestPhone = { ask.launch(Manifest.permission.READ_PHONE_STATE) },
                    openListenerSettings = { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                    openBatterySettings = { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) },
                    requestNudgePermissions = {
                        askMany.launch(arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.POST_NOTIFICATIONS))
                    },
                    requestPostNotifications = { ask.launch(Manifest.permission.POST_NOTIFICATIONS) },
                )
                AppShell(state, vm, tab, { tab = it }, perms)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        tabFrom(intent)?.let { requestedTab = it }
    }

    private fun tabFrom(i: Intent?): Tab? =
        i?.getStringExtra(EXTRA_OPEN)?.let { n -> Tab.entries.firstOrNull { it.name == n } }

    override fun onResume() {
        super.onResume()
        // Permissions or notification access may have changed in Settings.
        vm.refreshEnvironment()
    }
}
