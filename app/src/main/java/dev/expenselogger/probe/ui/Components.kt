package dev.expenselogger.probe.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Message
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.expenselogger.probe.insights.Insights
import dev.expenselogger.probe.ledger.Category
import dev.expenselogger.probe.ledger.CategorySource
import dev.expenselogger.probe.ledger.Payment
import dev.expenselogger.probe.ledger.PaymentSource
import dev.expenselogger.probe.util.money
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// =====================================================================================
// Shared building blocks on Material 3 (Material You). Screens use these so the app reads
// as one product. Visual grammar, so nothing is ambiguous on a touch screen:
//  - Actions are filled shapes: PrimaryButton (filled), GhostButton (tonal), with icons where useful.
//  - Tappable text is semibold ink and underlined (TextButton); grey text is never an action.
//  - Cards are containers; tappable rows end in a chevron or a switch.
// =====================================================================================

/**
 * Layout tokens: one value per job, used by every screen so nothing shifts between tabs.
 *  - [Gutter]: left/right margin of every screen, sheet and Settings page.
 *  - Corners: hero cards use MaterialTheme.shapes.extraLarge (28dp); every other card uses
 *    [AppCard]'s shapes.large (16dp); sheets keep the ModalBottomSheet default.
 */
object Dimens {
    val Gutter = 16.dp
    /** Space between two sections of a screen. */
    val SectionGap = 20.dp
}

/** Masked account / card number, the same everywhere: "··1234". */
fun maskAcct(last4: String) = "··$last4"

/** First letter or digit of a payee, for avatars ("*lity@ptybl" -> "L"); null if there is none. */
fun payeeInitial(p: String?): String? =
    payeeTitle(p).firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString()

/** "SWIGGY LIMITED" -> "Swiggy Limited"; short all-caps brands stay ("PVR"). Null -> "Unknown payee". */
fun payeeTitle(p: String?): String {
    val s = p?.trim().orEmpty()
    if (s.isEmpty()) return "Unknown payee"
    if ('@' in s) return s.lowercase()
    val common = setOf("PAY", "AND", "THE", "FOR", "LTD", "PVT", "BAR")
    return s.split(' ').filter { it.isNotEmpty() }.joinToString(" ") { w ->
        if (w.length <= 3 && w.all { it.isUpperCase() || it.isDigit() } && w.uppercase() !in common) w
        else w.lowercase().replaceFirstChar { it.titlecase(Locale.getDefault()) }
    }
}

fun localDate(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()

private val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
private val dayFmt = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault())

/** "9:41 PM" for today, "Yesterday, 9:41 PM", else "Mon, 7 Dec". */
fun whenLabel(millis: Long, today: LocalDate = LocalDate.now()): String {
    val z = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    return when (z.toLocalDate()) {
        today -> z.format(timeFmt)
        today.minusDays(1) -> "Yesterday, " + z.format(timeFmt)
        else -> z.format(dayFmt)
    }
}

fun greeting(hour: Int = java.time.LocalTime.now().hour) = when (hour) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    else -> "Good evening"
}

/** A faint, warm shadow under white cards (light mode). */
fun Modifier.cardLift(shape: androidx.compose.ui.graphics.Shape): Modifier =
    this.shadow(6.dp, shape, ambientColor = Color(0x2216150F), spotColor = Color(0x2216150F))

/** Material filled card: the basic container. Pass [onClick] only for cards that act as a button. */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: Dp = 16.dp,
    color: Color = C.surface,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = CardDefaults.cardColors(containerColor = color)
    val inner: @Composable ColumnScope.() -> Unit = {
        Column(Modifier.fillMaxWidth().padding(padding), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
    val shape = MaterialTheme.shapes.large
    // White cards on paper get a faint lift in light mode; dark mode separates by tone alone.
    val lift = if (!LocalDark.current && color == C.surface) Modifier.cardLift(shape) else Modifier
    if (onClick != null) Card(onClick = onClick, modifier = modifier.fillMaxWidth().then(lift), shape = shape, colors = colors, content = inner)
    else Card(modifier = modifier.fillMaxWidth().then(lift), shape = shape, colors = colors, content = inner)
}

/**
 * THE section heading, on every screen and Settings page: titleSmall in secondary ink.
 * (Never the accent colour: accent text means "tappable".) [trailing] holds an optional
 * status or action on the right. Adds no padding: the caller spaces sections.
 */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleSmall, color = C.ink2, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

/** A question the user answers right below it ("Any regret?"): titleMedium in ink. */
@Composable
fun Question(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = C.ink, modifier = modifier)
}

