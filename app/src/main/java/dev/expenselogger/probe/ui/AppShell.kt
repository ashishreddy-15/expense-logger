package dev.expenselogger.probe.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.expenselogger.probe.ui.more.MorePage
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * Destinations. Notifications deep-link with Intent extra [EXTRA_OPEN] = enum name, so the
 * names are stable. TODAY, INSIGHTS ("Month") and MORE ("Settings") are bottom-bar tabs;
 * REVIEW is a full-screen flow that returns to Today.
 */
enum class Tab(val label: String) {
    TODAY("Today"),
    REVIEW("Review"),
    INSIGHTS("Month"),
    MORE("Settings"),
}

const val EXTRA_OPEN = "open_tab"

/** Content never gets wider than this: long lines and far-apart numbers are hard to read. */
val MAX_CONTENT_WIDTH = 600.dp

/** System actions the screens can trigger (permission prompts, settings pages). */
data class PermissionActions(
    val requestSms: () -> Unit,
    val requestPhone: () -> Unit,
    val openListenerSettings: () -> Unit,
    val openBatterySettings: () -> Unit,
    /** RECEIVE_SMS + POST_NOTIFICATIONS (payment nudge). */
    val requestNudgePermissions: () -> Unit,
    /** POST_NOTIFICATIONS only (reminders). */
    val requestPostNotifications: () -> Unit,
)

/**
 * Ergonomics: read at the top, act at the bottom. Navigation and actions sit in the thumb
 * zone; Today and Month are also one swipe apart.
 */
@Composable
fun AppShell(s: UiState, vm: ProbeViewModel, tab: Tab, onTab: (Tab) -> Unit, perms: PermissionActions) {
    val pager = rememberPagerState(initialPage = if (tab == Tab.INSIGHTS) 1 else 0) { 2 }
    val currentTab by rememberUpdatedState(tab)
    val setTab by rememberUpdatedState(onTab)
    // Bottom bar -> pager.
    LaunchedEffect(tab) {
        val page = when (tab) { Tab.TODAY -> 0; Tab.INSIGHTS -> 1; else -> null }
        if (page != null && pager.currentPage != page) pager.animateScrollToPage(page)
    }
    // Swipe -> selected tab.
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { p ->
            val t = if (p == 0) Tab.TODAY else Tab.INSIGHTS
            if ((currentTab == Tab.TODAY || currentTab == Tab.INSIGHTS) && t != currentTab) setTab(t)
        }
    }

    // Settings page to open when the Settings tab is entered (Budget when the Today hero is tapped).
    var moreStart by remember { mutableStateOf(MorePage.HOME) }
    val goTab: (Tab) -> Unit = { t -> if (t == Tab.MORE) moreStart = MorePage.HOME; onTab(t) }
    val editBudget = { moreStart = MorePage.BUDGET; onTab(Tab.MORE) }

    Box(Modifier.fillMaxSize().background(C.background)) {
        if (tab == Tab.REVIEW) {
            BackHandler { onTab(Tab.TODAY) }
            Box(Modifier.align(Alignment.TopCenter).widthIn(max = MAX_CONTENT_WIDTH).statusBarsPadding().navigationBarsPadding()) {
                ReviewScreen(s, vm, PaddingValues(0.dp), onTab)
                // Under the header, so it never covers the Regret / Worth it buttons.
                UndoBar(s.undoLabel, vm::undoLast, vm::dismissUndo, Modifier.align(Alignment.TopCenter).padding(top = 56.dp))
            }
        } else {
            // Phones use the full width; tablets, foldables and landscape get a readable centred column.
            Column(Modifier.align(Alignment.TopCenter).widthIn(max = MAX_CONTENT_WIDTH).fillMaxSize().statusBarsPadding()) {
                Box(Modifier.weight(1f)) {
                    if (tab == Tab.MORE) {
                        BackHandler { onTab(Tab.TODAY) }
                        MoreScreen(s, vm, PaddingValues(0.dp), perms, onClose = { onTab(Tab.TODAY) }, initialPage = moreStart)
                    } else {
                        if (tab == Tab.INSIGHTS) BackHandler { onTab(Tab.TODAY) }
                        HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1) { page ->
                            if (page == 0) TodayScreen(s, vm, PaddingValues(0.dp), goTab, perms, onEditBudget = editBudget)
                            else MonthScreen(s, vm, PaddingValues(0.dp), onTab)
                        }
                    }
                    UndoBar(s.undoLabel, vm::undoLast, vm::dismissUndo, Modifier.align(Alignment.BottomCenter))
                }
                BottomBar(tab, goTab)
            }
        }
    }
}

