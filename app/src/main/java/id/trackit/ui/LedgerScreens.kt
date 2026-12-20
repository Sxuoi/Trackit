package id.trackit.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.trackit.R
import id.trackit.core.Direction
import id.trackit.core.SourceApps
import id.trackit.core.TxType
import id.trackit.domain.Transaction
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal val TxType.label: Int
    get() = when (this) {
        TxType.PAYMENT -> R.string.payment
        TxType.TRANSFER -> R.string.transfer
        TxType.WALLET_TOP_UP -> R.string.wallet_top_up
        TxType.CASH_WITHDRAWAL -> R.string.withdrawal
        TxType.REFUND -> R.string.refund
        TxType.FEE -> R.string.fee
        TxType.OTHER -> R.string.other
    }

@Composable
private fun sourceTime(source: String, millis: Long, zone: ZoneId, includeDate: Boolean): String {
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale, includeDate) {
        val format = if (includeDate) {
            DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        } else {
            DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
        }
        format.withLocale(locale)
    }
    val time = Instant.ofEpochMilli(millis).atZone(zone).format(formatter)
    return stringResource(R.string.source_time, SourceApps.find(source)?.displayName ?: source, time)
}

@Composable
internal fun SourceLine(source: String, millis: Long, zone: ZoneId, includeDate: Boolean = true) {
    Text(
        sourceTime(source, millis, zone, includeDate),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun TransactionsScreen(model: LedgerViewModel, zone: ZoneId) {
    val month = model.month
    var retry by rememberSaveable { mutableIntStateOf(0) }
    var shown by rememberSaveable { mutableStateOf(emptyList<String>()) }
    // The next day's dot should appear even if no new transaction arrives.
    val today by produceState(LocalDate.now(zone), zone) {
        while (true) {
            val now = ZonedDateTime.now(zone)
            value = now.toLocalDate()
            val tomorrow = value.plusDays(1).atStartOfDay(zone)
            delay(tomorrow.toInstant().toEpochMilli() - now.toInstant().toEpochMilli())
        }
    }
    key(month, zone, retry) {
        val flow = remember { model.ledger(zone) }
        val load by flow.collectAsStateWithLifecycle(initialValue = Load.Loading)
        val ledger = (load as? Load.Ready)?.data
        val chart = remember(ledger?.rows, today) {
            ledger?.let { SpendingChart(month, it.rows, zone, today) }
        }
        // Keep the restored scroll position separate from the short loading list.
        val state = key(ledger != null) { rememberLazyListState() }
        val scope = rememberCoroutineScope()
        var selected by rememberSaveable { mutableIntStateOf(0) }
        val topInset = WindowInsets.statusBars.getTop(LocalDensity.current)
        val onInk by remember(state, topInset) {
            derivedStateOf {
                val first = state.layoutInfo.visibleItemsInfo.firstOrNull()
                first == null || (first.index == 0 && first.offset + first.size > topInset)
            }
        }
        val atTop by remember(state) {
            derivedStateOf { state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset == 0 }
        }
        if (onInk) LightStatusBarIcons()
        Box(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = PaddingValues(bottom = 28.dp)) {
                item(key = "header") {
                    LedgerHeader(
                        month = month,
                        onChange = { model.month = it },
                        totals = ledger?.totals,
                        retry = { retry++ },
                        chart = chart,
                        selected = selected,
                        animate = month.toString() !in shown,
                        onShown = { shown = shown + month.toString() },
                        onDay = { day ->
                            selected = day
                            chart?.headingIndex(day)?.let { index ->
                                scope.launch { state.scrollToItem(index, -topInset) }
                            }
                        },
                    )
                }
                when {
                    load == Load.Loading -> item {
                        Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                    load == Load.Error -> item { LoadError(R.string.load_failed) { retry++ } }
                    ledger?.rows.isNullOrEmpty() -> item { EmptyMonth() }
                    chart != null -> {
                        if (chart.shares.isNotEmpty()) {
                            item(key = "platforms") {
                                Column {
                                    PlatformSpending(chart.shares)
                                    PayeeSpending(chart.payees)
                                }
                            }
                        }
                        for (day in chart.days.asReversed()) {
                            if (day.rows.isEmpty()) continue
                            item(key = day.date.toString()) { DayHeading(day) }
                            items(day.rows, key = { it.id }) { row -> TransactionRow(row, zone, model) }
                        }
                        item(key = "note-colours") { NoteKey() }
                    }
                }
            }
            // Keep scrolled text out from underneath the system clock and icons.
            if (!atTop) Spacer(
                Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars)
                    .background(if (onInk) MaterialTheme.trackit.ink else MaterialTheme.colorScheme.surface),
            )
        }
    }
}

@Composable
private fun DayHeading(day: DayStack) {
    val locale = LocalConfiguration.current.locales[0]
    val format = remember(locale) { DateTimeFormatter.ofPattern("EEEE, d MMMM", locale) }
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 5.dp)) {
        LedgerLine(MaterialTheme.typography.titleSmall.lineHeight, keepEndAlignment = true) {
            Text(
                day.date.format(format),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (day.spent.signum() > 0) {
                val style = MaterialTheme.typography.bodySmall.tabular
                BasicText(
                    stringResource(R.string.day_total, day.formattedSpent),
                    style = style.copy(color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 1.4.em),
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(4.sp, style.fontSize),
                )
            }
        }
    }
}

/** Give the figure its natural width if the name can fit beside it in two lines.
 * Exceptionally long names can still wrap freely once they have the full width. */
