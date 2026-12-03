package dev.expenselogger.probe.ui.more

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.expenselogger.probe.ui.AppCard
import dev.expenselogger.probe.ui.ProbeViewModel
import dev.expenselogger.probe.ui.UiState

/**
 * Settings -> Own transfers & ignored: everything that is deliberately not counted as spending.
 * Self-contained so it can grow (ignored-message lists etc.) without touching other pages.
 */
@Composable
fun NotCountedPage(s: UiState, vm: ProbeViewModel, pad: PaddingValues, onBack: () -> Unit, onOpenLog: () -> Unit) {
    var payees by rememberSaveable(s.selfPayees) { mutableStateOf(s.selfPayees) }
    SettingsPage(
        "Own transfers & ignored", pad, onBack,
        intro = "Money moving between your own accounts, and messages you said aren't spending, never count.",
    ) {
        item { GroupLabel("Own transfers") }
        item {
            AppCard(padding = 16.dp) {
                Field(
                    "Your names and UPI IDs", payees, { payees = it }, placeholder = "As banks print them, comma-separated",
                    hint = "Payments to these are own transfers", singleLine = false,
                )
                SaveRow(changed = payees.trim() != s.selfPayees) { vm.setSelfPayees(payees) }
            }
            Hint("Tip: tap a payment and choose Not spending → Moving my own money")
        }
        item { Spacer(Modifier.height(12.dp)) }
        item {
            RowsCard { SettingsRow("Find a transfer in the message log", null, onClick = onOpenLog) }
        }
    }
}