/** Title at the top of a bottom sheet. */
@Composable
fun SheetTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleLarge, color = C.ink, modifier = modifier)
}

/** Secondary figure (32sp, tabular): totals inside cards and sheets. The screen's main number is [HeroNumber]. */
@Composable
fun Figure(text: String, color: Color = C.ink, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.headlineLarge.merge(Tnum), color = color, modifier = modifier, maxLines = 1)
}

/** Trend arrow (Material icon, not a text glyph): up = spending more. */
@Composable
fun TrendIcon(up: Boolean, tint: Color, modifier: Modifier = Modifier) {
    Icon(if (up) Icons.Filled.ArrowDropUp else Icons.Filled.ArrowDropDown, null, modifier.size(20.dp), tint = tint)
}

@Composable
fun Hairline(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier, color = C.line)
}

@Composable
fun EmptyState(emoji: String, title: String, body: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (emoji.isNotEmpty()) {
            Text(emoji, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(10.dp))
        }
        Text(title, style = MaterialTheme.typography.titleMedium, color = C.ink, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = C.ink2, textAlign = TextAlign.Center)
        if (action != null) { Spacer(Modifier.height(16.dp)); action() }
    }
}

/** Small filled label (information, not a button). */
@Composable
fun Pill(text: String, modifier: Modifier = Modifier, fill: Color = C.surface2, ink: Color = C.ink2) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = ink,
        modifier = modifier.clip(MaterialTheme.shapes.small).background(fill).padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

/** Monochrome initial tile. (Category is accepted for API compatibility; not drawn.) */
@Composable
fun Avatar(category: Category?, payee: String?, size: Dp = 32.dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(C.surface2),
        contentAlignment = Alignment.Center,
    ) {
        Text(payeeTitle(payee).take(1), style = MaterialTheme.typography.labelLarge, color = C.ink2)
    }
}

/** Colour-free status mark: a filled dot plus label. Use with C.good / C.critical etc. */
@Composable
fun Dot(color: Color, size: Dp = 6.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}

@Composable
fun CategoryBadge(category: Category?, auto: Boolean = false, onClick: (() -> Unit)? = null) {
    val shape = MaterialTheme.shapes.small
    val m = Modifier.clip(shape).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    if (category == null) {
        Text("Uncategorised", style = MaterialTheme.typography.labelSmall, color = C.ink3, modifier = m)
    } else {
        Text(
            category.name + if (auto) " · auto" else "",
            style = MaterialTheme.typography.labelSmall, color = C.ink2, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = m,
        )
    }
}

/** Round category avatar: soft fill in the category's colour, payee initial. Uncategorised = neutral fill. */
@Composable
fun CategoryTile(categoryId: String?, payee: String?, size: Dp = 40.dp) {
    val c = categoryColor(categoryId)
    Box(
        Modifier.size(size).clip(CircleShape)
            .background(if (categoryId == null) C.surface2 else c.copy(alpha = if (LocalDark.current) 0.32f else 0.22f)),
        contentAlignment = Alignment.Center,
    ) {
        val ink = if (categoryId == null) C.ink2 else C.ink
        val initial = payeeInitial(payee)
        if (initial != null) Text(initial, style = MaterialTheme.typography.titleMedium, color = ink)
        else Icon(Icons.Outlined.Person, null, Modifier.size(size * 0.5f), tint = ink)
    }
}

