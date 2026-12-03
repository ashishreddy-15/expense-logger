package dev.expenselogger.probe.ui.more

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.expenselogger.probe.ui.AppCard
import dev.expenselogger.probe.ui.C
import dev.expenselogger.probe.ui.Hairline
import dev.expenselogger.probe.ui.PageHeader
import dev.expenselogger.probe.ui.StatusLevel
import dev.expenselogger.probe.ui.StatusMark
import dev.expenselogger.probe.ui.Tnum
import dev.expenselogger.probe.ui.statusSoft

// =====================================================================================
// Settings building blocks, Material 3: grouped rounded cards of ListItem rows, leading
// icons on top-level rows, chevrons on navigation rows, switches / checkboxes for
// choices, real buttons for every action. Group headers in the primary colour.
// =====================================================================================

/** List padding: the caller's insets plus 16dp gutters. */
@Composable
fun pagePadding(pad: PaddingValues, bottom: Dp = 32.dp): PaddingValues {
    val dir = LocalLayoutDirection.current
    return PaddingValues(
        start = pad.calculateStartPadding(dir) + 16.dp,
        end = pad.calculateEndPadding(dir) + 16.dp,
        top = pad.calculateTopPadding() + 4.dp,
        bottom = pad.calculateBottomPadding() + bottom,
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
    bottomPadding: Dp = 32.dp,
    content: LazyListScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().background(C.background)) {
        PageHeader(title, onBack, trailing)
        LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = pagePadding(pad, bottomPadding)) {
            if (intro != null) item {
                Text(
                    intro, style = MaterialTheme.typography.bodyMedium, color = C.ink2,
                    modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 12.dp),
                )
            }
            content()
        }
    }
}

/** Navigation chevron (mirrors in right-to-left layouts). */
@Composable
fun Chevron() {
    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = C.ink2)
}

/** Group header in the M3 style: small title in the primary colour. */
@Composable
fun GroupLabel(text: String) {
    Text(
        text, style = MaterialTheme.typography.titleSmall, color = C.primary,
        modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 6.dp),
    )
}

/** Vertical gap between two groups that have no label. */
@Composable
fun GroupGap() = Spacer(Modifier.height(12.dp))

/** A rounded card of rows: no inner padding, rows bring their own, dividers between. */
@Composable
fun RowsCard(content: @Composable ColumnScope.() -> Unit) {
    AppCard(padding = 0.dp) { Column(content = content) }
}

@Composable
fun RowDivider() = Hairline(Modifier.padding(horizontal = 16.dp))

@Composable
private fun rowColors() = ListItemDefaults.colors(containerColor = Color.Transparent)

/**
 * Navigation row (a [ListItem]): optional leading [icon], title, summary or a [status] mark,
 * chevron. The whole row is the touch target.
 */
@Composable
fun SettingsRow(
    title: String,
    value: String?,
    onClick: (() -> Unit)?,
    status: Pair<StatusLevel, String>? = null,
    dimmed: Boolean = false,
    icon: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    ListItem(
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
        colors = rowColors(),
        leadingContent = icon?.let { { Icon(it, null) } },
        headlineContent = {
            Text(title, color = if (dimmed) C.ink2 else C.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        supportingContent = when {
            status != null -> ({ StatusMark(status.first, status.second) })
            value != null -> ({ Text(value, style = MaterialTheme.typography.bodyMedium.merge(Tnum), maxLines = 2, overflow = TextOverflow.Ellipsis) })
            else -> null
        },
        trailingContent = trailing ?: if (onClick != null) ({ Chevron() }) else null,
    )
}

/** Title (+ optional one-line body) and a switch. The whole row toggles. */
@Composable
fun SwitchRow(title: String, body: String?, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true, icon: ImageVector? = null) {
    ListItem(
        modifier = Modifier.toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        colors = rowColors(),
        leadingContent = icon?.let { { Icon(it, null) } },
        headlineContent = { Text(title, color = C.ink) },
        supportingContent = body?.let { { Text(it) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = null, enabled = enabled) },
    )
}

/** Row with a checkbox on the left; the whole row toggles. */
@Composable
fun CheckRow(title: String, body: String?, checked: Boolean, onToggle: () -> Unit) {
    ListItem(
        modifier = Modifier.toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() }),
        colors = rowColors(),
        leadingContent = { Checkbox(checked = checked, onCheckedChange = null) },
        headlineContent = { Text(title, color = C.ink, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = body?.let { { Text(it, style = MaterialTheme.typography.bodySmall) } },
    )
}

/** Needs-attention banner: tonal container, status icon, text and a real button. */
@Composable
fun Callout(
    title: String,
    body: String?,
    level: StatusLevel = StatusLevel.WARNING,
    action: String? = null,
    onAction: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val icon = when (level) {
        StatusLevel.GOOD -> Icons.Outlined.CheckCircle
        StatusLevel.WARNING -> Icons.Outlined.WarningAmber
        StatusLevel.CRITICAL -> Icons.Outlined.ErrorOutline
    }
    val tint = when (level) {
        StatusLevel.GOOD -> C.goodText
        StatusLevel.WARNING -> C.ink
        StatusLevel.CRITICAL -> C.criticalText
    }
    Card(modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = statusSoft(level), contentColor = C.ink)) {
        Row(Modifier.padding(start = 16.dp, top = 14.dp, end = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.Top) {
            Icon(icon, null, Modifier.padding(top = 2.dp), tint = tint)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                if (body != null) Text(body, style = MaterialTheme.typography.bodyMedium)
                if (action != null) {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                        Button(onClick = onAction) { Text(action) }
                    }
                }
            }
        }
    }
}

/** Compact filled button for the one main inline action. */
@Composable
fun AccentButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Button(onClick = onClick, modifier = modifier) {
        if (icon != null) { Icon(icon, null, Modifier.size(ButtonDefaults.IconSize)); Spacer(Modifier.width(ButtonDefaults.IconSpacing)) }
        Text(text)
    }
}

/** Compact tonal button for inline secondary actions; [destructive] uses the error container. */
@Composable
fun TonalAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
) {
    FilledTonalButton(
        onClick = onClick, modifier = modifier, enabled = enabled,
        colors = if (destructive) ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ) else ButtonDefaults.filledTonalButtonColors(),
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(ButtonDefaults.IconSize)); Spacer(Modifier.width(ButtonDefaults.IconSpacing)) }
        Text(text, maxLines = 1)
    }
}

/** One line of help under a card (not interactive). */
@Composable
fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = C.ink2, modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp))
}

/**
 * M3 outlined text field with a floating label and optional supporting text.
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
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(if (numeric) v.filter { it.isDigit() || it == '.' } else v) },
        label = { Text(label) },
        prefix = prefix?.let { { Text(it) } },
        placeholder = placeholder?.let { { Text(it) } },
        supportingText = hint?.let { { Text(it) } },
        isError = isError,
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 2,
        keyboardOptions = if (numeric) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        textStyle = MaterialTheme.typography.bodyLarge.merge(Tnum),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Single-choice segmented button row (M3). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, (value, label) ->
            SegmentedButton(
                selected = value == selected,
                onClick = { onSelect(value) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
            ) { Text(label, maxLines = 1) }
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
