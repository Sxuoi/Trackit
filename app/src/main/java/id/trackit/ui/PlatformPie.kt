package id.trackit.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.trackit.R
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private val CoinSize = 124.dp
private val Rim = 1.25.dp
private val Reed = 2.5.dp
private val DiscRadius = CoinSize / 2 - Rim - Reed - 3.dp
private val SliceGap = 2.dp

@Composable
internal fun PlatformSpending(shares: List<PlatformShare>, modifier: Modifier = Modifier) {
    if (shares.isEmpty()) return
    val shades = MaterialTheme.trackit.pie
    val colors = shares.mapIndexed { i, share -> if (share.name == null) shades.last() else shades[i] }
    // A new payment can reorder the ranking. An empty name represents Others, null clears selection.
    var selectedName by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = shares.indexOfFirst { it.name.orEmpty() == selectedName }
    val toggle: (Int) -> Unit = { selectedName = if (selected == it) null else shares[it].name.orEmpty() }
    Column(modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 22.dp)) {
        Text(
            stringResource(
                if (shares.size == 1) R.string.platform_only else R.string.platform_most,
                requireNotNull(shares.first().name),
            ),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
        val listMinimum = 190.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 14.dp)) {
            if (maxWidth >= CoinSize + 20.dp + listMinimum) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    PlatformCoin(shares, colors, selected, toggle)
                    PlatformList(shares, colors, selected, toggle, Modifier.weight(1f))
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    PlatformCoin(shares, colors, selected, toggle)
                    PlatformList(shares, colors, selected, toggle, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

// Angles are clockwise from noon in both the drawing and the hit test.
private fun radial(degrees: Float): Offset {
    val radians = degrees * PI / 180
    return Offset(sin(radians).toFloat(), -cos(radians).toFloat())
}

private data class Slice(val start: Float, val sweep: Float) {
    val direction = radial(start + sweep / 2)
    val leading = radial(start)
    val trailing = radial(start + sweep)

    fun contains(point: Offset, radius: Float): Boolean {
        if (point.getDistance() > radius) return false
        val angle = (atan2(point.x, -point.y) * 180 / PI + 360) % 360
        return angle >= start && angle < start + sweep
    }
}

private fun coinSlices(shares: List<PlatformShare>): List<Slice> {
    if (shares.size == 1) return listOf(Slice(0f, 360f))
    val total = shares.sumOf { it.spent }.toDouble()
    // Leave three visible degrees at the edge even after painting the two half-gaps.
    val minimum = 3.0 + 2 * asin(SliceGap.value / (2.0 * DiscRadius.value)) * 180 / PI
    val sweeps = DoubleArray(shares.size) { (360 * shares[it].spent.toDouble() / total).coerceAtLeast(minimum) }
    val largest = shares.indices.maxBy { shares[it].spent }
    sweeps[largest] -= sweeps.sum() - 360
    var start = 0.0
    return sweeps.map { sweep ->
        val slice = Slice(start.toFloat(), sweep.toFloat())
        start += sweep
        slice
    }
}

private val reeds = List(96) { radial(360f * it / 96) }

@Composable
private fun PlatformCoin(
    shares: List<PlatformShare>,
    colors: List<Color>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    val slices = remember(shares) { coinSlices(shares) }
    val paper = MaterialTheme.colorScheme.surface
    val rim = MaterialTheme.trackit.pie[1]
    val tap by rememberUpdatedState(onSelect)
    val shifts = slices.indices.map { i ->
        animateFloatAsState(if (i == selected) 4f else 0f, tween(180), label = "Slice offset")
    }
    val opacity = slices.indices.map { i ->
        animateFloatAsState(if (selected < 0 || i == selected) 1f else 0.35f, tween(180), label = "Slice ink")
    }
    Canvas(
        Modifier.size(CoinSize).pointerInput(slices) {
            detectTapGestures { position ->
                val point = position - Offset(size.width / 2f, size.height / 2f)
                val hit = slices.indices.firstOrNull { i ->
                    val slice = slices[i]
                    slice.contains(point - slice.direction * shifts[i].value.dp.toPx(), DiscRadius.toPx())
                }
                if (hit != null) tap(hit)
            }
        },
    ) {
        val edge = size.minDimension / 2 - Rim.toPx()
        drawCircle(rim, edge + Rim.toPx() / 2, style = Stroke(Rim.toPx()))
        for (tick in reeds) {
            drawLine(rim, center + tick * edge, center + tick * (edge - Reed.toPx()), strokeWidth = 0.8.dp.toPx())
        }

        val radius = DiscRadius.toPx()
        val diameter = Size(radius * 2, radius * 2)
        slices.forEachIndexed { i, slice ->
            val origin = center + slice.direction * shifts[i].value.dp.toPx()
            if (slices.size == 1) {
                drawCircle(colors[i], radius, origin)
            } else {
                drawArc(
                    colors[i], slice.start - 90f, slice.sweep, useCenter = true,
                    topLeft = origin - Offset(radius, radius), size = diameter, alpha = opacity[i].value,
                )
                drawLine(paper, origin, origin + slice.leading * radius, strokeWidth = SliceGap.toPx())
                drawLine(paper, origin, origin + slice.trailing * radius, strokeWidth = SliceGap.toPx())
            }
        }
    }
}

@Composable
private fun PlatformList(
    shares: List<PlatformShare>,
    colors: List<Color>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier,
) {
    val measurer = rememberTextMeasurer(cacheSize = shares.size * 3)
    val density = LocalDensity.current
    val nameStyle = MaterialTheme.typography.bodyMedium
    val amountStyle = MaterialTheme.typography.bodySmall.tabular.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val percentStyle = MaterialTheme.typography.labelLarge.tabular
    fun rankWeight(i: Int) = if (i == 0) FontWeight.Bold else percentStyle.fontWeight
    val percents = shares.map {
        // Both patterns use %% for the percent sign, including the one with no digits to substitute.
        stringResource(if (it.percent == 0) R.string.percent_below_one else R.string.percent, it.percent)
    }
    val widest = percents.mapIndexed { i, text ->
        measurer.measure(text, percentStyle.copy(fontWeight = rankWeight(i))).size.width
    }.max()
    val percentWidth = with(density) { widest.toDp() }
    BoxWithConstraints(modifier) {
        // Swatch, the space after it, and two gutters between the three text columns.
        val available = constraints.maxWidth - widest - with(density) { 10.dp.roundToPx() + 3 * 8.dp.roundToPx() }
        Column(Modifier.fillMaxWidth()) {
            shares.forEachIndexed { i, share ->
                val name = share.name ?: stringResource(R.string.platform_others)
                val amount = formatIdr(share.spent)
                val spoken = stringResource(R.string.platform_spoken, name, amount, percents[i])
                val style = if (i == 0) nameStyle.copy(fontWeight = FontWeight.Bold) else nameStyle
                val inline = measurer.measure(name, style, softWrap = false).size.width +
                    measurer.measure(amount, amountStyle, softWrap = false).size.width <= available
                // A tapped slice can be tiny, so the list points at it as well.
                val ink by animateFloatAsState(if (selected < 0 || i == selected) 1f else 0.45f, tween(180), label = "Row ink")
                Column(
                    Modifier.fillMaxWidth().heightIn(min = 36.dp)
                        .selectable(selected = i == selected, onClick = { onSelect(i) })
                        .clearAndSetSemantics { contentDescription = spoken }
                        .graphicsLayer { alpha = ink }
                        .padding(vertical = 5.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Spacer(Modifier.size(10.dp).background(colors[i], RoundedCornerShape(2.dp)))
                        Text(
                            name, Modifier.weight(1f).alignByBaseline(),
                            style = style, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            autoSize = TextAutoSize.StepBased(8.5.sp, style.fontSize),
                        )
                        if (inline) BasicText(amount, Modifier.alignByBaseline(), style = amountStyle)
                        Text(
                            percents[i], Modifier.width(percentWidth).alignByBaseline(),
                            style = percentStyle, fontWeight = rankWeight(i), textAlign = TextAlign.End,
                        )
                    }
                    if (!inline) {
                        BasicText(
                            amount, Modifier.padding(start = 18.dp),
                            style = amountStyle.copy(lineHeight = 1.4.em), maxLines = 1,
                            autoSize = TextAutoSize.StepBased(4.sp, amountStyle.fontSize),
                        )
                    }
                }
            }
        }
    }
}
