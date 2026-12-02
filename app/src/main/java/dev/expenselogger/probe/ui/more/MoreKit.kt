package dev.expenselogger.probe.ui.more

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.expenselogger.probe.ui.AppCard
import dev.expenselogger.probe.ui.C
import dev.expenselogger.probe.ui.Hairline
import dev.expenselogger.probe.ui.PageHeader
import dev.expenselogger.probe.ui.StatusLevel
import dev.expenselogger.probe.ui.StatusMark
import dev.expenselogger.probe.ui.Tnum

// =====================================================================================
// Settings building blocks, Linear-style: hairline cards of plain text rows, values in
// secondary ink, thin chevrons, colour only for status and the one accent action.
// =====================================================================================

/** List padding: the caller's insets plus 16dp gutters. */
@Composable
fun pagePadding(pad: PaddingValues): PaddingValues {
    val dir = LocalLayoutDirection.current
    return PaddingValues(
        start = pad.calculateStartPadding(dir) + 16.dp,
        end = pad.calculateEndPadding(dir) + 16.dp,
        top = pad.calculateTopPadding() + 4.dp,
        bottom = pad.calculateBottomPadding() + 32.dp,
    )
}

/**
 * A full page: fixed [PageHeader] (back + title), then a scrolling list with an optional
 * one-line [intro] and the [content].
 */
@Composable
fun SettingsPage(
    title: String,
    pad: PaddingValues,
    onBack: (() -> Unit)?,
    intro: String? = null,
    trailing: @Composable () -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().background(C.background)) {
        PageHeader(title, onBack, trailing)
        LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = pagePadding(pad)) {
            if (intro != null) item {
                Text(
                    intro, style = MaterialTheme.typography.bodyMedium, color = C.ink2,
                    modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 16.dp),
                )
            }
            content()
        }
    }
}

/** Thin right-pointing chevron for navigation rows. */
@Composable
fun Chevron(color: Color = C.ink3) {
    Canvas(Modifier.size(14.dp)) {
        val w = 1.5.dp.toPx()
        drawLine(color, Offset(size.width * 0.36f, size.height * 0.18f), Offset(size.width * 0.68f, size.height * 0.5f), w, StrokeCap.Round)
        drawLine(color, Offset(size.width * 0.68f, size.height * 0.5f), Offset(size.width * 0.36f, size.height * 0.82f), w, StrokeCap.Round)
    }
}

/** Small secondary-ink label above a group. */
@Composable
fun GroupLabel(text: String) {
    Text(
        text, style = MaterialTheme.typography.labelMedium, color = C.ink2,
        modifier = Modifier.padding(start = 4.dp, top = 24.dp, bottom = 8.dp),
    )
}

/** Vertical gap between two groups that have no label. */
@Composable
fun GroupGap() = Spacer(Modifier.height(20.dp))

/** A hairline card of rows: no inner padding, rows bring their own, dividers between. */
@Composable
fun RowsCard(content: @Composable ColumnScope.() -> Unit) {
    AppCard(padding = 0.dp) { Column(content = content) }
}

@Composable
fun RowDivider() = Hairline(Modifier.padding(start = 16.dp))

/**
 * Navigation row: title, current [value] in secondary ink (or a [status] mark), chevron.
 * 56dp+ tall; the whole row is the touch target.
 */
@Composable
fun SettingsRow(
    title: String,
    value: String?,
    onClick: (() -> Unit)?,
    status: Pair<StatusLevel, String>? = null,
    dimmed: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = if (dimmed) C.ink2 else C.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (value != null) Text(value, style = MaterialTheme.typography.bodyMedium.merge(Tnum), color = C.ink2, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (status != null) StatusMark(status.first, status.second)
        }
        Spacer(Modifier.width(12.dp))
        if (trailing != null) trailing() else if (onClick != null) Chevron()
    }
}

/** Title (+ optional one-line body) and a switch. The whole row toggles. */
@Composable
fun SwitchRow(title: String, body: String?, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .clickable(enabled = enabled, role = Role.Switch) { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = C.ink)
            if (body != null) Text(body, style = MaterialTheme.typography.bodyMedium, color = C.ink2)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled, colors = switchColors())
    }
}

@Composable
fun switchColors() = SwitchDefaults.colors(
    checkedTrackColor = C.primary, checkedThumbColor = C.onPrimary, checkedBorderColor = C.primary,
    uncheckedTrackColor = C.surface2, uncheckedBorderColor = C.ink3, uncheckedThumbColor = C.ink3,
)