/** Small filled pill: status shown by colour AND text. */
@Composable
fun TagPill(text: String, fill: Color, ink: Color) {
    Text(
        text, style = MaterialTheme.typography.labelSmall, color = ink,
        modifier = Modifier.clip(MaterialTheme.shapes.small).background(fill).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** One payment: category tile, payee / time · category, amount right-aligned in tabular figures. */
@Composable
fun PaymentRow(payment: Payment, categories: List<Category>, onClick: () -> Unit, today: LocalDate = LocalDate.now()) {
    val cat = categories.firstOrNull { it.id == payment.categoryId }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryTile(if (payment.isRefund) null else payment.categoryId, payment.payee)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(payeeTitle(payment.payee), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = C.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val meta = buildList {
                add(whenLabel(payment.timeMillis, today))
                if (payment.source == PaymentSource.CASH) add("cash")
                if (!payment.isRefund) add(cat?.name ?: "Uncategorised")
            }.joinToString(" · ")
            Text(meta, style = MaterialTheme.typography.bodySmall, color = C.ink2, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                if (payment.isRefund) "+" + money(-payment.amount) else money(payment.amount),
                style = MaterialTheme.typography.bodyMedium.merge(Tnum), fontWeight = FontWeight.Medium,
                color = if (payment.isRefund) C.goodText else C.ink,
            )
            when {
                payment.isRefund -> TagPill("Refund", C.goodSoft, C.goodText)
                payment.worth == false -> TagPill("Regret", C.criticalSoft, C.criticalText)
            }
        }
    }
}

/** Text-only category chips (wrap). Selected = accent outline on a soft accent fill. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryGrid(categories: List<Category>, selectedId: String?, onPick: (Category) -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        categories.filterNot { it.hidden }.forEach { c -> Chip(c.name, c.id == selectedId, dot = categoryColor(c.id)) { onPick(c) } }
    }
}

/** Material filter chip; [dot] shows a category colour, selected chips get a check. */
@Composable
fun Chip(label: String, selected: Boolean, dot: Color? = null, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = when {
            selected -> ({ Icon(Icons.Filled.Check, null, Modifier.size(FilterChipDefaults.IconSize)) })
            dot != null -> ({ Dot(dot, 8.dp) })
            else -> null
        },
    )
}

/**
 * The one verdict on a payment: Regret, on or off (a toggle button that fills red when on).
 * Turning it off records "no regret", so the payment isn't asked about again.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RegretToggle(regret: Boolean, onChange: (Boolean) -> Unit) {
    ToggleButton(
        checked = regret, onCheckedChange = onChange,
        shapes = ToggleButtonDefaults.shapesFor(BtnSize.SMALL.height),
        modifier = Modifier.heightIn(min = 48.dp),
        colors = ToggleButtonDefaults.colors(
            checkedContainerColor = C.criticalSoft, checkedContentColor = C.criticalText,
        ),
    ) {
        BtnContent(if (regret) "Regretted" else "Mark as regret", if (regret) Icons.Filled.Close else Icons.Outlined.ThumbDown, BtnSize.SMALL)
    }
}

/** One option of a [ConnectedChoice]; [checkedFill]/[checkedInk] override the accent (e.g. status colours). */
data class Choice<T>(val value: T, val label: String, val icon: ImageVector? = null, val checkedFill: Color? = null, val checkedInk: Color? = null)

/**
 * Single choice as an Expressive connected button group (replaces segmented buttons): the
 * buttons sit side by side, the checked one turns into a pill, and shapes morph on press.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun <T> ConnectedChoice(
    options: List<Choice<T>>,
    selected: T?,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    /** Visible height; the touch target stays at least 48dp. 32dp for a compact switch in a heading. */
    height: Dp = 48.dp,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        options.forEachIndexed { i, o ->
            val checked = o.value == selected
            ToggleButton(
                checked = checked,
                onCheckedChange = { onSelect(o.value) },
                modifier = Modifier.weight(1f).heightIn(min = height).semantics { role = Role.RadioButton },
                contentPadding = if (height < 40.dp) PaddingValues(horizontal = 12.dp) else ButtonDefaults.ContentPadding,
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                colors = ToggleButtonDefaults.colors(
                    checkedContainerColor = o.checkedFill ?: MaterialTheme.colorScheme.primary,
                    checkedContentColor = o.checkedInk ?: MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                if (o.icon != null && checked) {
                    Icon(o.icon, null, Modifier.size(ToggleButtonDefaults.IconSize))
                    Spacer(Modifier.width(ToggleButtonDefaults.IconSpacing))
                }
                Text(o.label, maxLines = 1)
            }
        }
    }
}

