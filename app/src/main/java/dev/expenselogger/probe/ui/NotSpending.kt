package dev.expenselogger.probe.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.expenselogger.probe.ledger.Payment
import dev.expenselogger.probe.ledger.PaymentSource
import dev.expenselogger.probe.parser.NotSpendingReason
import kotlinx.coroutines.delay

/** The original SMS behind an SMS payment ("sms:<id>"), if it's among the rows read. */
fun messageFor(s: UiState, paymentId: String): String? {
    val id = paymentId.removePrefix("sms:").takeIf { paymentId.startsWith("sms:") }?.toLongOrNull() ?: return null
    return s.rows.firstOrNull { it.sms.id == id }?.sms?.body
}

/**
 * The payment sheet, plus its "Not spending…" follow-up. Shared by Today and Month.
 * Cash entries have no "Not spending" (delete them instead).
 */
@Composable
fun PaymentDetails(
    p: Payment,
    s: UiState,
    onDismiss: () -> Unit,
    onCategorize: (String?, Boolean) -> Unit,
    onWorth: (Boolean?) -> Unit,
    onNote: (String?) -> Unit,
    onDeleteCash: () -> Unit,
    onNotSpending: (NotSpendingReason, Boolean) -> Unit,
) {
    var asking by rememberSaveable(p.id) { mutableStateOf(false) }
    val message = messageFor(s, p.id)
    if (asking) {
        NotSpendingSheet(p.payee, message, onDismiss = { asking = false }) { reason, always ->
            onNotSpending(reason, always)
            asking = false
            onDismiss()
        }
    } else {
        PaymentSheet(
            p, s.categories, onDismiss = onDismiss, onCategorize = onCategorize, onWorth = onWorth,
            onNote = onNote, onDeleteCash = onDeleteCash,
            message = message,
            onNotSpending = if (p.source == PaymentSource.SMS && !p.isRefund) ({ asking = true }) else null,
        )
    }
}

/**
 * "Why isn't this spending?" Three plain choices; the button at the bottom confirms.
 * The "always" switch means: ignore messages shaped like this one (not a payment), or
 * treat every payment to this payee as your own money (own transfer).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotSpendingSheet(
    payee: String?,
    message: String?,
    onDismiss: () -> Unit,
    onPick: (NotSpendingReason, Boolean) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = C.surface,
        shape = MaterialTheme.shapes.extraLarge,
    ) {
        NotSpendingContent(payee, message, onPick)
    }
}

/** The sheet's contents (separate so screenshot tests can render it without a popup). */
@Composable
fun NotSpendingContent(
    payee: String?,
    message: String?,
    onPick: (NotSpendingReason, Boolean) -> Unit,
    initial: NotSpendingReason = NotSpendingReason.NOT_PAYMENT,
) {
    var reason by rememberSaveable { mutableStateOf(initial) }
    var likeThis by rememberSaveable { mutableStateOf(true) }
    var alwaysPayee by rememberSaveable { mutableStateOf(payee != null) }
    Column(
        Modifier.background(C.surface).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp).navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Why isn't this spending?", style = MaterialTheme.typography.titleLarge, color = C.ink)
        Text("It won't count toward today or the month.", style = MaterialTheme.typography.bodyMedium, color = C.ink2)
        Spacer(Modifier.height(4.dp))
        Option(
            "Not a real payment", "Spam, a reminder, an autopay alert",
            reason == NotSpendingReason.NOT_PAYMENT, { reason = NotSpendingReason.NOT_PAYMENT },
        ) {
            SwitchLine("Ignore messages like this from now on", likeThis) { likeThis = it }
        }
        Option(
            "Duplicate", "This payment is already counted",
            reason == NotSpendingReason.DUPLICATE, { reason = NotSpendingReason.DUPLICATE },
        )
        Option(
            "Moving my own money", "Transfer to my own account, or a card bill",
            reason == NotSpendingReason.OWN_MONEY, { reason = NotSpendingReason.OWN_MONEY },
        ) {
            if (payee != null) SwitchLine("Always for ${payeeTitle(payee)}", alwaysPayee) { alwaysPayee = it }
        }
        if (message != null) MessagePreview(message)
        Spacer(Modifier.height(4.dp))
        PrimaryButton("Don't count it", Modifier.fillMaxWidth().height(52.dp)) {
            val always = when (reason) {
                NotSpendingReason.NOT_PAYMENT -> likeThis
                NotSpendingReason.OWN_MONEY -> alwaysPayee
                NotSpendingReason.DUPLICATE -> false
            }
            onPick(reason, always)
        }
    }
}

@Composable
private fun Option(
    title: String,
    body: String,
    selected: Boolean,
    onSelect: () -> Unit,
    extra: @Composable () -> Unit = {},
) {
    val shape = MaterialTheme.shapes.large
    Column(
        Modifier.fillMaxWidth().clip(shape)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) C.primary else C.line, shape)
            .background(if (selected) C.primarySoft else C.surface)
            .selectable(selected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = C.ink)
                Text(body, style = MaterialTheme.typography.bodyMedium, color = C.ink2)
            }
            Spacer(Modifier.width(12.dp))
            Radio(selected)
        }
        if (selected) extra()
    }
}

@Composable
private fun Radio(selected: Boolean) {
    Box(
        Modifier.size(20.dp).clip(CircleShape).border(1.5.dp, if (selected) C.primary else C.ink3, CircleShape),
        contentAlignment = Alignment.Center,
    ) { if (selected) Box(Modifier.size(10.dp).clip(CircleShape).background(C.primary)) }
}

@Composable
private fun SwitchLine(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 40.dp).clickable(role = Role.Switch) { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = C.ink, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** The SMS itself, so you can see what was read. */
@Composable
fun MessagePreview(body: String, maxLines: Int = 6) {
    Text(
        body.trim(),
        style = MaterialTheme.typography.bodySmall, color = C.ink2, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(C.surface2).padding(12.dp),
    )
}

/** "Marked not a payment · Undo" above the bottom bar for a few seconds. */
@Composable
fun UndoBar(label: String?, onUndo: () -> Unit, onTimeout: () -> Unit, modifier: Modifier = Modifier) {
    var shown by remember { mutableStateOf(label) }
    if (label != null) shown = label
    LaunchedEffect(label) {
        if (label != null) {
            delay(6_000)
            onTimeout()
        }
    }
    AnimatedVisibility(
        visible = label != null, modifier = modifier,
        enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(MaterialTheme.shapes.large)
                .background(C.ink).padding(start = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(shown.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = C.background, modifier = Modifier.weight(1f))
            Text(
                "Undo", style = MaterialTheme.typography.labelLarge, color = C.background,
                modifier = Modifier.clip(MaterialTheme.shapes.small).clickable(onClick = onUndo).padding(horizontal = 16.dp, vertical = 14.dp),
            )
        }
    }
}
