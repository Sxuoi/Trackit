package id.trackit.ui

import id.trackit.core.Direction
import id.trackit.core.SourceApps
import id.trackit.domain.Transaction
import java.math.BigInteger
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale

internal fun formatIdr(amount: Long, direction: Direction? = null): String = buildString {
    when (direction) {
        Direction.IN -> append('+')
        Direction.OUT -> append('−')
        null -> Unit
    }
    appendRupiah(amount.toString())
}

private fun StringBuilder.appendRupiah(digits: String) {
    append("Rp").append(groupDigits(digits))
}

internal fun formatIdr(amount: BigInteger): String = buildString { appendRupiah(amount.toString()) }

private fun dotBefore(index: Int, length: Int) = index in 1 until length && (length - index) % 3 == 0

internal fun groupDigits(digits: String): String = buildString {
    digits.forEachIndexed { index, digit ->
        if (dotBefore(index, digits.length)) append('.')
        append(digit)
    }
}

/** Where a cursor at [offset] in [length] plain digits belongs in the grouped text: after a dot, never before it. */
internal fun groupedOffset(length: Int, offset: Int): Int = offset + (1..offset).count { dotBefore(it, length) }

internal fun String.isAmountInput(): Boolean = all { it in '0'..'9' }

internal fun parseAmount(input: String): Long? =
    input.takeIf { it.isAmountInput() }?.toLongOrNull()?.takeIf { it > 0 }

internal data class MonthRange(val fromMillis: Long, val toMillis: Long)

internal fun monthRange(month: YearMonth, zone: ZoneId): MonthRange {
    fun start(value: YearMonth) = value.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
    return MonthRange(start(month), start(month.plusMonths(1)))
}

// groupBy preserves the repository's newest-first order within and across days.
internal fun groupByDay(rows: List<Transaction>, zone: ZoneId): Map<LocalDate, List<Transaction>> =
    rows.groupBy { Instant.ofEpochMilli(it.occurredAtMillis).atZone(zone).toLocalDate() }

private fun Transaction.countsAsSpending() =
    direction == Direction.OUT && duplicateOfId == null && !excludedFromTotals

// A daily sum can exceed Long even when every transaction is valid. Keep the exact
// value for labels and only use floating point for the chart's proportions.
internal data class DayStack(val date: LocalDate, val rows: List<Transaction>) {
    val amounts = rows.filter(Transaction::countsAsSpending).map { it.amountIdr }.sortedDescending()
    val spent = amounts.sumOf { it.toBigInteger() }
    val formattedSpent: String get() = formatIdr(spent)
}

internal data class PlatformShare(val name: String?, val spent: BigInteger, val percent: Int)

internal fun platformShares(rows: List<Transaction>): List<PlatformShare> {
    val byPackage = mutableMapOf<String, BigInteger>()
    for (row in rows) {
        if (!row.countsAsSpending()) continue
        val source = row.sourcePackage
        byPackage[source] = (byPackage[source] ?: BigInteger.ZERO) + row.amountIdr.toBigInteger()
    }
    val total = byPackage.values.sumOf { it }
    if (total.signum() == 0) return emptyList()

    // Walk the catalogue in order. Keeping unknown packages separate also prevents
    // a package named like a family from being counted as part of that family.
    val ranked = buildList {
        for (family in SourceApps.all.groupBy { it.family }.values) {
            val first = family.firstOrNull { it.packageName in byPackage } ?: continue
            val spent = family.sumOf { byPackage.remove(it.packageName) ?: BigInteger.ZERO }
            add(PlatformShare(first.displayName, spent, 0))
        }
        for ((source, spent) in byPackage) add(PlatformShare(source, spent, 0))
    }.sortedWith(compareByDescending<PlatformShare> { it.spent }.thenBy { it.name })
    val shares = if (ranked.size <= 6) ranked else {
        ranked.take(5) + PlatformShare(null, ranked.drop(5).sumOf { it.spent }, 0)
    }

    // Round after combining Others. Each remaining point goes to a different share.
    val parts = shares.map { (it.spent * 100.toBigInteger()).divideAndRemainder(total) }
    val remaining = 100 - parts.sumOf { it[0].toInt() }
    val extras = shares.indices.sortedWith(
        compareByDescending<Int> { parts[it][1] }.thenByDescending { shares[it].spent }.thenBy { it },
    ).take(remaining)
    return shares.mapIndexed { i, share ->
        share.copy(percent = parts[i][0].toInt() + if (i in extras) 1 else 0)
    }
}