/**
 * Button sizes (Material 3 Expressive tokens). Every button in the app uses one of these, so
 * height, label, icon, padding and corner shape always match:
 *  - MEDIUM (56dp): the main actions of a screen (dock, answers, Save, sheet actions).
 *  - SMALL (40dp, 48dp touch target): inline actions inside rows, cards and banners.
 */
enum class BtnSize(val height: Dp) { SMALL(40.dp), MEDIUM(56.dp) }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun btnShapes(size: BtnSize) = when (size) {
    // Rounded rectangles rather than pills: calmer, and they read as solid buttons.
    BtnSize.MEDIUM -> androidx.compose.material3.ButtonShapes(RoundedCornerShape(18.dp), RoundedCornerShape(14.dp))
    BtnSize.SMALL -> androidx.compose.material3.ButtonShapes(RoundedCornerShape(12.dp), RoundedCornerShape(10.dp))
}

fun btnPadding(size: BtnSize, icon: Boolean) = ButtonDefaults.contentPaddingFor(size.height, hasStartIcon = icon)

/** Icon + label sized for [size]. Shared by every button. */
@Composable
fun BtnContent(text: String, icon: ImageVector?, size: BtnSize, trailingIcon: ImageVector? = null, underline: Boolean = false) {
    if (icon != null) {
        Icon(icon, null, Modifier.size(ButtonDefaults.iconSizeFor(size.height)))
        Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(size.height)))
    }
    Text(
        text, maxLines = 1, overflow = TextOverflow.Ellipsis,
        style = (if (size == BtnSize.MEDIUM) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge)
            .let { if (underline) it.copy(textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline) else it },
    )
    if (trailingIcon != null) {
        Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(size.height)))
        Icon(trailingIcon, null, Modifier.size(ButtonDefaults.iconSizeFor(size.height)))
    }
}

/** Main action: filled button (full width by default); its shape morphs when pressed. */
@Composable
fun PrimaryButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    size: BtnSize = BtnSize.MEDIUM,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick, shapes = btnShapes(size), enabled = enabled,
        contentPadding = btnPadding(size, icon != null),
        modifier = modifier.fillMaxWidth().heightIn(min = size.height),
    ) { BtnContent(text, icon, size) }
}

/** Secondary action: tonal button (a soft filled shape, so it reads as a button). */
@Composable
fun GhostButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    size: BtnSize = BtnSize.MEDIUM,
    onClick: () -> Unit,
) {
    FilledTonalButton(
        onClick = onClick, shapes = btnShapes(size), contentPadding = btnPadding(size, icon != null),
        modifier = modifier.heightIn(min = size.height),
    ) { BtnContent(text, icon, size) }
}

/**
 * Low-emphasis action: semibold ink text, underlined (+ optional icons). Underline is what marks
 * text as tappable in this theme. Never grey: grey text is not tappable.
 */
@Composable
fun LinkButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    color: Color = C.ink,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick, shapes = btnShapes(BtnSize.SMALL), modifier = modifier.heightIn(min = 48.dp),
        colors = ButtonDefaults.textButtonColors(contentColor = color),
    ) { BtnContent(text, icon, BtnSize.SMALL, trailingIcon, underline = true) }
}

/**
 * Thin progress bar. [fraction] fills in [color]; [tick] (0..1) marks a reference such as
 * "where even spending would be today".
 */
@Composable
fun ThinProgress(fraction: Float, color: Color, modifier: Modifier = Modifier, tick: Float? = null, height: Dp = 4.dp) {
    val track = C.surface2
    val ink = C.ink
    val bg = C.background
    Canvas(modifier.fillMaxWidth().height(height + 6.dp)) {
        val h = height.toPx()
        val top = (size.height - h) / 2
        val r = CornerRadius(h / 2)
        drawRoundRect(track, Offset(0f, top), Size(size.width, h), r)
        val w = size.width * fraction.coerceIn(0f, 1f)
        if (w > 0f) drawRoundRect(color, Offset(0f, top), Size(maxOf(w, h), h), r)
        tick?.let {
            val x = size.width * it.coerceIn(0f, 1f)
            drawRect(bg, Offset(x - 2.dp.toPx(), 0f), Size(4.dp.toPx(), size.height))
            drawRect(ink, Offset(x - 1.dp.toPx(), 0f), Size(2.dp.toPx(), size.height))
        }
    }
}