/** Today · Month · Settings, in the thumb zone. Active item in ink, others muted. */
@Composable
fun BottomBar(tab: Tab, onTab: (Tab) -> Unit) {
    Column(Modifier.fillMaxWidth().background(C.background).navigationBarsPadding()) {
        Hairline()
        Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(Tab.TODAY, Tab.INSIGHTS, Tab.MORE).forEach { t ->
                val selected = t == tab
                val ink = if (selected) C.ink else C.ink3
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(MaterialTheme.shapes.medium).clickable { onTab(t) }
                        .semantics { contentDescription = t.label },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    when (t) {
                        Tab.TODAY -> TodayIcon(ink, selected)
                        Tab.INSIGHTS -> MonthIcon(ink)
                        else -> GearIcon(ink = ink)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(t.label, style = MaterialTheme.typography.labelSmall, color = ink)
                }
            }
        }
    }
}

@Composable
private fun TodayIcon(ink: Color, filled: Boolean) {
    Canvas(Modifier.size(20.dp)) {
        drawCircle(ink, radius = size.minDimension * 0.42f, style = Stroke(1.6.dp.toPx()))
        drawCircle(ink, radius = size.minDimension * if (filled) 0.2f else 0.12f)
    }
}

@Composable
private fun MonthIcon(ink: Color) {
    Canvas(Modifier.size(20.dp)) {
        val sw = 2.dp.toPx()
        val base = size.height * 0.9f
        listOf(0.2f to 0.45f, 0.5f to 0.8f, 0.8f to 0.6f).forEach { (x, h) ->
            drawLine(ink, Offset(size.width * x, base), Offset(size.width * x, base - size.height * h * 0.85f), sw, StrokeCap.Round)
        }
    }
}

/** Minimal line gear (no icon library in the project). */
@Composable
fun GearIcon(modifier: Modifier = Modifier, ink: Color = C.ink2) {
    Canvas(modifier.size(20.dp)) {
        val c = Offset(size.width / 2, size.height / 2)
        val sw = 1.6.dp.toPx()
        drawCircle(ink, radius = size.minDimension * 0.30f, center = c, style = Stroke(sw))
        drawCircle(ink, radius = size.minDimension * 0.11f, center = c, style = Stroke(sw))
        repeat(8) { i ->
            val a = Math.toRadians(i * 45.0)
            val r1 = size.minDimension * 0.34f
            val r2 = size.minDimension * 0.47f
            drawLine(
                ink,
                Offset(c.x + (r1 * cos(a)).toFloat(), c.y + (r1 * sin(a)).toFloat()),
                Offset(c.x + (r2 * cos(a)).toFloat(), c.y + (r2 * sin(a)).toFloat()),
                strokeWidth = sw * 1.6f, cap = StrokeCap.Round,
            )
        }
    }
}

/** Header for pages: optional back chevron + title + optional trailing action. */
@Composable
fun PageHeader(title: String, onBack: (() -> Unit)?, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack == null) {
            Spacer(Modifier.width(16.dp))
        } else {
            Box(
                Modifier.size(48.dp).clip(MaterialTheme.shapes.medium).clickable(onClick = onBack).semantics { contentDescription = "Back" },
                contentAlignment = Alignment.Center,
            ) {
                val ink = C.ink
                Canvas(Modifier.size(16.dp)) {
                    val sw = 1.8.dp.toPx()
                    drawLine(ink, Offset(size.width * 0.65f, size.height * 0.15f), Offset(size.width * 0.3f, size.height * 0.5f), sw, StrokeCap.Round)
                    drawLine(ink, Offset(size.width * 0.3f, size.height * 0.5f), Offset(size.width * 0.65f, size.height * 0.85f), sw, StrokeCap.Round)
                }
            }
        }
        Text(title, style = MaterialTheme.typography.titleLarge, color = C.ink, modifier = Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.End) { trailing() }
    }
}