@Composable
internal fun LedgerLine(lineHeight: TextUnit, keepEndAlignment: Boolean = false, content: @Composable () -> Unit) {
    Layout(content = content, modifier = Modifier.fillMaxWidth()) { children, constraints ->
        val width = constraints.maxWidth
        val leading = children.first()
        val trailing = children.getOrNull(1)
        val amountWidth = trailing?.maxIntrinsicWidth(Constraints.Infinity) ?: 0
        val available = width - amountWidth - 12.dp.roundToPx()
        val line = lineHeight.roundToPx()
        val beside = trailing != null && available >= minOf(line, leading.maxIntrinsicWidth(Constraints.Infinity)) &&
            leading.minIntrinsicHeight(available) <= 2 * line + 2
        val name = leading.measure(Constraints(maxWidth = if (beside) available else width))
        val amount = trailing?.measure(Constraints(maxWidth = if (beside) amountWidth else width))
        val baselineOffset = if (beside && amount != null) name[FirstBaseline] - amount[FirstBaseline] else 0
        val nameY = maxOf(0, -baselineOffset)
        val amountY = if (beside) maxOf(0, baselineOffset) else name.height
        layout(width, maxOf(nameY + name.height, amountY + (amount?.height ?: 0))) {
            name.placeRelative(0, nameY)
            if (amount != null) {
                amount.placeRelative(if (beside || keepEndAlignment) width - amount.width else 0, amountY)
            }
        }
    }
}

@Composable
private fun TransactionRow(row: Transaction, zone: ZoneId, model: LedgerViewModel) {
    val duplicate = row.duplicateOfId != null
    val opacity = if (duplicate) 0.68f else 1f
    val name = row.merchant?.takeIf { it.isNotBlank() }
        ?: row.bankCategory?.takeIf { it.isNotBlank() }
        ?: stringResource(row.type.label)
    val title = MaterialTheme.typography.titleMedium
    val noteTop = with(LocalDensity.current) { ((title.lineHeight.toDp() - 22.dp) / 2).coerceAtLeast(0.dp) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clickable(enabled = !model.busy, onClickLabel = stringResource(R.string.edit_transaction)) {
                model.edit(row)
            }
            // The duplicate action brings its own touch-target space.
            .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = if (duplicate) 0.dp else 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        NoteMark(row.amountIdr, row.direction, Modifier.padding(top = noteTop).size(40.dp, 22.dp).alpha(opacity))
        Column(Modifier.weight(1f)) {
            Column(Modifier.alpha(opacity)) {
                LedgerLine(title.lineHeight) {
                    Text(name, style = title)
                    val spoken = stringResource(
                        if (row.direction == Direction.IN) R.string.spoken_income else R.string.spoken_expense,
                        formatIdr(row.amountIdr),
                    )
                    BasicText(
                        formatIdr(row.amountIdr, row.direction),
                        Modifier.clearAndSetSemantics { contentDescription = spoken },
                        style = title.tabular.copy(color = MaterialTheme.colorScheme.onSurface, lineHeight = 1.375.em),
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(5.sp, title.fontSize),
                    )
                }
                val source = sourceTime(row.sourcePackage, row.occurredAtMillis, zone, includeDate = false)
                Text(
                    if (row.excludedFromTotals) {
                        stringResource(R.string.source_time, source, stringResource(R.string.not_counted))
                    } else source,
                    Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (duplicate) DuplicateAction(row.id, model)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DuplicateAction(id: Long, model: LedgerViewModel) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.possible_duplicate),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(
            onClick = { model.count(id) },
            enabled = !model.busy,
            modifier = Modifier.heightIn(min = 48.dp),
            contentPadding = PaddingValues(0.dp),
        ) {
            Text(stringResource(R.string.count_it))
        }
    }
    if (model.failedDuplicateId == id) WriteError()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteKey() {
    val locale = LocalConfiguration.current.locales[0]
    val pattern = stringResource(R.string.thousand_short)
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        HorizontalDivider(Modifier.padding(top = 20.dp, bottom = 18.dp), thickness = Dp.Hairline)
        Text(
            stringResource(R.string.note_colours), Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
        )
        FlowRow(
            Modifier.padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            for (note in Note.entries) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NoteMark(note.value, Direction.OUT, Modifier.size(24.dp, 13.dp), corner = 2.dp)
                    Text(
                        shortAmount(note.value.toBigInteger(), pattern, locale),
                        style = MaterialTheme.typography.labelMedium.tabular,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Text(
            stringResource(R.string.note_colours_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EmptyMonth() {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 40.dp)) {
        NoteMark(0L, Direction.IN, Modifier.size(96.dp, 53.dp), corner = 6.dp)
        Spacer(Modifier.height(20.dp))
        Text(
            stringResource(R.string.empty_title),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            stringResource(R.string.no_transactions),
            Modifier.padding(top = 6.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun WriteError() {
    Text(stringResource(R.string.write_failed), color = MaterialTheme.colorScheme.error)
}

@Composable
internal fun EmptyMessage(message: Int) {
    Text(
        stringResource(message),
        Modifier.padding(20.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun <T> LoadContent(load: Load<T>, retry: () -> Unit, content: @Composable (T) -> Unit) {
    when (load) {
        Load.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        Load.Error -> LoadError(R.string.load_failed, retry)
        is Load.Ready -> content(load.data)
    }
}

@Composable
internal fun LoadError(message: Int, retry: () -> Unit) {
    Column(Modifier.padding(20.dp)) {
        Text(stringResource(message), color = MaterialTheme.colorScheme.error)
        TextButton(onClick = retry, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.retry))
        }
    }
}
