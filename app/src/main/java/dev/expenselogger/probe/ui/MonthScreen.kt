package dev.expenselogger.probe.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.foundation.layout.size
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.expenselogger.probe.insights.CategoryReport
import dev.expenselogger.probe.insights.Insights
import dev.expenselogger.probe.insights.PaceStatus
import dev.expenselogger.probe.insights.Report
import dev.expenselogger.probe.ledger.Payment
import dev.expenselogger.probe.parser.NotSpendingReason
import dev.expenselogger.probe.util.money
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

class MonthActions(
    val nav: (Tab) -> Unit = {},
    val categorize: (String, String?, Boolean) -> Unit = { _, _, _ -> },
    val setWorth: (String, Boolean?) -> Unit = { _, _ -> },
    val setNote: (String, String?) -> Unit = { _, _ -> },
    val deleteCash: (String) -> Unit = {},
    val notSpending: (String, NotSpendingReason, Boolean) -> Unit = { _, _, _ -> },
)

@Composable
fun MonthScreen(s: UiState, vm: ProbeViewModel, pad: PaddingValues, nav: (Tab) -> Unit) {
    MonthContent(s, pad, MonthActions(nav, vm::categorize, vm::setWorth, vm::setNote, vm::deleteCash, vm::notSpending))
}

/** Sentinel for the full Regrets list in the category sheet. */
private const val REGRETS = "__regrets__"

/** Sentinel for the "Uncategorised" group in the category sheet. */
private const val UNSORTED = "__unsorted__"

/** The month at a glance: are you on pace (colour), where it went, what you regretted. */
@Composable
fun MonthContent(s: UiState, pad: PaddingValues, a: MonthActions) {
    val r = s.report
    val cr = s.categoryReport
    var sheet by remember { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = Dimens.Gutter)) {
        if (r == null) {
            EmptyState("", "No payments yet", "Your month appears here once bank SMS are read.")
            return@Column
        }
        val inPeriod = s.payments.filter { localDate(it.timeMillis) in r.period }
        TopLine(periodLabel(r))
        PaceCard(r)
        Spacer(Modifier.height(14.dp))
        if (cr != null && cr.stats.any { it.total > 0 }) {
            WhereItWent(cr) { sheet = it }
            Spacer(Modifier.height(14.dp))
        }
        Regrets(inPeriod, r, onSeeAll = { sheet = REGRETS }) { open = it }
        Spacer(Modifier.height(8.dp))

        sheet?.let { id ->
            val title = when (id) {
                UNSORTED -> "Uncategorised"
                REGRETS -> "Regrets"
                else -> s.categories.firstOrNull { it.id == id }?.name ?: ""
            }
            val list = inPeriod.filter {
                when (id) {
                    UNSORTED -> it.categoryId == null && !it.isRefund
                    REGRETS -> it.worth == false && !it.isRefund
                    else -> it.categoryId == id
                }
            }.sortedByDescending { it.timeMillis }
            if (open == null) CategorySheet(title, list, s, r.today, onDismiss = { sheet = null }, onOpen = { open = it })
        }
    }
    s.payments.firstOrNull { it.id == open }?.let { p ->
        PaymentDetails(
            p, s, onDismiss = { open = null },
            onCategorize = { c, rem -> a.categorize(p.id, c, rem) },
            onWorth = { a.setWorth(p.id, it) }, onNote = { a.setNote(p.id, it) }, onDeleteCash = { a.deleteCash(p.id) },
            onNotSpending = { reason, always -> a.notSpending(p.id, reason, always) },
        )
    }
}

private val endFmt = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
private val monthFmt = DateTimeFormatter.ofPattern("MMMM", Locale.getDefault())

private fun periodLabel(r: Report): String {
    val p = r.period
    val lastDay: LocalDate = p.endExclusive.minusDays(1)
    val name = if (p.start.dayOfMonth == 1) p.start.format(monthFmt) else "${p.start.format(endFmt)} – ${lastDay.format(endFmt)}"
    return "$name · day ${p.indexOf(r.today) + 1} of ${p.days}"
}

