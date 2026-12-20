package id.trackit.ui

import id.trackit.core.Direction
import id.trackit.core.TxType
import id.trackit.domain.Transaction
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LedgerFormatTest {
    private val jakarta = ZoneId.of("Asia/Jakarta")

    @Test fun rupiahUsesDotsAndExplicitSigns() {
        assertEquals("Rp0", formatIdr(0))
        assertEquals("Rp999", formatIdr(999))
        assertEquals("Rp50.000", formatIdr(50_000))
        assertEquals("+Rp1.234.567", formatIdr(1_234_567, Direction.IN))
        assertEquals("−Rp1.000", formatIdr(1_000, Direction.OUT))
        assertEquals("Rp9.223.372.036.854.775.807", formatIdr(Long.MAX_VALUE))
    }

    @Test fun parsesOnlyPositiveWholeRupiahWithoutLosingDigits() {
        assertEquals(50_000L, parseAmount("00050000"))
        assertEquals(Long.MAX_VALUE, parseAmount(Long.MAX_VALUE.toString()))
        for (input in listOf("", "0", "000", "-2", "+2", " 3", "3 ", "1.000", "12,50",
            "Rp500", "2a", "１２", "9223372036854775808")) {
            assertNull(input, parseAmount(input))
        }
    }

    @Test fun monthsMeetExactlyAtLocalMidnightAcrossYears() {
        val december = monthRange(YearMonth.of(2025, 12), jakarta)
        val january = monthRange(YearMonth.of(2026, 1), jakarta)
        assertEquals(millis("2025-11-30T17:00:00Z"), december.fromMillis)
        assertEquals(millis("2025-12-31T17:00:00Z"), december.toMillis)
        assertEquals(december.toMillis, january.fromMillis)
    }

    @Test fun rangesRespectLeapDaysAndDaylightSaving() {
        val leap = monthRange(YearMonth.of(2024, 2), ZoneOffset.UTC)
        assertEquals(29 * 86_400_000L, leap.toMillis - leap.fromMillis)
        val march = monthRange(YearMonth.of(2025, 3), ZoneId.of("America/New_York"))
        assertEquals(millis("2025-03-01T05:00:00Z"), march.fromMillis)
        assertEquals(millis("2025-04-01T04:00:00Z"), march.toMillis)
    }

    @Test fun groupingUsesLocalDayAndKeepsRowOrder() {
        val rows = listOf(
            row(3, "2026-01-01T02:00:00Z"),
            row(2, "2025-12-31T17:00:00Z"),
            row(1, "2025-12-31T16:59:59.999Z"),
        )
        val groups = groupByDay(rows, jakarta)
        assertEquals(listOf(LocalDate.of(2026, 1, 1), LocalDate.of(2025, 12, 31)), groups.keys.toList())
        assertEquals(listOf(rows.take(2), rows.takeLast(1)), groups.values.toList())
        assertEquals(rows.takeLast(2), groupByDay(rows, ZoneOffset.UTC)[LocalDate.of(2025, 12, 31)])
        assertEquals(emptyMap<LocalDate, List<Transaction>>(), groupByDay(emptyList(), jakarta))
    }

    private val february = YearMonth.of(2024, 2)

    private fun payment(day: Int, amount: Long) =
        row(day.toLong(), "2024-02-${day.toString().padStart(2, '0')}T05:00:00Z").copy(amountIdr = amount)

    private fun chart(vararg rows: Transaction) =
        SpendingChart(february, rows.toList(), jakarta, february.atEndOfMonth())

    @Test fun emptyFebruaryHasCalendarSlotsButNoPeakOrTarget() {
        val empty = chart()
        assertEquals(29, empty.days.size)
        assertEquals(29, empty.visible.size)
        assertEquals(0.0, empty.ceiling, 0.0)
        assertNull(empty.peak)
        assertNull(empty.headingIndex(29))
        val next = SpendingChart(february.plusYears(1), emptyList(), jakarta, february.atEndOfMonth())
        assertEquals(28, next.days.size)
        assertEquals(0, next.visible.size)
    }

    @Test fun oneSpendingDayUsesFullHeightInDescendingOrder() {
        val small = payment(29, 1_000)
        val large = payment(29, 2_000).copy(id = 30)
        val chart = chart(small, large)
        val last = chart.days.last()
        assertEquals(listOf(small, large), last.rows)
        assertEquals(listOf(2_000L, 1_000L), last.amounts)
        assertEquals(last, chart.peak)
        assertEquals(3_000.0, chart.ceiling, 0.0)
        val heights = chart.segmentHeightsDp(last)
        assertEquals(63f, heights[0], 0.001f)
        assertEquals(31.5f, heights[1], 0.001f)
    }

    @Test fun outlierIsCappedAtFiveTimesTheMedianOfSpendingDaysOnly() {
        val chart = chart(payment(29, 999_999_999), payment(20, 10_000), payment(8, 5_000))
        assertEquals(50_000.0, chart.ceiling, 0.0)
        assertEquals(29, chart.peak?.date?.dayOfMonth)
        assertEquals(96f, chart.segmentHeightsDp(chart.days.last()).single(), 0.001f)
        assertEquals(19.2f, chart.segmentHeightsDp(chart.days[19]).single(), 0.001f)
        assertEquals(9.6f, chart.segmentHeightsDp(chart.days[7]).single(), 0.001f)
    }

    @Test fun evenMedianUsesBothMiddleValuesAndTinyPaymentsStayVisible() {
        val even = chart(payment(29, 999_999_999), payment(20, 20_001), payment(8, 10_000), payment(1, 1))
        assertEquals(75_002.5, even.ceiling, 0.0)
        assertEquals(2f, even.segmentHeightsDp(even.days.first()).single(), 0.0f)
    }

    @Test fun busyDayFitsAllSegmentsAndGapsWithoutClipping() {
        val rows = List(30) { payment(1, 100).copy(id = it.toLong()) }
        val chart = SpendingChart(february, rows, jakarta, february.atEndOfMonth())
        val heights = chart.segmentHeightsDp(chart.days.first())
        assertEquals(30, heights.size)
        assertEquals(2f, heights.min(), 0.001f)
        assertEquals(chart.heightDp, heights.sum() + 29 * SegmentGap, 0.001f)
    }

    @Test fun ignoredRowsStillHaveHeadingsAndCountTowardsScrollIndices() {
        val chart = chart(
            payment(28, 90_000).copy(duplicateOfId = 1),
            payment(28, 80_000).copy(id = 30, excludedFromTotals = true),
            payment(14, 70_000).copy(direction = Direction.IN),
            payment(14, 2_500).copy(id = 31),
            payment(3, 1_000),
        )
        assertEquals(emptyList<Long>(), chart.days[27].amounts)
        assertEquals(listOf(2_500L), chart.days[13].amounts)
        assertEquals(2_500.0, chart.ceiling, 0.0)
        assertEquals(2, chart.headingIndex(29))
        assertEquals(2, chart.headingIndex(28))
        assertEquals(5, chart.headingIndex(27))
        assertEquals(8, chart.headingIndex(3))
        assertNull(chart.headingIndex(2))
    }

    @Test fun localMidnightDeterminesWhichBarsAreInTheMonthAndVisibleToday() {
        val rows = listOf(
            row(4, "2024-02-29T17:00:00Z"),
            row(3, "2024-02-01T17:00:00Z").copy(amountIdr = 500_000),
            row(2, "2024-01-31T17:00:00Z"),
            row(1, "2024-01-31T16:59:59.999Z"),
        )
        val chart = SpendingChart(february, rows, jakarta, february.atDay(1))
        assertEquals(listOf(2L), chart.visible.single().rows.map { it.id })
        assertEquals(500.0, chart.ceiling, 0.0)
        assertEquals(listOf(2L, 3L), chart.days.flatMap { day -> day.rows.map { it.id } })
        val utc = SpendingChart(february, rows, ZoneOffset.UTC, february.atDay(1))
        assertEquals(500_000.0, utc.ceiling, 0.0)
        assertEquals(4L, utc.days.last().rows.single().id)
    }

    @Test fun dailyTotalsRemainExactEvenWhenMonthlyTotalsOverflow() {
        val chart = chart(payment(1, Long.MAX_VALUE), payment(1, 1).copy(id = 2))
        val day = chart.days.first()
        assertEquals("Rp9.223.372.036.854.775.808", day.formattedSpent)
        val heights = chart.segmentHeightsDp(day)
        assertEquals(2f, heights.last(), 0.0f)
        assertEquals(96f, heights.sum() + SegmentGap, 0.001f)
    }

    @Test fun smallAmountsStayExactAndThousandsAreRoundedWithTheResourcePattern() {
        val indonesia = Locale.forLanguageTag("id-ID")
        assertEquals("Rp999", shortAmount(999.toBigInteger(), "%1\$drb", indonesia))
        assertEquals("1rb", shortAmount(1_000.toBigInteger(), "%1\$drb", indonesia))
        assertEquals("418rb", shortAmount(418_000.toBigInteger(), "%1\$drb", indonesia))
        assertEquals("418K", shortAmount(417_500.toBigInteger(), "%1\$dK", Locale.US))
    }

    private fun millis(time: String) = Instant.parse(time).toEpochMilli()

    private fun row(id: Long, time: String) = Transaction(
        id, 500, Direction.OUT, null, TxType.PAYMENT, null, "com.gojek.gopay",
        millis(time), null, false, "",
    )

    @Test
    fun cursorSurvivesGroupingInBothDirections() {
        assertEquals("", groupDigits(""))
        assertEquals("1.234.567", groupDigits("1234567"))
        for (length in 0..19) {
            val grouped = groupDigits("1".repeat(length))
            for (offset in 0..length) {
                val shown = groupedOffset(length, offset)
                assertEquals(offset, shown - grouped.take(shown).count { it == '.' })
            }
            assertEquals(grouped.length, groupedOffset(length, length))
        }
    }
}
