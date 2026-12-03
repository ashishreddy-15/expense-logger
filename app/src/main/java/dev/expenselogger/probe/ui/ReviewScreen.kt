package dev.expenselogger.probe.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.expenselogger.probe.insights.Insights
import dev.expenselogger.probe.ledger.CategorySource
import dev.expenselogger.probe.ledger.Payment
import dev.expenselogger.probe.ledger.PaymentSource
import dev.expenselogger.probe.parser.NotSpendingReason
import dev.expenselogger.probe.util.money
import java.time.LocalDate

class ReviewActions(
    val nav: (Tab) -> Unit = {},
    val categorize: (String, String?, Boolean) -> Unit = { _, _, _ -> },
    val setWorth: (String, Boolean?) -> Unit = { _, _ -> },
    val markReviewed: () -> Unit = {},
    val notSpending: (String, NotSpendingReason, Boolean) -> Unit = { _, _, _ -> },
)

@Composable
fun ReviewScreen(s: UiState, vm: ProbeViewModel, pad: PaddingValues, nav: (Tab) -> Unit) {
    ReviewContent(s, pad, ReviewActions(nav, vm::categorize, vm::setWorth, { vm.markReviewed() }, vm::notSpending))
}

/** Today's payments still to rate, newest first. Shared with Today's "Review" prompt. */
fun reviewQueue(payments: List<Payment>, today: LocalDate): List<Payment> =
    payments.filter { localDate(it.timeMillis) == today && !it.isRefund && it.worth == null }
        .sortedByDescending { it.timeMillis }

/**
 * The evening habit, ~20 seconds: one payment per screen, "Regret" or "Worth it" moves on.
 * Category is optional and pre-filled for payees you've sorted before.
 */
@Composable
fun ReviewContent(
    s: UiState,
    pad: PaddingValues,
    a: ReviewActions,
    today: LocalDate = s.report?.today ?: LocalDate.now(),
    initialHandled: Set<String> = emptySet(),
) {
    // Handled locally so the next card appears instantly; the ledger update follows.
    var handled by rememberSaveable { mutableStateOf(initialHandled.toList()) }
    val all = reviewQueue(s.payments, today)
    val queue = all.filter { it.id !in handled }
    val total = all.size + handled.count { id -> all.none { it.id == id } }
    val current = queue.firstOrNull()

    Column(Modifier.fillMaxSize().padding(pad)) {
        PageHeader("Review today", onBack = { a.nav(Tab.TODAY) })
        if (current == null) {
            Done(s, today, a)
            return@Column
        }
        Column(Modifier.padding(horizontal = 20.dp)) {
            val done = (total - queue.size).coerceAtLeast(0)
            Text("${done + 1} of $total", style = MaterialTheme.typography.labelMedium, color = C.ink2)
            Spacer(Modifier.height(6.dp))
            ThinProgress(if (total == 0) 0f else done.toFloat() / total, C.primary, height = 3.dp)
        }
        AnimatedContent(
            targetState = current,
            contentKey = { it.id },
            transitionSpec = { (slideInHorizontally { it / 4 } + fadeIn()) togetherWith fadeOut() },
            modifier = Modifier.weight(1f),
            label = "card",
        ) { p ->
            Card(p, s, today, a, onDone = { handled = handled + p.id })
        }
    }
}