/**
 * Bottom sheet to edit one payment: worth it, category (with "remember for this payee"),
 * note, and delete for cash entries.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaymentSheet(
    payment: Payment,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onCategorize: (categoryId: String?, rememberPayee: Boolean) -> Unit,
    onWorth: (Boolean?) -> Unit,
    onNote: (String?) -> Unit,
    onDeleteCash: () -> Unit,
    /** The SMS this payment came from, shown on request. */
    message: String? = null,
    /** Opens "Why isn't this spending?"; null hides the action (cash, refunds). */
    onNotSpending: (() -> Unit)? = null,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showMessage by remember { mutableStateOf(false) }
    var remember by remember { mutableStateOf(payment.payee != null && Insights.normalizePayee(payment.payee) != Insights.UNKNOWN_PAYEE) }
    var editingNote by remember { mutableStateOf(false) }
    if (editingNote) NoteDialog(payment.note.orEmpty(), onDismiss = { editingNote = false }) { onNote(it.trim().ifEmpty { null }); editingNote = false }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
    ) {
        // Scrolls on small screens. No text field here: see NoteDialog.
        Column(
            Modifier.verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.Gutter).padding(bottom = 16.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (payment.isRefund) "+" + money(-payment.amount) else money(payment.amount),
                    style = MaterialTheme.typography.headlineLarge.merge(Tnum), color = C.ink,
                )
                Text("${payeeTitle(payment.payee)} · ${whenLabel(payment.timeMillis)}", style = MaterialTheme.typography.bodyMedium, color = C.ink2)
            }
            if (!payment.isRefund) {
                RegretToggle(payment.worth == false) { regret -> onWorth(if (regret) false else true) }
            }
            Label("Category")
            CategoryGrid(categories, payment.categoryId) { c -> onCategorize(if (c.id == payment.categoryId) null else c.id, remember) }
            if (payment.payee != null && payment.categorySource == CategorySource.PAYEE_RULE) {
                Text("Set automatically from ${payeeTitle(payment.payee)}", style = MaterialTheme.typography.bodySmall, color = C.ink3)
            }
            if (payment.payee != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Use for all ${payeeTitle(payment.payee)} payments", style = MaterialTheme.typography.bodyMedium, color = C.ink, modifier = Modifier.weight(1f))
                    Switch(checked = remember, onCheckedChange = { remember = it })
                }
            }
            // The note opens its own small dialog, so the keyboard never squeezes this sheet.
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(MaterialTheme.shapes.medium)
                    .border(1.dp, C.line, MaterialTheme.shapes.medium).clickable { editingNote = true }.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    payment.note?.takeIf { it.isNotBlank() } ?: "Add a note",
                    style = MaterialTheme.typography.bodyMedium, color = if (payment.note.isNullOrBlank()) C.ink3 else C.ink,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                Text("Edit", style = MaterialTheme.typography.labelLarge.copy(textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline), color = C.ink)
            }
            if (message != null) {
                if (showMessage) MessagePreview(message, maxLines = 12)
                else LinkButton("Show the SMS", icon = Icons.AutoMirrored.Outlined.Message) { showMessage = true }
            }
            // Thumb zone: the "this is wrong" actions sit last.
            if (onNotSpending != null) {
                GhostButton("Not spending…", Modifier.fillMaxWidth(), icon = Icons.Outlined.Block, onClick = onNotSpending)
            }
            if (payment.source == PaymentSource.CASH) {
                LinkButton("Delete cash entry", icon = Icons.Outlined.Delete, color = MaterialTheme.colorScheme.error) { onDeleteCash(); onDismiss() }
            }
        }
    }
}

