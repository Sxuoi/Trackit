package id.trackit.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.trackit.R
import kotlinx.coroutines.launch

private const val PreviewSize = 5
private val CountGap = 12.dp
private val BarHeight = 4.dp

@Composable
internal fun PayeeSpending(payees: List<PayeeTotal>, modifier: Modifier = Modifier) {
    val namedCount = payees.count { it.name != null }
    if (namedCount == 0) return
    var expanded by rememberSaveable { mutableStateOf(false) }
    val showMore: () -> Unit = { expanded = true }
    val canExpand = namedCount > PreviewSize + 1
    val collapsed = canExpand && !expanded
    val largest = payees.maxOf { it.spent }.toDouble()
    val more = if (canExpand) {
        // The unnamed entry, if present, is always last and never part of the summary.
        val hidden = payees.subList(PreviewSize, namedCount)
        PayeeTotal(
            stringResource(R.string.payees_more, hidden.size),
            hidden.sumOf { it.payments },
            hidden.sumOf { it.spent },
        )
    } else null
    val rows = if (collapsed) payees.take(PreviewSize) + listOfNotNull(more) + payees.drop(namedCount) else payees

    // Closing a long list from its end would leave the reader somewhere in the days below, so return to the title first.
    val scope = rememberCoroutineScope()
    val title = remember { BringIntoViewRequester() }
    val clearance = WindowInsets.statusBars.getTop(LocalDensity.current) + with(LocalDensity.current) { 16.dp.toPx() }
    val showFewer: () -> Unit = {
        scope.launch {
            try {
                title.bringIntoView(Rect(0f, -clearance, 1f, 1f))
            } finally {
                expanded = false
            }
        }
    }

    val paymentsText: @Composable (PayeeTotal) -> String = {
        pluralStringResource(R.plurals.payee_payments, it.payments, it.payments)
    }
    val counts = rows.map { paymentsText(it) }
    val countStyle = MaterialTheme.typography.bodySmall.tabular
    val measurer = rememberTextMeasurer()
    // Measure the summary even while it is hidden, so the bars keep their scale when the list opens.
    val widest = (counts + listOfNotNull(more).map { paymentsText(it) }).distinct()
        .maxOf { measurer.measure(it, countStyle).size.width }
    val countWidth = with(LocalDensity.current) { widest.toDp() }
    BoxWithConstraints(modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 28.dp)) {
        // If the count has to wrap, leave enough room to still compare the bars.
        val columnWidth = if (countWidth + CountGap + BarHeight <= maxWidth) countWidth else maxWidth * 0.75f
        Column {
            Text(
                stringResource(R.string.payees_title),
                Modifier.bringIntoViewRequester(title).padding(bottom = 10.dp).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            rows.forEachIndexed { index, payee ->
                PayeeRow(
                    payee, counts[index], columnWidth,
                    fraction = (payee.spent.toDouble() / largest).toFloat(),
                    first = index == 0,
                    onClick = if (collapsed && index == PreviewSize) showMore else null,
                )
                if (canExpand && expanded && index == namedCount - 1) {
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .clickable(role = Role.Button, onClick = showFewer)
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            stringResource(R.string.payees_fewer),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PayeeRow(
    payee: PayeeTotal,
    payments: String,
    countWidth: Dp,
    fraction: Float,
    first: Boolean,
    onClick: (() -> Unit)?,
) {
    val name = payee.name ?: stringResource(R.string.payees_unnamed)
    val amount = formatIdr(payee.spent)
    val spoken = stringResource(R.string.payee_spoken, name, amount, payments)
    val body = MaterialTheme.typography.bodyMedium
    val nameStyle = when {
        onClick != null -> MaterialTheme.typography.labelLarge.copy(color = MaterialTheme.colorScheme.primary)
        first -> body.copy(fontWeight = FontWeight.Bold)
        else -> body
    }
    val action = if (onClick == null) Modifier else {
        Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick)
    }
    Column(
        Modifier.fillMaxWidth().then(action)
            .clearAndSetSemantics { contentDescription = spoken }
            .padding(vertical = 8.dp),
    ) {
        LedgerLine(nameStyle.lineHeight, keepEndAlignment = true) {
            Text(name, style = nameStyle)
            BasicText(
                amount,
                style = body.tabular.copy(color = MaterialTheme.colorScheme.onSurface, lineHeight = 1.4.em),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(4.sp, body.fontSize),
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                if (onClick == null) PayeeBar(fraction, dashed = payee.name == null)
            }
            Text(
                payments, Modifier.padding(start = CountGap).width(countWidth),
                style = MaterialTheme.typography.bodySmall.tabular,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
            )
        }
    }
}

@Composable
private fun PayeeBar(fraction: Float, dashed: Boolean) {
    val ink = MaterialTheme.trackit.pie[if (dashed) 2 else 0]
    Canvas(Modifier.fillMaxWidth().height(BarHeight)) {
        val length = (size.width * fraction).coerceAtLeast(size.height)
        // Fit whole dashes so the last rounded end lands at the scaled amount.
        val pieces = if (dashed) (length / 12.dp.toPx()).toInt() + 1 else 1
        val gap = 4.dp.toPx()
        val width = (length - (pieces - 1) * gap) / pieces
        repeat(pieces) { i ->
            drawRoundRect(
                ink, Offset(i * (width + gap), 0f), Size(width, size.height),
                cornerRadius = CornerRadius(size.height / 2),
            )
        }
    }
}