/** Row with a checkbox on the left; the whole row toggles. */
@Composable
fun CheckRow(title: String, body: String?, checked: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Checkbox, onClick = onToggle)
            .padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked, onCheckedChange = null, modifier = Modifier.size(48.dp),
            colors = CheckboxDefaults.colors(checkedColor = C.primary, uncheckedColor = C.ink3, checkmarkColor = C.onPrimary),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = C.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (body != null) Text(body, style = MaterialTheme.typography.bodySmall, color = C.ink2)
        }
    }
}

/** Needs-attention box: hairline card, status mark, one short line, an optional action. */
@Composable
fun Callout(
    title: String,
    body: String?,
    level: StatusLevel = StatusLevel.WARNING,
    action: String? = null,
    onAction: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    AppCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StatusMark(level, title, strong = true)
                if (body != null) Text(body, style = MaterialTheme.typography.bodyMedium, color = C.ink2, modifier = Modifier.padding(start = 15.dp))
            }
            if (action != null) {
                Spacer(Modifier.width(12.dp))
                AccentButton(action, onAction)
            }
        }
    }
}

/** Compact accent button (48dp touch target) for inline actions. */
@Composable
fun AccentButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = MaterialTheme.shapes.medium
    Box(
        modifier.heightIn(min = 44.dp).clip(shape).background(C.primary).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.labelLarge, color = C.onPrimary) }
}

/** Compact outlined button for inline secondary actions. */
@Composable
fun OutlineButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, ink: Color = C.ink, enabled: Boolean = true) {
    val shape = MaterialTheme.shapes.medium
    Box(
        modifier.heightIn(min = 44.dp).clip(shape).border(1.dp, C.line, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.labelLarge, color = if (enabled) ink else C.ink3) }
}

/** One line of help under a card. */
@Composable
fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = C.ink2, modifier = modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp))
}

/**
 * Labelled text field: label above, hairline outline, optional hint below.
 * [numeric] filters to digits and '.', [prefix] shows e.g. "₹".
 */
@Composable
fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    hint: String? = null,
    placeholder: String? = null,
    prefix: String? = null,
    numeric: Boolean = false,
    isError: Boolean = false,
    singleLine: Boolean = true,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = C.ink2)
        OutlinedTextField(
            value = value,
            onValueChange = { v -> onChange(if (numeric) v.filter { it.isDigit() || it == '.' } else v) },
            prefix = prefix?.let { { Text("$it ", color = C.ink2) } },
            placeholder = placeholder?.let { { Text(it, color = C.ink3) } },
            isError = isError,
            singleLine = singleLine,
            minLines = if (singleLine) 1 else 2,
            keyboardOptions = if (numeric) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
            shape = MaterialTheme.shapes.medium,
            textStyle = MaterialTheme.typography.bodyLarge.merge(Tnum),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = C.line, focusedBorderColor = C.primary,
                unfocusedContainerColor = C.surface, focusedContainerColor = C.surface,
                focusedTextColor = C.ink, unfocusedTextColor = C.ink, cursorColor = C.primary,
                errorBorderColor = C.critical,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = if (isError) C.criticalText else C.ink2)
    }
}

/** Equal-width segmented choice in a hairline frame. Selected segment = soft fill, ink text. */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    val outer = MaterialTheme.shapes.medium
    val inner = MaterialTheme.shapes.small
    Row(
        Modifier.fillMaxWidth().clip(outer).border(1.dp, C.line, outer).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEach { (value, label) ->
            val sel = value == selected
            Box(
                Modifier.weight(1f).height(42.dp).clip(inner)
                    .then(if (sel) Modifier.background(C.surface2).border(1.dp, C.line, inner) else Modifier)
                    .clickable(role = Role.RadioButton) { onSelect(value) },
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = if (sel) C.ink else C.ink2, maxLines = 1)
            }
        }
    }
}

/** 1 -> "1st", 22 -> "22nd". */
fun ordinal(n: Int): String {
    val suffix = if (n % 100 in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
    return "$n$suffix"
}

/** Minutes after midnight -> "9:00 PM". */
fun clock(minutes: Int): String =
    java.time.LocalTime.of((minutes / 60) % 24, minutes % 60)
        .format(java.time.format.DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.getDefault()))
