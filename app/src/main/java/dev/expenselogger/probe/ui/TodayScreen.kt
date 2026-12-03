package dev.expenselogger.probe.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.unit.sp
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.expenselogger.probe.insights.Report
import dev.expenselogger.probe.ledger.Category
import dev.expenselogger.probe.ledger.Payment
import dev.expenselogger.probe.parser.NotSpendingReason
import dev.expenselogger.probe.util.money
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateFmt = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault())

/** What Today can ask for. Defaults do nothing, so screenshots need no ViewModel. */
class TodayActions(
    val nav: (Tab) -> Unit = {},
    val allowSms: () -> Unit = {},
    val categorize: (String, String?, Boolean) -> Unit = { _, _, _ -> },
    val setWorth: (String, Boolean?) -> Unit = { _, _ -> },
    val setNote: (String, String?) -> Unit = { _, _ -> },
    val addCash: (Double, String?, String?) -> Unit = { _, _, _ -> },
    val deleteCash: (String) -> Unit = {},
    val notSpending: (String, NotSpendingReason, Boolean) -> Unit = { _, _, _ -> },
    /** Hero tapped: open Settings -> Budget. */
    val editBudget: () -> Unit = {},
)

@Composable
fun TodayScreen(s: UiState, vm: ProbeViewModel, pad: PaddingValues, nav: (Tab) -> Unit, perms: PermissionActions, onEditBudget: () -> Unit = {}) {
    TodayContent(
        s, pad,
        TodayActions(
            nav = nav, allowSms = perms.requestSms,
            categorize = vm::categorize, setWorth = vm::setWorth, setNote = vm::setNote,
            addCash = { a, p, c -> vm.addCash(a, p, c) }, deleteCash = vm::deleteCash,
            notSpending = vm::notSpending, editBudget = onEditBudget,
        ),
    )
}

/**
 * One screen, no scrolling needed on a normal phone: the number for today, what it does to
 * tomorrow, the one action (review), and today's payments.
 */