/** Tinted by pace: green on track, red when spending faster than the budget allows. */
@Composable
private fun PaceCard(r: Report) {
    val p = r.period
    val dayNo = p.indexOf(r.today) + 1
    val budget = r.settings.monthlyBudget
    val lastDay: LocalDate = p.endExclusive.minusDays(1)
    val pace = r.pace
    val level = when {
        budget == null || pace == null -> null
        pace.status == PaceStatus.ON_TRACK -> StatusLevel.GOOD
        else -> StatusLevel.CRITICAL
    }
    val shape = MaterialTheme.shapes.extraLarge
    Column(
        Modifier.fillMaxWidth().clip(shape).background(if (level != null) statusSoft(level) else C.surface)
            .padding(16.dp),
    ) {
        if (level != null) {
            StatusChip(level, if (level == StatusLevel.GOOD) "On track" else "Spending too fast")
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            HeroNumber(money(r.spentPeriod), C.ink, Modifier.weight(1f, fill = false))
            if (budget != null) {
                Spacer(Modifier.width(8.dp))
                Text("of ${money(budget)}", style = MaterialTheme.typography.bodyLarge.merge(Tnum), color = C.ink2, modifier = Modifier.padding(bottom = 10.dp))
            }
        }
        if (budget != null && level != null && pace != null) {
            Spacer(Modifier.height(8.dp))
            ThinProgress((r.spentPeriod / budget).toFloat(), statusColor(level), tick = dayNo.toFloat() / p.days, height = 8.dp)
            Spacer(Modifier.height(6.dp))
            Text(
                if (pace.status == PaceStatus.ON_TRACK) "${money(-pace.aheadBy)} under even pace (the tick)"
                else "${money(pace.aheadBy)} past even pace (the tick)",
                style = MaterialTheme.typography.bodySmall, color = C.ink2,
            )
        }
        Spacer(Modifier.height(14.dp))
        Hairline()
        r.projected?.let { proj ->
            val over = budget != null && proj > budget
            ListLine("By ${lastDay.format(endFmt)} at this pace", null, money(proj), valueColor = if (over) C.criticalText else C.ink, trendUp = if (over) true else null)
        }
        if (r.lastPeriodBySameDay > 0) {
            val pct = ((r.spentPeriod / r.lastPeriodBySameDay - 1) * 100).roundToInt()
            val change = when {
                pct > 0 -> "$pct%"
                pct < 0 -> "${-pct}%"
                else -> "same"
            }
            ListLine("Last month by day $dayNo", change, money(r.lastPeriodBySameDay), metaColor = if (pct > 0) C.criticalText else C.goodText, metaTrendUp = if (pct == 0) null else pct > 0)
        }
    }
}

/** One stacked bar in category colours + a compact legend list; tap a row for its payments. */
@Composable
private fun WhereItWent(cr: CategoryReport, onOpen: (String) -> Unit) {
    val stats = cr.stats.filter { it.total > 0 }
    val total = stats.sumOf { it.total }
    if (total <= 0) return
    val sorted = stats.filter { it.category != null }.sortedByDescending { it.total }
    val unsorted = stats.firstOrNull { it.category == null }
    val segments: List<Pair<Color, Double>> = sorted.map { categoryColor(it.category!!.id) to it.total } +
        listOfNotNull(unsorted?.let { C.line to it.total })

    SectionTitle("Where it went")
    Spacer(Modifier.height(10.dp))
    Canvas(Modifier.fillMaxWidth().height(14.dp)) {
        var x = 0f
        val gap = 2.dp.toPx()
        segments.forEach { (c, v) ->
            val w = (v / total * size.width).toFloat()
            if (w > gap + 0.5f) drawRoundRect(c, Offset(x, 0f), Size(w - gap, size.height), CornerRadius(3.dp.toPx()))
            x += w
        }
    }
    Spacer(Modifier.height(6.dp))
    sorted.take(3).forEachIndexed { i, st ->
        if (i > 0) Hairline()
        val c = st.category!!
        val limit = c.monthlyLimit
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onOpen(c.id) }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Dot(categoryColor(c.id), 10.dp)
            Spacer(Modifier.width(10.dp))
            Text(c.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = C.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (limit != null) {
                val lvl = when {
                    st.total > limit -> StatusLevel.CRITICAL
                    st.total > limit * 0.8 -> StatusLevel.WARNING
                    else -> null
                }
                if (lvl != null) {
                    TagPill(if (lvl == StatusLevel.CRITICAL) "Over limit" else "Near limit", statusSoft(lvl), if (lvl == StatusLevel.CRITICAL) C.criticalText else C.ink)
                    Spacer(Modifier.width(8.dp))
                }
            }
            Text(
                money(st.total) + (limit?.let { " / ${money(it)}" } ?: ""),
                style = MaterialTheme.typography.bodyMedium.merge(Tnum), color = C.ink,
            )
            Spacer(Modifier.width(8.dp))
            Text("${(st.total / total * 100).roundToInt()}%", style = MaterialTheme.typography.bodySmall.merge(Tnum), color = C.ink2, modifier = Modifier.width(34.dp))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(20.dp), tint = C.ink2)
        }
    }
    if (unsorted != null) {
        Hairline()
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onOpen(UNSORTED) }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Dot(C.line, 10.dp)
            Spacer(Modifier.width(10.dp))
            Text("Uncategorised · ${unsorted.count}", style = MaterialTheme.typography.bodyMedium, color = C.ink2, modifier = Modifier.weight(1f))
            Text(money(unsorted.total), style = MaterialTheme.typography.bodyMedium.merge(Tnum), color = C.ink2)
            Spacer(Modifier.width(8.dp))
            Text("${(unsorted.total / total * 100).roundToInt()}%", style = MaterialTheme.typography.bodySmall.merge(Tnum), color = C.ink2, modifier = Modifier.width(34.dp))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(20.dp), tint = C.ink2)
        }
    }
}

