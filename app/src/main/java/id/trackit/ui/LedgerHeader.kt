package id.trackit.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import id.trackit.R
import id.trackit.core.Direction
import id.trackit.domain.Totals
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

@Composable
internal fun LightStatusBarIcons() {
    val window = LocalActivity.current?.window ?: return
    val view = LocalView.current
    DisposableEffect(window, view) {
        val controller = WindowCompat.getInsetsController(window, view)
        val previous = controller.isAppearanceLightStatusBars
        controller.isAppearanceLightStatusBars = false
        onDispose { controller.isAppearanceLightStatusBars = previous }
    }
}

@Composable
private fun receiptShape(): GenericShape {
    val density = LocalDensity.current
    return remember(density) {
        val pitch = with(density) { 12.dp.toPx() }
        GenericShape { size, _ ->
            val teeth = (size.width / pitch).roundToInt().coerceAtLeast(1)
            val step = size.width / teeth
            val base = size.height - pitch / 2
            moveTo(0f, 0f)
            lineTo(0f, base)
            repeat(teeth) { i ->
                lineTo((i + 0.5f) * step, size.height)
                lineTo((i + 1) * step, base)
            }
            lineTo(size.width, 0f)
            close()
        }
    }
}

@Composable
internal fun LedgerHeader(
    month: YearMonth,
    onChange: (YearMonth) -> Unit,
    totals: Load<Totals>?,
    retry: () -> Unit,
    chart: SpendingChart?,
    selected: Int,
    animate: Boolean,
    onShown: () -> Unit,
    onDay: (Int) -> Unit,
) {
    val palette = MaterialTheme.trackit
    val locale = LocalConfiguration.current.locales[0]
    val monthName = remember(month, locale) { month.format(DateTimeFormatter.ofPattern("MMMM yyyy", locale)) }
    Column(
        Modifier.fillMaxWidth().clip(receiptShape()).background(palette.ink)
            .securityPrint(palette.inkLine.copy(alpha = 0.45f))
            .statusBarsPadding().padding(top = 6.dp, bottom = 22.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val headline = MaterialTheme.typography.headlineSmall
            BasicText(
                monthName,
                Modifier.weight(1f).semantics { heading() },
                style = headline.copy(color = palette.onInk, lineHeight = 1.3.em),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(8.sp, headline.fontSize),
            )
            IconButton({ onChange(month.minusMonths(1)) }, Modifier.size(48.dp)) {
                Icon(painterResource(R.drawable.ic_previous), stringResource(R.string.previous_month), tint = palette.onInk)
            }
            IconButton({ onChange(month.plusMonths(1)) }, Modifier.size(48.dp)) {
                Icon(painterResource(R.drawable.ic_next), stringResource(R.string.next_month), tint = palette.onInk)
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            when (totals) {
                null -> Unit
                is Load.Ready -> MonthlyTotals(totals.data)
                Load.Loading -> CircularProgressIndicator(color = palette.onInk)
                Load.Error -> {
                    Text(stringResource(R.string.totals_failed), color = palette.onInk)
                    TextButton(
                        onClick = retry,
                        modifier = Modifier.heightIn(min = 48.dp),
                        colors = ButtonDefaults.textButtonColors(contentColor = palette.onInk),
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        Text(stringResource(R.string.retry))
                    }
                }
            }
            if (chart != null) {
                DayChart(chart, monthName, selected, animate, onShown, onDay)
            }
        }
    }
}

@Composable
private fun MonthlyTotals(totals: Totals) {
    val palette = MaterialTheme.trackit
    Text(
        stringResource(R.string.spent),
        Modifier.padding(top = 12.dp, bottom = 2.dp),
        color = palette.onInkMuted,
        style = MaterialTheme.typography.titleSmall,
    )
    val display = MaterialTheme.typography.displayLarge
    BasicText(
        formatIdr(totals.spentIdr),
        style = display.copy(color = palette.onInk, lineHeight = 1.15.em),
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(5.sp, display.fontSize),
    )
    val received = MaterialTheme.typography.titleMedium
    val label = stringResource(R.string.received)
    BasicText(
        buildAnnotatedString {
            withStyle(SpanStyle(color = palette.onInkMuted)) { append(label) }
            append("  ")
            append(formatIdr(totals.receivedIdr, Direction.IN))
        },
        Modifier.padding(top = 6.dp),
        style = received.copy(color = palette.onInk, lineHeight = 1.4.em),
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(4.sp, received.fontSize),
    )
}

@Composable
private fun DayChart(
    chart: SpendingChart,
    monthName: String,
    selected: Int,
    animate: Boolean,
    onShown: () -> Unit,
    onDay: (Int) -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val peak = chart.peak
    val summary = stringResource(
        R.string.chart_summary,
        peak?.date?.format(DateTimeFormatter.ofPattern("d MMMM", locale)) ?: monthName,
        peak?.formattedSpent ?: formatIdr(0),
    )
    val days = chart.days.size
    val tap = rememberUpdatedState(onDay)
    val growth = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(growth) {
        if (growth.value == 0f) {
            onShown()
            growth.animateTo(1f, tween(450, easing = LinearEasing))
        }
    }
    Column(
        Modifier.fillMaxWidth().padding(top = 18.dp)
            .clearAndSetSemantics { contentDescription = summary }
            .pointerInput(days, chart.visible.size) {
                detectTapGestures { offset ->
                    val day = (offset.x * days / size.width).toInt().coerceIn(0, days - 1) + 1
                    if (day <= chart.visible.size) tap.value(day)
                }
            },
    ) {
        if (peak != null && peak.spent.toDouble() > chart.ceiling) {
            val amount = shortAmount(peak.spent, stringResource(R.string.thousand_short), locale)
            ChartLabels(days, listOf(peak.date.dayOfMonth), amount = amount)
        }
        Stacks(chart) { growth.value }
        ChartLabels(days, listOf(1, 5, 10, 15, 20, 25, days), selected = selected)
    }
}

@Composable
private fun Stacks(chart: SpendingChart, growth: () -> Float) {
    val palette = MaterialTheme.trackit
    val heights = remember(chart) { chart.visible.map(chart::segmentHeightsDp) }
    Canvas(Modifier.fillMaxWidth().height(chart.heightDp.dp)) {
        val pitch = size.width / chart.days.size
        val width = minOf(8.dp.toPx(), pitch - 2.dp.toPx()).coerceAtLeast(1f)
        val radius = CornerRadius(2.dp.toPx())
        val gap = SegmentGap.dp.toPx()
        val elapsed = growth()
        chart.visible.forEachIndexed { index, day ->
            val x = (index + 0.5f) * pitch
            if (day.amounts.isEmpty()) {
                val r = 1.dp.toPx()
                drawCircle(palette.inkLine, r, Offset(x, size.height - r))
                return@forEachIndexed
            }
            val delay = 0.22f * index / (chart.days.size - 1)
            val progress = FastOutSlowInEasing.transform(((elapsed - delay) / 0.78f).coerceIn(0f, 1f))
            if (progress == 0f) return@forEachIndexed
            var bottom = size.height
            day.amounts.forEachIndexed { i, amount ->
                val height = heights[index][i].dp.toPx() * progress
                val color = Note.of(amount)?.let { palette.notesOnInk[it] } ?: palette.onInkMuted
                drawRoundRect(color, Offset(x - width / 2, bottom - height), Size(width, height), radius)
                bottom -= height + gap * progress
            }
            if (day.spent.toDouble() > chart.ceiling) {
                val top = size.height * (1f - progress)
                drawLine(
                    palette.ink,
                    Offset(x - width / 2, top + 13.dp.toPx() * progress),
                    Offset(x + width / 2, top + 7.dp.toPx() * progress),
                    strokeWidth = 3.dp.toPx() * progress,
                )
            }
        }
    }
}

/** The last number can extend into the page margin. Keep the wider peak amount
 * inside the plot. When a tapped day is close to a tick it takes that tick's place. */
@Composable
private fun ChartLabels(days: Int, ticks: List<Int>, selected: Int = 0, amount: String? = null) {
    val palette = MaterialTheme.trackit
    val numbers = if (selected in 1..days && selected !in ticks) ticks + selected else ticks
    Layout(
        modifier = Modifier.fillMaxWidth().padding(
            top = if (amount == null) 7.dp else 0.dp,
            bottom = if (amount == null) 0.dp else 4.dp,
        ),
        content = {
            numbers.forEach { day ->
                Text(
                    amount ?: day.toString(),
                    style = MaterialTheme.typography.labelSmall.tabular,
                    color = if (amount != null || day == selected) palette.onInk else palette.onInkMuted,
                )
            }
        },
    ) { children, constraints ->
        val width = constraints.maxWidth
        val labels = children.map { it.measure(Constraints(maxWidth = width)) }
        val pitch = width.toFloat() / days
        val margin = if (amount == null) 16.dp.roundToPx() else 0
        val lefts = labels.mapIndexed { i, label ->
            ((numbers[i] - 0.5f) * pitch - label.width / 2f).roundToInt()
                .coerceIn(-margin, width + margin - label.width)
        }
        val active = numbers.indexOf(selected)
        val gap = 3.dp.roundToPx()
        layout(width, labels.maxOf { it.height }) {
            labels.forEachIndexed { i, label ->
                if (active < 0 || i == active ||
                    lefts[i] + label.width + gap <= lefts[active] ||
                    lefts[i] >= lefts[active] + labels[active].width + gap
                ) {
                    label.place(lefts[i], 0)
                }
            }
        }
    }
}