internal data class PayeeTotal(val name: String?, val payments: Int, val spent: BigInteger)

private val merchantWhitespace = Regex("""[\s\p{Z}]+""")

internal fun payeeTotals(rows: List<Transaction>): List<PayeeTotal> {
    class Tally {
        var payments = 0
        var spent = BigInteger.ZERO
        val spellings = linkedMapOf<String, Int>()
    }

    val totals = mutableMapOf<String?, Tally>()
    for (row in rows) {
        if (!row.countsAsSpending()) continue
        val name = row.merchant?.trim()?.replace(merchantWhitespace, " ")?.takeIf { it.isNotEmpty() }
        val tally = totals.getOrPut(name?.lowercase(Locale.ROOT)) { Tally() }
        tally.payments++
        tally.spent += row.amountIdr.toBigInteger()
        if (name != null) tally.spellings[name] = (tally.spellings[name] ?: 0) + 1
    }
    if (totals.values.none { it.spent.signum() > 0 }) return emptyList()

    return totals.values.map { tally ->
        // Insertion order makes the first maximum the newest spelling in a tie.
        val name = tally.spellings.maxByOrNull { it.value }?.key
        PayeeTotal(name, tally.payments, tally.spent)
    }.sortedWith(
        compareBy<PayeeTotal> { it.name == null }
            .thenByDescending { it.spent }
            .thenByDescending { it.payments }
            .thenBy { it.name },
    )
}

internal fun shortAmount(amount: BigInteger, pattern: String, locale: Locale): String {
    if (amount < 1_000.toBigInteger()) return formatIdr(amount.toLong())
    return String.format(locale, pattern, (amount + 500.toBigInteger()) / 1_000.toBigInteger())
}

internal const val SegmentGap = 1.5f
private const val MinSegment = 2f

internal class SpendingChart(month: YearMonth, rows: List<Transaction>, zone: ZoneId, today: LocalDate) {
    val shares = platformShares(rows)
    val payees = payeeTotals(rows)
    val days: List<DayStack>
    val visible: List<DayStack>
    val peak: DayStack?
    val ceiling: Double
    val heightDp: Float

    init {
        val grouped = groupByDay(rows, zone)
        days = (1..month.lengthOfMonth()).map {
            val date = month.atDay(it)
            DayStack(date, grouped[date].orEmpty())
        }
        visible = days.takeWhile { it.date <= today }
        val spending = visible.filter { it.amounts.isNotEmpty() }.sortedBy { it.spent }
        peak = spending.lastOrNull()
        ceiling = if (spending.isEmpty()) 0.0 else {
            val lower = spending[(spending.size - 1) / 2].spent
            val upper = spending[spending.size / 2].spent
            val median = (lower + upper).toDouble() / 2
            minOf(spending.last().spent.toDouble(), 5 * median)
        }
        // Allow a particularly busy day to keep all of its transactions distinct.
        val count = spending.maxOfOrNull { it.amounts.size } ?: 0
        heightDp = maxOf(96f, count * MinSegment + (count - 1) * SegmentGap)
    }

    /** Header, optional shared platform and payee item, then each nonempty day newest first, including uncounted rows. */
    fun headingIndex(day: Int): Int? {
        var index = if (shares.isEmpty()) 1 else 2
        for (stack in days.asReversed()) {
            if (stack.rows.isEmpty()) continue
            if (stack.date.dayOfMonth <= day) return index
            index += 1 + stack.rows.size
        }
        return null
    }

    /** Reserve the gaps inside the scaled height. Give tiny payments their minimum
     * first, sharing the remaining space in proportion to the remaining payments. */
    fun segmentHeightsDp(stack: DayStack): FloatArray {
        val count = stack.amounts.size
        val heights = FloatArray(count)
        if (count == 0) return heights
        var remaining = stack.spent
        var space = heightDp * (remaining.toDouble() / ceiling).coerceAtMost(1.0) - (count - 1) * SegmentGap
        for (i in stack.amounts.indices.reversed()) {
            val amount = stack.amounts[i]
            val height = maxOf(MinSegment, (space * amount / remaining.toDouble()).toFloat())
            heights[i] = height
            space -= height
            remaining -= amount.toBigInteger()
        }
        return heights
    }
}