/** What you marked "not worth it": the most direct list of things to cut. */
@Composable
private fun Regrets(inPeriod: List<Payment>, r: Report, onSeeAll: () -> Unit, onOpen: (String) -> Unit) {
    val regrets = inPeriod.filter { it.worth == false && !it.isRefund }
    val groups = regrets.groupBy { Insights.normalizePayee(it.payee) }
    val shape = MaterialTheme.shapes.extraLarge
    Column(
        Modifier.fillMaxWidth().clip(shape).background(if (regrets.isEmpty()) C.surface else C.criticalSoft)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        SectionTitle("Regrets")
        if (regrets.isEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(
                if (inPeriod.any { it.worth != null }) "Nothing marked as regret this month." else "Rate payments in the evening review to see what wasn't worth it.",
                style = MaterialTheme.typography.bodyMedium, color = C.ink2,
            )
            return@Column
        }
        val total = regrets.sumOf { it.amount }
        Spacer(Modifier.height(4.dp))
        // Only the top 2 payees fit below; "See all" opens every regret, so none is hidden without a cue.
        // It sits beside the total (same height as the 48dp link), so the card doesn't grow.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Figure(money(total), C.criticalText, Modifier.weight(1f))
            if (groups.size > 2) {
                LinkButton("See all ${regrets.size}", trailingIcon = Icons.AutoMirrored.Filled.KeyboardArrowRight, onClick = onSeeAll)
            }
        }
        Text(
            "on ${regrets.size} payment${if (regrets.size == 1) "" else "s"}" +
                (r.hourlyRate?.let { " · ${(total / it).roundToInt()} h of work" } ?: ""),
            style = MaterialTheme.typography.bodyMedium, color = C.ink2,
        )
        Spacer(Modifier.height(8.dp))
        groups
            .map { (_, ps) -> ps.first() to ps }
            .sortedByDescending { (_, ps) -> ps.sumOf { it.amount } }
            .take(2)
            .forEach { (first, ps) ->
                Hairline()
                val latest = ps.maxBy { it.timeMillis }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onOpen(latest.id) }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CategoryTile(first.categoryId, first.payee, size = 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(payeeTitle(first.payee), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = C.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (ps.size > 1) Text("${ps.size}×  ", style = MaterialTheme.typography.bodySmall, color = C.ink2)
                    Text(money(ps.sumOf { it.amount }), style = MaterialTheme.typography.bodyMedium.merge(Tnum), fontWeight = FontWeight.Medium, color = C.ink)
                }
            }
    }
}

@Composable
private fun ListLine(
    label: String,
    meta: String?,
    value: String,
    valueColor: Color = C.ink,
    metaColor: Color = C.ink2,
    trendUp: Boolean? = null,
    metaTrendUp: Boolean? = null,
) {
    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = C.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (meta != null) {
                Spacer(Modifier.width(8.dp))
                if (metaTrendUp != null) TrendIcon(metaTrendUp, metaColor)
                Text(meta, style = MaterialTheme.typography.labelMedium, color = metaColor)
            }
        }
        Spacer(Modifier.width(12.dp))
        if (trendUp != null) TrendIcon(trendUp, valueColor)
        Text(value, style = MaterialTheme.typography.bodyMedium.merge(Tnum), fontWeight = FontWeight.Medium, color = valueColor)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategorySheet(title: String, list: List<Payment>, s: UiState, today: LocalDate, onDismiss: () -> Unit, onOpen: (String) -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = C.surface,
    ) {
        Column(Modifier.padding(horizontal = Dimens.Gutter).padding(bottom = 16.dp).navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.Bottom) {
                SheetTitle(title, Modifier.weight(1f))
                Text(money(list.sumOf { it.amount }), style = MaterialTheme.typography.titleMedium.merge(Tnum), color = C.ink)
            }
            Spacer(Modifier.height(8.dp))
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Top) {
                list.forEachIndexed { i, p ->
                    if (i > 0) Hairline()
                    PaymentRow(p, s.categories, onClick = { onOpen(p.id) }, today = today)
                }
            }
        }
    }
}