@Composable
fun TodayContent(
    s: UiState,
    pad: PaddingValues,
    a: TodayActions,
    today: LocalDate = s.report?.today ?: LocalDate.now(),
    initialDay: LocalDate = today,
) {
    var open by remember { mutableStateOf<String?>(null) }
    var addingCash by rememberSaveable { mutableStateOf(false) }
    // Day shown in the list; tapping a bar in the 7-day strip changes it. The hero stays on today.
    var selectedEpoch by rememberSaveable { mutableStateOf(initialDay.toEpochDay()) }
    val selected = LocalDate.ofEpochDay(selectedEpoch).takeIf { !it.isAfter(today) && !it.isBefore(today.minusDays(6)) } ?: today
    var showAll by rememberSaveable(selectedEpoch) { mutableStateOf(false) }
    val r = s.report
    val todays = s.payments.filter { localDate(it.timeMillis) == today }.sortedByDescending { it.timeMillis }
    val dayList = if (selected == today) todays else s.payments.filter { localDate(it.timeMillis) == selected }.sortedByDescending { it.timeMillis }

    Column(Modifier.fillMaxSize().padding(pad)) {
        // Reading area (top). Everything you tap regularly is in the dock below.
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            when {
                !s.hasSms -> EmptyState("", "Allow reading bank SMS", "Payments are read from your bank SMS. Nothing leaves this phone.") {
                    PrimaryButton("Allow SMS access", onClick = a.allowSms)
                }
                r == null -> EmptyState(
                    "", if (s.scanning) "Reading your bank SMS…" else "No payments yet",
                    if (s.scanning) "This takes a few seconds." else "Check Settings → Accounts & SIMs.",
                )
                else -> {
                    Spacer(Modifier.height(4.dp))
                    Text(today.format(dateFmt), style = MaterialTheme.typography.labelMedium, color = C.ink2)
                    Spacer(Modifier.height(8.dp))
                    Hero(r, onClick = a.editBudget)
                    Spacer(Modifier.height(14.dp))
                    WeekStrip(r, selected) { d -> selectedEpoch = (if (d == selected) today else d).toEpochDay() }
                    Spacer(Modifier.height(10.dp))
                    DayHeader(selected, today, dayList, onBackToToday = { selectedEpoch = today.toEpochDay() })
                    Hairline()
                    if (dayList.isEmpty()) {
                        Text(
                            if (selected == today) "Nothing spent today." else "Nothing spent that day.",
                            style = MaterialTheme.typography.bodyMedium, color = C.ink2, modifier = Modifier.padding(vertical = 16.dp),
                        )
                    } else {
                        val shown = if (showAll) dayList else dayList.take(3)
                        shown.forEachIndexed { i, p ->
                            if (i > 0) Hairline()
                            // The header names the day, so rows show just the time.
                            PaymentRow(p, s.categories, onClick = { open = p.id }, today = selected)
                        }
                        if (dayList.size > shown.size) {
                            TextButton(onClick = { showAll = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                                Text("Show ${dayList.size - shown.size} more")
                                Icon(Icons.Filled.KeyboardArrowDown, null, Modifier.size(ButtonDefaults.IconSize))
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
        if (s.hasSms && r != null) Dock(s, todays, today, onReview = { a.nav(Tab.REVIEW) }, onCash = { addingCash = true })
    }

    s.payments.firstOrNull { it.id == open }?.let { p ->
        PaymentDetails(
            p, s, onDismiss = { open = null },
            onCategorize = { c, rem -> a.categorize(p.id, c, rem) },
            onWorth = { a.setWorth(p.id, it) }, onNote = { a.setNote(p.id, it) }, onDeleteCash = { a.deleteCash(p.id) },
            onNotSpending = { reason, always -> a.notSpending(p.id, reason, always) },
        )
    }
    if (addingCash) CashSheet(s.categories, onDismiss = { addingCash = false }) { amt, who, cat -> a.addCash(amt, who, cat); addingCash = false }
}

private fun todayLevel(r: Report): StatusLevel? {
    val limit = r.dailyAllowance ?: return null
    return when {
        r.spentToday > limit -> StatusLevel.CRITICAL
        r.spentToday > limit * 0.8 -> StatusLevel.WARNING
        else -> StatusLevel.GOOD
    }
}

/**
 * The one-glance card: tinted by today's state (green fine / amber close / red over), with a
 * status chip, the number, a bar, and what today does to tomorrow.
 */
@Composable
private fun Hero(r: Report, onClick: () -> Unit = {}) {
    val limit = r.dailyAllowance
    val left = r.leftToday
    val level = todayLevel(r)
    val shape = MaterialTheme.shapes.extraLarge
    Column(
        Modifier.fillMaxWidth().clip(shape).background(if (level != null) statusSoft(level) else C.surface)
            .clickable(onClickLabel = "Edit budget", onClick = onClick)
            .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 14.dp),
    ) {
        if (limit == null || left == null || level == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label("Spent today")
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onClick) { Text("Set budget") }
            }
            HeroNumber(money(r.spentToday), C.ink, maxSize = 48.sp)
            Spacer(Modifier.height(6.dp))
            Text("Set a monthly budget to get a daily limit.", style = MaterialTheme.typography.bodyMedium, color = C.ink2, modifier = Modifier.padding(end = 12.dp))
            return@Column
        }
        val over = left < 0
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusChip(
                level,
                when (level) {
                    StatusLevel.GOOD -> "On track today"
                    StatusLevel.WARNING -> "Close to today's limit"
                    StatusLevel.CRITICAL -> "Over today's limit"
                },
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onClick) {
                Icon(Icons.Outlined.Edit, null, Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text("Edit")
            }
        }
        Column(Modifier.padding(end = 12.dp)) {
        Text(if (over) "Over by" else "Left for today", style = MaterialTheme.typography.labelMedium, color = C.ink2)
        HeroNumber(money(if (over) -left else left), if (over) C.criticalText else C.ink, maxSize = 48.sp)
        Spacer(Modifier.height(8.dp))
        ThinProgress(
            fraction = if (limit <= 0) 1f else (r.spentToday / limit).toFloat(),
            color = statusColor(level),
            height = 8.dp,
        )
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            Text("Spent ${money(r.spentToday)}", style = MaterialTheme.typography.bodyMedium.merge(Tnum), color = C.ink2, modifier = Modifier.weight(1f))
            Text("Limit ${money(limit)}", style = MaterialTheme.typography.bodyMedium.merge(Tnum), color = C.ink2)
        }
        val tomorrow = r.tomorrowAllowance
        if (tomorrow != null) {
            Spacer(Modifier.height(10.dp))
            Hairline()
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Tomorrow's limit", style = MaterialTheme.typography.bodyMedium, color = C.ink2, modifier = Modifier.weight(1f))
                val dropped = tomorrow < limit - 0.5
                if (dropped) Text("▼ ", style = MaterialTheme.typography.bodyMedium, color = C.criticalText)
                Text(
                    money(tomorrow), style = MaterialTheme.typography.titleMedium.merge(Tnum),
                    color = if (dropped) C.criticalText else C.ink,
                )
            }
        }
        }
    }
}

/**
 * Last 7 days as bars against the even daily share (dashed line). Over-share days are red
 * and counted in the label, so the pattern reads at a glance.
 */
@Composable
private fun WeekStrip(r: Report, selected: LocalDate, onSelect: (LocalDate) -> Unit) {
    val budget = r.settings.monthlyBudget
    val share = budget?.let { it / r.period.days }
    val days = (6 downTo 0).map { r.today.minusDays(it.toLong()) }
    val values = days.map { r.daily[it] ?: 0.0 }
    val over = if (share == null) 0 else values.count { it > share }
    val top = maxOf(values.maxOrNull() ?: 0.0, share ?: 0.0).takeIf { it > 0 } ?: 1.0
    val critical = C.critical
    val normal = C.ink2
    val todayInk = C.ink
    val lineInk = C.ink2
    val selIdx = days.indexOf(selected)
    val dimOthers = selected != r.today
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Last 7 days", maxLines = 1, style = MaterialTheme.typography.labelMedium, color = C.ink2, modifier = Modifier.weight(1f))
            if (share != null) {
                if (over > 0) { Dot(C.critical, 7.dp); Spacer(Modifier.width(6.dp)) }
                Text(
                    if (over == 0) "All under daily share" else "$over over daily share",
                    style = MaterialTheme.typography.labelMedium, color = if (over > 0) C.criticalText else C.goodText,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
      Box(Modifier.fillMaxWidth()) {
       Column(Modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(44.dp)) {
            val n = days.size
            val gap = 8.dp.toPx()
            val w = (size.width - gap * (n - 1)) / n
            values.forEachIndexed { i, v ->
                val h = (v / top * size.height).toFloat().coerceAtLeast(if (v > 0) 3.dp.toPx() else 1.dp.toPx())
                val color = when {
                    share != null && v > share -> critical
                    i == n - 1 -> todayInk
                    else -> normal
                }
                // When another day is picked, fade the rest so the picked bar stands out.
                val a = if (dimOthers && i != selIdx) 0.3f else 1f
                drawRoundRect(color.copy(alpha = color.alpha * a), Offset(i * (w + gap), size.height - h), Size(w, h), CornerRadius(3.dp.toPx()))
            }
            share?.let {
                val y = size.height - (it / top * size.height).toFloat()
                drawLine(lineInk, Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth()) {
            days.forEachIndexed { i, d ->
                val isSel = i == selIdx
                Text(
                    if (i == days.size - 1) "Today" else d.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, Locale.getDefault()),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isSel) FontWeight.Bold else null,
                    color = if (isSel) MaterialTheme.colorScheme.onSecondaryContainer else C.ink2,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).padding(horizontal = 2.dp)
                        .then(if (isSel) Modifier.background(MaterialTheme.colorScheme.secondaryContainer, CircleShape) else Modifier)
                        .padding(vertical = 5.dp),
                )
            }
        }
       }
        // Tap targets: the whole column of each day (bar + label), not just the thin bar.
        Row(Modifier.matchParentSize()) {
            days.forEach { d ->
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(MaterialTheme.shapes.small).clickable { onSelect(d) }
                        .semantics { contentDescription = "Show payments for ${d.format(dayHeaderFmt)}" },
                )
            }
        }
      }
    }
}

