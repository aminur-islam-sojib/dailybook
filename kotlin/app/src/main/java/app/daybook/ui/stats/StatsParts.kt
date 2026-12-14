package app.daybook.ui.stats

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.daybook.lib.Bucket
import app.daybook.lib.Currencies
import app.daybook.lib.Dates
import app.daybook.lib.Money
import app.daybook.lib.Period
import app.daybook.lib.PeriodKind
import app.daybook.lib.Periods
import app.daybook.ui.AppText
import app.daybook.ui.Icon
import app.daybook.ui.IconButton
import app.daybook.ui.MoneyText
import app.daybook.ui.RichText
import app.daybook.ui.home.Tabs
import app.daybook.ui.home.appOf
import app.daybook.ui.pickDate
import app.daybook.ui.rememberQuery
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.TypeVariant

private val KINDS = listOf(PeriodKind.WEEK to "Week", PeriodKind.MONTH to "Month", PeriodKind.YEAR to "Year", PeriodKind.CUSTOM to "Custom")

/** Week / Month / Year / Custom, then ‹ title › (or From / To days for Custom). */
@Composable
fun PeriodPicker(period: Period, onChange: (Period) -> Unit) {
    val t = LocalTheme.current
    val context = LocalContext.current
    val now = Dates.today()
    val latest = Periods.isLatest(period, now)
    val unit = period.kind.unit

    fun changeKind(key: String) {
        val kind = PeriodKind.of(key) ?: return
        if (kind == period.kind) return
        // Keep looking at the same time: the new period contains the old one's last day (or today).
        val anchor = minOf(period.range.end, now)
        onChange(if (kind == PeriodKind.CUSTOM) Periods.custom(Periods.monthStart(anchor), anchor) else Periods.around(kind, anchor))
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Tabs(KINDS.map { it.first.key to it.second }, period.kind.key, ::changeKind)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconButton("chevron-left", "Previous $unit", { onChange(Periods.shift(period, -1)) })
            if (period.kind == PeriodKind.CUSTOM) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DayChip("From", period.range.start, Modifier.weight(1f)) {
                        pickDate(context, period.range.start) { d -> onChange(Periods.custom(d, maxOf(d, period.range.end))) }
                    }
                    DayChip("To", period.range.end, Modifier.weight(1f)) {
                        pickDate(context, minOf(period.range.end, now)) { d -> onChange(Periods.custom(minOf(d, period.range.start), d)) }
                    }
                }
            } else {
                Column(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clickable(enabled = !latest, role = Role.Button) { onChange(Periods.around(period.kind, now)) }
                        .semantics(mergeDescendants = true) {
                            contentDescription = if (latest) Periods.title(period) else "${Periods.title(period)}. Back to this $unit"
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    AppText(Periods.title(period), variant = TypeVariant.Heading, maxLines = 1)
                    if (!latest) AppText("Back to this $unit", variant = TypeVariant.Small, color = t.c.primary)
                }
            }
            IconButton("chevron-right", "Next $unit", { onChange(Periods.shift(period, 1)) }, enabled = !latest)
        }
    }
}

@Composable
private fun DayChip(label: String, day: Int, modifier: Modifier, onClick: () -> Unit) {
    val t = LocalTheme.current
    Column(
        modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(Radius.tile))
            .background(t.c.surface)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "$label ${Dates.formatDay(day)}. Change" }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        AppText(label, variant = TypeVariant.Small, color = t.c.textMuted)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            BasicText(
                Dates.formatDay(day),
                Modifier.weight(1f, fill = false),
                style = t.type(TypeVariant.Label).copy(color = t.c.text, fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon("calendar-blank-outline", 16.dp, t.c.textMuted)
        }
    }
}

private val EaseOutCubic = CubicBezierEasing(0.33f, 1f, 0.68f, 1f)
private val LABEL_WIDTH = 40.dp

/**
 * Simple bars (no chart library). Tap a bar to see its amount; tap it again
 * to clear. Bars rise one after another, left to right.
 */
