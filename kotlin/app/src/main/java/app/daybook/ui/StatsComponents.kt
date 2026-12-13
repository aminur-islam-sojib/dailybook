package app.daybook.ui

import android.animation.ValueAnimator
import android.app.DatePickerDialog
import android.content.DialogInterface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.DayBookApp
import app.daybook.data.CategoryType
import app.daybook.lib.Bucket
import app.daybook.lib.Currencies
import app.daybook.lib.Dates
import app.daybook.lib.Money
import app.daybook.lib.Period
import app.daybook.lib.PeriodKind
import app.daybook.lib.Periods
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.Space
import app.daybook.ui.theme.TypeVariant
import kotlinx.coroutines.delay
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong

private val PERIOD_KINDS = listOf(
    TabItem(PeriodKind.WEEK, "Week"),
    TabItem(PeriodKind.MONTH, "Month"),
    TabItem(PeriodKind.YEAR, "Year"),
    TabItem(PeriodKind.CUSTOM, "Custom"),
)

private fun periodUnit(kind: PeriodKind) = when (kind) {
    PeriodKind.WEEK -> "week"
    PeriodKind.MONTH -> "month"
    PeriodKind.YEAR -> "year"
    PeriodKind.CUSTOM -> "range"
}

/** Week / Month / Year / Custom, then ‹ title › (or From / To chips for Custom). */
@Composable
fun PeriodPicker(period: Period, onChange: (Period) -> Unit) {
    val t = LocalTheme.current
    val context = LocalContext.current
    val now = Dates.today()
    val latest = Periods.isLatest(period, now)
    val unit = periodUnit(period.kind)

    fun changeKind(kind: PeriodKind) {
        if (kind == period.kind) return
        val anchor = min(period.range.end, now)
        onChange(
            if (kind == PeriodKind.CUSTOM) {
                Periods.customPeriod(Periods.monthStart(anchor), anchor)
            } else {
                Periods.periodAround(kind, anchor)
            },
        )
    }

    fun pickDay(initial: Int, onPicked: (Int) -> Unit) {
        val ymd = Dates.fromEpochDay(initial)
        val dlg = DatePickerDialog(
            context,
            { _, y, mZero, d -> onPicked(Dates.toEpochDay(y, mZero + 1, d)) },
            ymd.year,
            ymd.month - 1,
            ymd.day,
        )
        dlg.datePicker.firstDayOfWeek = Calendar.SATURDAY
        dlg.datePicker.maxDate = System.currentTimeMillis()
        dlg.setButton(DialogInterface.BUTTON_NEUTRAL, "Today") { _, _ -> onPicked(Dates.today()) }
        dlg.show()
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.md)) {
        Tabs(tabs = PERIOD_KINDS, value = period.kind, onChange = ::changeKind)
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            IconButton("chevron-left", "Previous $unit", onClick = { onChange(Periods.shiftPeriod(period, -1)) })
            if (period.kind == PeriodKind.CUSTOM) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    CustomDayChip(
                        label = "From",
                        day = period.range.start,
                        modifier = Modifier.weight(1f),
                        onClick = { pickDay(period.range.start) { d -> onChange(Periods.customPeriod(d, max(d, period.range.end))) } },
                    )
                    CustomDayChip(
                        label = "To",
                        day = period.range.end,
                        modifier = Modifier.weight(1f),
                        onClick = { pickDay(min(period.range.end, now)) { d -> onChange(Periods.customPeriod(min(d, period.range.start), d)) } },
                    )
                }
            } else {
                val title = Periods.periodTitle(period)
                Column(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clickable(enabled = !latest, role = Role.Button) { onChange(Periods.periodAround(period.kind, now)) }
                        .semantics { contentDescription = if (latest) title else "$title. Back to this $unit" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    AppText(title, variant = TypeVariant.Heading, maxLines = 1)
                    if (!latest) {
                        AppText("Back to this $unit", variant = TypeVariant.Small, color = t.c.primary)
                    }
                }
            }
            IconButton("chevron-right", "Next $unit", enabled = !latest, onClick = { onChange(Periods.shiftPeriod(period, 1)) })
        }
    }
}

@Composable
private fun CustomDayChip(label: String, day: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val t = LocalTheme.current
    Column(
        modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(Radius.tile))
            .background(t.c.surface)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "$label ${Dates.formatDay(day)}. Change" }
            .padding(horizontal = Space.md, vertical = 6.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        AppText(label, variant = TypeVariant.Small, color = t.c.textMuted)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            BasicText(
                text = Dates.formatDay(day),
                style = t.type(TypeVariant.Label).copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
            Icon("calendar-blank-outline", 16.dp, t.c.textMuted)
        }
    }
}