@Composable
private fun Card(p: Payment, s: UiState, today: LocalDate, a: ReviewActions, onDone: () -> Unit) {
    val payeeKnown = p.payee != null && Insights.normalizePayee(p.payee) != Insights.UNKNOWN_PAYEE
    var asking by rememberSaveable(p.id) { mutableStateOf(false) }
    if (asking) NotSpendingSheet(p.payee, messageFor(s, p.id), onDismiss = { asking = false }) { reason, always ->
        a.notSpending(p.id, reason, always)
        asking = false
        onDone()
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        // Content sits at the bottom of the free space (thumb zone); scrolls only on small screens.
        BoxWithConstraints(Modifier.weight(1f)) {
          val minH = maxHeight
          Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = minH), verticalArrangement = Arrangement.Bottom) {
            HeroNumber(money(p.amount), C.ink)
            Spacer(Modifier.height(4.dp))
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryTile(p.categoryId, p.payee, size = 40.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(payeeTitle(p.payee), style = MaterialTheme.typography.titleLarge, color = C.ink)
                    Text(
                        listOfNotNull(whenLabel(p.timeMillis, today), p.account?.let { "a/c ··$it" }).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium, color = C.ink2,
                    )
                }
            }
            Spacer(Modifier.height(32.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label("Category · optional")
                if (p.categorySource == CategorySource.PAYEE_RULE) {
                    Text("  set from ${payeeTitle(p.payee)}", style = MaterialTheme.typography.labelMedium, color = C.ink3)
                }
            }
            Spacer(Modifier.height(10.dp))
            CategoryGrid(s.categories, p.categoryId) { c ->
                a.categorize(p.id, if (c.id == p.categoryId) null else c.id, payeeKnown)
            }
            Spacer(Modifier.height(16.dp))
          }
        }
        // Thumb zone: the question, Skip, and the two answers.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Was it worth it?", style = MaterialTheme.typography.titleMedium, color = C.ink, modifier = Modifier.weight(1f))
            if (p.source == PaymentSource.SMS) Text(
                "Not spending", style = MaterialTheme.typography.labelLarge, color = C.ink2,
                modifier = Modifier.clip(MaterialTheme.shapes.small).clickable { asking = true }.padding(horizontal = 14.dp, vertical = 14.dp),
            )
            Text(
                "Skip", style = MaterialTheme.typography.labelLarge, color = C.ink2,
                modifier = Modifier.clip(MaterialTheme.shapes.small).clickable(onClick = onDone).padding(horizontal = 14.dp, vertical = 14.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BigChoice("✕  Regret", C.criticalSoft, C.criticalText) { a.setWorth(p.id, false); onDone() }
            BigChoice("✓  Worth it", C.goodSoft, C.goodText) { a.setWorth(p.id, true); onDone() }
        }
    }
}

@Composable
private fun RowScope.BigChoice(label: String, fill: Color, ink: Color, onClick: () -> Unit) {
    val shape = MaterialTheme.shapes.large
    Box(
        Modifier.weight(1f).height(64.dp).clip(shape).background(fill).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium, color = ink)
    }
}

/** Summary once nothing is left: today's total, what was regretted, and close the day. */
@Composable
private fun Done(s: UiState, today: LocalDate, a: ReviewActions) {
    val todays = s.payments.filter { localDate(it.timeMillis) == today }
    val spent = todays.sumOf { it.amount }
    val regrets = todays.filter { it.worth == false && !it.isRefund }
    val reviewed = s.streaks?.reviewedToday == true
    val streak = s.streaks?.reviewDays ?: 0
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Column(Modifier.weight(1f)) {
            Spacer(Modifier.height(36.dp))
            Label("Spent today")
            HeroNumber(money(spent), C.ink)
            Text("${todays.size} payment${if (todays.size == 1) "" else "s"}", style = MaterialTheme.typography.bodyMedium, color = C.ink2)
            Spacer(Modifier.height(24.dp))
            Hairline()
            Spacer(Modifier.height(14.dp))
            if (regrets.isEmpty()) {
                StatusMark(StatusLevel.GOOD, "Nothing regretted today")
            } else {
                StatusMark(
                    StatusLevel.CRITICAL,
                    "Regretted ${money(regrets.sumOf { it.amount })} on ${regrets.size} payment${if (regrets.size == 1) "" else "s"}",
                    strong = true,
                )
            }
            s.report?.tomorrowAllowance?.let { t ->
                val dropped = s.report.dailyAllowance?.let { t < it - 0.5 } == true
                Spacer(Modifier.height(10.dp))
                StatusMark(
                    if (dropped) StatusLevel.CRITICAL else StatusLevel.GOOD,
                    if (dropped) "Tomorrow's limit drops to ${money(t)}" else "Tomorrow's limit ${money(t)}",
                )
            }
            Spacer(Modifier.height(14.dp))
            Hairline()
            Spacer(Modifier.height(14.dp))
            val next = if (reviewed) streak else streak + 1
            Text(
                if (reviewed) "Today is reviewed. $next-day streak." else "Close the day to make it a $next-day streak.",
                style = MaterialTheme.typography.bodyMedium, color = C.ink2,
            )
        }
        PrimaryButton(if (reviewed) "Back to Today" else "Done for today", Modifier.padding(bottom = 16.dp)) {
            if (!reviewed) a.markReviewed()
            a.nav(Tab.TODAY)
        }
    }
}