@Composable
fun BarChart(
    buckets: List<Bucket>,
    values: List<Long>,
    currency: String,
    color: Color,
    average: Long?,
    selected: Int?,
    onSelect: (Int?) -> Unit,
) {
    val t = LocalTheme.current
    val height = 140.dp
    val max = values.maxOrNull()?.coerceAtLeast(0L) ?: 0L
    val n = buckets.size
    val gap = when {
        n > 20 -> 2.dp
        n > 10 -> 4.dp
        else -> 8.dp
    }
    val staggerMs = if (n > 0) maxOf(8, Math.round(300f / n)) else 0

    // The line above the chart: the picked bar, or the biggest one.
    val top = selected ?: if (max > 0) values.indexOf(max) else null
    val caption = if (top == null) "Nothing here yet"
    else "${if (selected == null) "Highest: " else ""}${buckets[top].longLabel} · ${Money.format(values[top], currency)}"

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BasicText(
            caption,
            style = t.type(TypeVariant.Small).copy(
                color = if (selected == null) t.c.textMuted else t.c.text,
                fontWeight = if (selected == null) FontWeight.Medium else FontWeight.Bold,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val colWidth = if (n > 0) (maxWidth - gap * (n - 1)) / n else 0.dp
            Column {
                Box(Modifier.fillMaxWidth().height(height)) {
                    Row(Modifier.fillMaxWidth().height(height), horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.Bottom) {
                        buckets.forEachIndexed { i, b ->
                            val v = values.getOrElse(i) { 0L }
                            val on = selected == i
                            val faded = selected != null && !on
                            key(b.key) {
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clickable(role = Role.Button) { onSelect(if (on) null else i) }
                                        .semantics {
                                            contentDescription = "${b.longLabel}: ${Money.format(v, currency)}"
                                            this.selected = on
                                        },
                                    contentAlignment = Alignment.BottomCenter,
                                ) {
                                    val target = if (v > 0 && max > 0) maxOf(3f, v.toFloat() / max * height.value) else 2f
                                    Bar(
                                        target,
                                        if (v > 0) (if (faded) color.copy(alpha = 0.3f) else color) else t.c.border,
                                        minOf(i * staggerMs, 360),
                                    )
                                }
                            }
                        }
                    }
                    if (average != null && max > 0) {
                        key(average) {
                            val fade = remember { Animatable(0f) }
                            LaunchedEffect(Unit) { fade.animateTo(1f, tween(300, delayMillis = 450)) }
                            val y = height - height * minOf(1f, average.toFloat() / max)
                            Box(Modifier.fillMaxWidth().alpha(fade.value).offset(y = y).semantics { invisibleToUser() }) {
                                Box(Modifier.fillMaxWidth().height(1.dp).background(t.c.textMuted))
                                BasicText(
                                    "avg",
                                    Modifier.align(Alignment.TopEnd).offset(y = (-9).dp).background(t.c.surface).padding(horizontal = 4.dp),
                                    style = t.type(TypeVariant.Small).copy(color = t.c.textMuted, fontSize = 11.sp, lineHeight = 16.sp),
                                )
                            }
                        }
                    }
                }
                // Labels sit centred under their bar but may be wider than it ("15" under a thin day bar).
                Box(Modifier.fillMaxWidth().height(18.dp).semantics { invisibleToUser() }) {
                    buckets.forEachIndexed { i, b ->
                        if (b.label.isNotEmpty()) {
                            BasicText(
                                b.label,
                                Modifier.width(LABEL_WIDTH).offset(x = (colWidth + gap) * i + colWidth / 2 - LABEL_WIDTH / 2),
                                style = t.type(TypeVariant.Small).copy(color = t.c.textMuted, fontSize = 11.sp, textAlign = TextAlign.Center),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** One bar: grows up from the baseline, then slides to new heights when the numbers change. */
@Composable
private fun Bar(heightDp: Float, color: Color, delay: Int) {
    val h = remember { Animatable(0f) }
    LaunchedEffect(heightDp) { h.animateTo(heightDp, tween(520, delayMillis = delay, easing = EaseOutCubic)) }
    Box(
        Modifier
            .fillMaxWidth()
            .height(h.value.dp)
            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
            .background(color),
    )
}

/** Total for the period, how it compares with the one before, the average and the bars. */
@Composable
fun TrendCard(type: String, currency: String, period: Period, categoryId: Long? = null, color: Color, title: String) {
    val t = LocalTheme.current
    val app = appOf()
    val now = Dates.today()
    val buckets = remember(period) { Periods.buckets(period) }
    val before = remember(period, now) { Periods.comparisonRange(period, now) }
    val data = rememberQuery(type, currency, period, before, categoryId) {
        Triple(
            app.queries.dailyTotals(type, currency, period.range, categoryId),
            app.queries.typeTotal(type, currency, period.range, categoryId),
            app.queries.typeTotal(type, currency, before, categoryId).total,
        )
    }
    val (byDay, current, previous) = data
    val values = remember(buckets, byDay) { Periods.fill(buckets, byDay) }

    // Selection belongs to one period: picking another period clears it.
    var picked by remember { mutableStateOf<Pair<Period, Int>?>(null) }
    val selected = picked?.takeIf { it.first == period }?.second

    // Average per bar over the bars that have started (a running month isn't diluted by days to come).
    val started = buckets.count { it.range.start <= now }
    val average = Periods.averagePerBar(current.total, started, Currencies.get(currency).decimals)
    val unit = when (buckets.firstOrNull()?.key?.firstOrNull()) {
        'w' -> "week"
        'm' -> "month"
        else -> "day"
    }

    val change = Periods.percentChange(current.total, previous)
    val up = current.total > previous
    val good = if (type == "INCOME") up else !up
    val changeColor = if (current.total == previous || previous == 0L) t.c.textMuted else if (good) t.c.income else t.c.expense
    val versus = Periods.previousName(period, now)
    val changeText: String? = when {
        change != null -> if (change == 0) "Same as $versus" else "${kotlin.math.abs(change)}% ${if (up) "more" else "less"} than $versus"
        current.total > 0 -> "Nothing in $versus"
        else -> null
    }

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(t.c.surface).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            AppText(title, variant = TypeVariant.Small, color = t.c.textMuted)
            MoneyText(current.total, currency, variant = TypeVariant.AmountXL, fit = true)
            val count = if (current.count == 1) "1 entry" else "${current.count} entries"
            val about = if (average != null && current.total > 0) " · about ${Money.format(average, currency)} a $unit" else ""
            AppText(count + about, variant = TypeVariant.Small, color = t.c.textMuted)
        }
        if (changeText != null) {
            Row(
                Modifier.semantics(mergeDescendants = true) {
                    contentDescription = "$changeText, ${Dates.formatRange(before)}: ${Money.format(previous, currency)}"
                },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (change != null && change != 0) Icon(if (up) "arrow-up" else "arrow-down", 16.dp, changeColor)
                RichText(
                    buildAnnotatedString {
                        pushStyle(SpanStyle(color = changeColor)); append(changeText); pop()
                        if (previous > 0) {
                            pushStyle(SpanStyle(color = t.c.textMuted)); append(" (${Money.format(previous, currency)})"); pop()
                        }
                    },
                    Modifier.weight(1f),
                    TypeVariant.Small,
                )
            }
        }
        BarChart(buckets, values, currency, color, average, selected) { i -> picked = i?.let { period to it } }
    }
}

/** Small "label / amount" column used in the Statistics summary. */
@Composable
fun Figure(label: String, minor: Long, currency: String, color: Color, modifier: Modifier = Modifier) {
    val t = LocalTheme.current
    Column(modifier.padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        AppText(label, variant = TypeVariant.Small, color = t.c.textMuted, maxLines = 1)
        MoneyText(minor, currency, variant = TypeVariant.Label, color = color, bold = true, fit = true, align = TextAlign.Center)
    }
}