/** The big number. Shrinks to fit the width (narrow screens, large font settings) instead of wrapping. */
@Composable
fun HeroNumber(text: String, color: Color, modifier: Modifier = Modifier, maxSize: TextUnit = 56.sp) {
    val base = MaterialTheme.typography.displayLarge.merge(Tnum)
    BasicText(
        text,
        modifier = modifier,
        style = base.copy(color = color, fontSize = maxSize, lineHeight = maxSize * 1.08f, letterSpacing = (-0.03).em),
        maxLines = 1,
        softWrap = false,
        autoSize = TextAutoSize.StepBased(minFontSize = 28.sp, maxFontSize = maxSize, stepSize = 2.sp),
    )
}

@Composable
fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = C.ink2)
}

/** Ring progress (kept for compatibility). */
@Composable
fun ProgressRing(fraction: Float, color: Color, track: Color, modifier: Modifier = Modifier, stroke: Dp = 6.dp, content: @Composable () -> Unit = {}) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val sw = stroke.toPx()
            val tl = Offset(sw / 2, sw / 2)
            val arc = Size(size.width - sw, size.height - sw)
            drawArc(track, -90f, 360f, false, tl, arc, style = Stroke(sw))
            drawArc(color, -90f, 360f * fraction.coerceIn(0f, 1f), false, tl, arc, style = Stroke(sw, cap = StrokeCap.Round))
        }
        content()
    }
}

@Composable
fun KeyValue(label: String, value: String, valueColor: Color = C.ink) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = C.ink2, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium.merge(Tnum), fontWeight = FontWeight.Medium, color = valueColor)
    }
}

enum class StatusLevel { GOOD, WARNING, CRITICAL }

/** Status is never colour alone: a small coloured dot plus a text label in ink. */
@Composable
fun StatusMark(level: StatusLevel, label: String, modifier: Modifier = Modifier, strong: Boolean = false) {
    val color = when (level) {
        StatusLevel.GOOD -> C.good
        StatusLevel.WARNING -> C.warning
        StatusLevel.CRITICAL -> C.critical
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Dot(color, 7.dp)
        Spacer(Modifier.width(8.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (strong) FontWeight.Medium else null,
            color = C.ink,
        )
    }
}


/** One-field dialog for a payment note. Dialogs move up with the keyboard on their own, smoothly. */
@Composable
fun NoteDialog(initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Note") },
        text = {
            OutlinedTextField(
                text, { text = it }, singleLine = true, placeholder = { Text("e.g. Uber bike to office") },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onSave(text) }),
            )
        },
        confirmButton = { TextButton(onClick = { onSave(text) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
    LaunchedEffect(Unit) { focus.requestFocus() }
}

/** Status chip: soft fill + glyph + label. Never colour alone. */
@Composable
fun StatusChip(level: StatusLevel, label: String) {
    val (fill, ink, glyph) = when (level) {
        StatusLevel.GOOD -> Triple(C.good, C.goodText, Icons.Filled.Check)
        StatusLevel.WARNING -> Triple(C.warning, C.ink, Icons.Filled.PriorityHigh)
        StatusLevel.CRITICAL -> Triple(C.critical, C.criticalText, Icons.Filled.Close)
    }
    Row(
        Modifier.clip(CircleShape).background(fill.copy(alpha = if (LocalDark.current) 0.22f else 0.14f)).padding(start = 4.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(18.dp).clip(CircleShape).background(fill), contentAlignment = Alignment.Center) {
            Icon(glyph, null, Modifier.size(14.dp), tint = if (level == StatusLevel.WARNING) Color(0xFF1A1A1A) else Color.White)
        }
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = ink)
    }
}

/** Soft background for a status (the hero cards). */
@Composable
fun statusSoft(level: StatusLevel): Color = when (level) {
    StatusLevel.GOOD -> C.goodSoft
    StatusLevel.WARNING -> C.warningSoft
    StatusLevel.CRITICAL -> C.criticalSoft
}

@Composable
fun statusColor(level: StatusLevel): Color = when (level) {
    StatusLevel.GOOD -> C.good
    StatusLevel.WARNING -> C.warning
    StatusLevel.CRITICAL -> C.critical
}