/** Total for the period, comparison with previous period, average, and animated bars. */
@Composable
fun TrendCard(
    app: DayBookApp,
    type: String,
    currency: String,
    period: Period,
    color: Color,
    title: String,
    categoryId: Long? = null,
) {
    val t = LocalTheme.current
    val changeTick by app.db.changes.collectAsStateWithLifecycle()
    val now = Dates.today()
    val buckets = remember(period) { Periods.bucketsFor(period) }
    val before = remember(period, now) { Periods.comparisonRange(period, now) }

    val byDay = remember(changeTick, type, currency, period.range, categoryId) {
        app.queries.dailyTotals(type, currency, period.range, categoryId)
    }
    val current = remember(changeTick, type, currency, period.range, categoryId) {
        app.queries.typeTotal(type, currency, period.range, categoryId)
    }
    val previous = remember(changeTick, type, currency, before, categoryId) {
        app.queries.typeTotal(type, currency, before, categoryId).total
    }
    val values = remember(buckets, byDay) { Periods.fillBuckets(buckets, byDay) }

    val periodKey = "${period.kind}:${period.range.start}:${period.range.end}"
    var picked by remember { mutableStateOf<Pair<String, Int>?>(null) }
    val selected = if (picked?.first == periodKey) picked?.second else null

    val started = remember(buckets, now) { buckets.count { it.range.start <= now } }
    val whole = remember(currency) { 10.0.pow(Currencies.get(currency).decimals).roundToLong() }
    val average = remember(started, current.total, whole) {
        if (started > 0) ((current.total.toDouble() / started / whole).roundToLong() * whole) else null
    }
    val unit = when (buckets.firstOrNull()?.key?.firstOrNull()) {
        'w' -> "week"
        'm' -> "month"
        else -> "day"
    }

    val change = Periods.percentChange(current.total, previous)
    val up = current.total > previous
    val good = if (type == CategoryType.INCOME) up else !up
    val changeColor = when {
        current.total == previous || previous == 0L -> t.c.textMuted
        good -> t.c.income
        else -> t.c.expense
    }
    val versus = Periods.previousName(period, now)
    val changeText = when {
        change != null && change == 0 -> "Same as $versus"
        change != null -> "${abs(change)}% ${if (up) "more" else "less"} than $versus"
        current.total > 0L -> "Nothing in $versus"
        else -> null
    }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.card))
            .background(t.c.surface)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            AppText(title, variant = TypeVariant.Small, color = t.c.textMuted)
            MoneyText(current.total, currency, variant = TypeVariant.AmountXL, fit = true)
            val entryCountText = if (current.count == 1L) "1 entry" else "${current.count} entries"
            val avgSuffix = if (average != null && current.total > 0L) " · about ${Money.format(average, currency)} a $unit" else ""
            AppText("$entryCountText$avgSuffix", variant = TypeVariant.Small, color = t.c.textMuted)
        }

        if (changeText != null) {
            Row(
                Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
                    contentDescription = "$changeText, ${Dates.formatRange(before)}: ${Money.format(previous, currency)}"
                },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                if (change != null && change != 0) {
                    Icon(if (up) "arrow-up" else "arrow-down", 16.dp, changeColor)
                }
                val line = buildAnnotatedString {
                    withStyle(SpanStyle(color = changeColor)) { append(changeText) }
                    if (previous > 0L) {
                        withStyle(SpanStyle(color = t.c.textMuted)) { append(" (${Money.format(previous, currency)})") }
                    }
                }
                BasicText(line, style = t.type(TypeVariant.Small), modifier = Modifier.weight(1f))
            }
        }

        BarChart(
            buckets = buckets,
            values = values,
            currency = currency,
            color = color,
            average = average,
            selected = selected,
            onSelect = { i -> picked = i?.let { periodKey to it } },
        )
    }
}

private val LABEL_WIDTH = 40.dp