private val dayHeaderFmt = DateTimeFormatter.ofPattern("EEEE, d MMM", Locale.getDefault())

/** "Today's payments · 9" or "Saturday, 12 Dec · 5 · ₹3,400" with a way back to today. */
@Composable
private fun DayHeader(day: LocalDate, today: LocalDate, list: List<Payment>, onBackToToday: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        val title = when (day) {
            today -> "Today's payments"
            today.minusDays(1) -> "Yesterday"
            else -> day.format(dayHeaderFmt)
        }
        val total = list.sumOf { it.amount }
        Text(
            title + (if (list.isNotEmpty()) " · ${list.size}" else "") + (if (day != today && list.isNotEmpty()) " · ${money(total)}" else ""),
            style = MaterialTheme.typography.labelMedium, color = if (day == today) C.ink2 else C.ink,
            modifier = Modifier.weight(1f),
        )
        if (day != today) {
            TextButton(onClick = onBackToToday) { Text("Back to today") }
        }
    }
}

/**
 * Thumb-zone dock: the day's one action (review) and adding cash. Sits above the bottom bar,
 * so both are reachable one-handed without scrolling.
 */
@Composable
private fun Dock(s: UiState, todays: List<Payment>, today: LocalDate, onReview: () -> Unit, onCash: () -> Unit) {
    val pending = reviewQueue(todays, today).size
    val reviewed = s.streaks?.reviewedToday == true
    val streak = s.streaks?.reviewDays ?: 0
    val streakText = if (streak >= 2) " · ${streak}-day streak" else ""
    Column(Modifier.fillMaxWidth().background(C.background).padding(horizontal = 20.dp).padding(top = 6.dp, bottom = 8.dp)) {
        when {
            pending > 0 -> Text(
                "$pending to rate · worth it or regret?$streakText",
                style = MaterialTheme.typography.bodySmall, color = C.ink2,
            )
            reviewed -> StatusMark(StatusLevel.GOOD, "Today reviewed$streakText")
            else -> Text("All rated · close the day$streakText", style = MaterialTheme.typography.bodySmall, color = C.ink2)
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!reviewed || pending > 0) {
                PrimaryButton(if (pending > 0) "Review today" else "Close the day", Modifier.weight(1f), icon = Icons.Outlined.RateReview, onClick = onReview)
                GhostButton("Cash", Modifier.width(124.dp), icon = Icons.Filled.Add, onClick = onCash)
            } else {
                GhostButton("Add cash spend", Modifier.weight(1f), icon = Icons.Filled.Add, onClick = onCash)
            }
        }
    }
}

/** Add a spend that never sends an SMS. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CashSheet(categories: List<Category>, onDismiss: () -> Unit, onAdd: (Double, String?, String?) -> Unit) {
    var amount by rememberSaveable { mutableStateOf("") }
    var who by rememberSaveable { mutableStateOf("") }
    var cat by rememberSaveable { mutableStateOf<String?>(null) }
    val value = amount.toDoubleOrNull()?.takeIf { it > 0 }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = C.surface, shape = MaterialTheme.shapes.extraLarge,
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(bottom = 16.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Add cash spend", style = MaterialTheme.typography.titleLarge, color = C.ink)
            OutlinedTextField(
                amount, { v -> amount = v.filter { it.isDigit() || it == '.' } },
                label = { Text("Amount (₹)") }, singleLine = true, shape = MaterialTheme.shapes.medium,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                who, { who = it }, label = { Text("What or who (optional)") }, singleLine = true,
                shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth(),
            )
            Label("Category (optional)")
            CategoryGrid(categories, cat) { c -> cat = if (cat == c.id) null else c.id }
            PrimaryButton(value?.let { "Add ${money(it)}" } ?: "Add", enabled = value != null) {
                onAdd(value!!, who.trim().ifEmpty { null }, cat)
            }
        }
    }
}