@Composable
fun BarChart(
    buckets: List<Bucket>,
    values: List<Long>,
    currency: String,
    color: Color,
    average: Long?,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    height: Dp = 140.dp,
) {
    val t = LocalTheme.current
    val maxVal = remember(values) { values.maxOrNull() ?: 0L }
    val heightPx = with(LocalDensity.current) { height.toPx() }
    val scale = if (maxVal > 0L) heightPx / maxVal.toFloat() else 0f
    val gap = when {
        buckets.size > 20 -> 2.dp
        buckets.size > 10 -> 4.dp
        else -> 8.dp
    }
    val staggerMs = if (buckets.isNotEmpty()) max(8, 300 / buckets.size) else 0

    val top = selected ?: if (maxVal > 0L) values.indexOf(maxVal) else null
    val caption = if (top == null) {
        "Nothing here yet"
    } else {
        val prefix = if (selected == null) "Highest: " else ""
        "$prefix${buckets[top].longLabel} · ${Money.format(values[top], currency)}"
    }

    val avgAlpha = remember { Animatable(0f) }
    LaunchedEffect(average, maxVal) {
        if (average != null && maxVal > 0L) {
            if (!ValueAnimator.areAnimatorsEnabled()) {
                avgAlpha.snapTo(1f)
            } else {
                avgAlpha.snapTo(0f)
                delay(420)
                avgAlpha.animateTo(1f, tween(300))
            }
        }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BasicText(
            text = caption,
            style = t.type(TypeVariant.Small).copy(
                color = if (selected == null) t.c.textMuted else t.c.text,
                fontWeight = if (selected == null) FontWeight.Medium else FontWeight.Bold,
            ),
            maxLines = 1,
        )

        Box(Modifier.fillMaxWidth().height(height)) {
            if (average != null && maxVal > 0L) {
                val avgY = with(LocalDensity.current) { (average * scale).coerceIn(0f, heightPx).toDp() }
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .offset(y = -avgY)
                        .alpha(avgAlpha.value),
                ) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(t.c.textMuted))
                    BasicText(
                        text = "avg",
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .offset(y = (-9).dp)
                            .background(t.c.surface)
                            .padding(horizontal = 4.dp),
                        style = t.type(TypeVariant.Small).copy(color = t.c.textMuted, fontSize = 11.sp, lineHeight = 16.sp),
                    )
                }
            }

            Row(
                Modifier.fillMaxWidth().height(height),
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalAlignment = Alignment.Bottom,
            ) {
                buckets.forEachIndexed { i, b ->
                    val v = values.getOrElse(i) { 0L }
                    val isSelected = selected == i
                    val faded = selected != null && !isSelected
                    val targetDp = with(LocalDensity.current) {
                        if (v > 0L) max(3f, v * scale).toDp() else 2.dp
                    }
                    val barColor = when {
                        v <= 0L -> t.c.border
                        faded -> color.copy(alpha = 0.3f)
                        else -> color
                    }

                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                            ) { onSelect(if (isSelected) null else i) }
                            .semantics {
                                this.selected = isSelected
                                contentDescription = "${b.longLabel}: ${Money.format(v, currency)}"
                            },
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        AnimatedBar(
                            targetHeight = targetDp,
                            color = barColor,
                            delayMs = min(i * staggerMs, 360),
                        )
                    }
                }
            }
        }

        // Labels positioned centered under their column
        BoxWithConstraints(Modifier.fillMaxWidth().height(18.dp)) {
            val n = buckets.size
            if (n > 0) {
                val colW = (maxWidth - gap * (n - 1)) / n
                buckets.forEachIndexed { i, b ->
                    if (b.label.isNotEmpty()) {
                        val leftX = colW * i + gap * i + colW / 2 - LABEL_WIDTH / 2
                        BasicText(
                            text = b.label,
                            modifier = Modifier.offset(x = leftX).width(LABEL_WIDTH),
                            style = t.type(TypeVariant.Small).copy(
                                color = t.c.textMuted,
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnimatedBar(targetHeight: Dp, color: Color, delayMs: Int) {
    val targetPx = with(LocalDensity.current) { targetHeight.toPx() }
    val anim = remember { Animatable(0f) }
    LaunchedEffect(targetPx, delayMs) {
        if (!ValueAnimator.areAnimatorsEnabled()) {
            anim.snapTo(targetPx)
        } else {
            if (anim.value == 0f && delayMs > 0) delay(delayMs.toLong())
            anim.animateTo(targetPx, tween(durationMillis = 520, easing = FastOutSlowInEasing))
        }
    }
    val hDp = with(LocalDensity.current) { anim.value.toDp() }
    Box(
        Modifier
            .fillMaxWidth()
            .height(hDp)
            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
            .background(color),
    )
}
