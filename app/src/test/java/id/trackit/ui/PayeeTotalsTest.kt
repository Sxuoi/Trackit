package id.trackit.ui

import id.trackit.core.Direction
import id.trackit.core.TxType
import id.trackit.domain.Transaction
import java.math.BigInteger
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PayeeTotalsTest {
    private fun pay(
        merchant: String?, amount: Long, direction: Direction = Direction.OUT, duplicateOf: Long? = null,
        excluded: Boolean = false, app: String = "id.dana", category: String? = null,
    ) = Transaction(0, amount, direction, merchant, TxType.PAYMENT, category, app, 0, duplicateOf, excluded, "")

    private fun totals(vararg rows: Transaction) = payeeTotals(rows.toList()).map { Triple(it.name, it.payments, it.spent.toLong()) }

    @Test
    fun ranksBySpentNotByNumberOfPayments() = assertEquals(
        listOf(Triple("Uniqlo", 1, 399_000L), Triple("Indomaret", 3, 60_000L)),
        totals(pay("Indomaret", 10_000), pay("Uniqlo", 399_000), pay("Indomaret", 20_000), pay("Indomaret", 30_000)),
    )

    @Test
    fun onePayeeAcrossSeveralApps() = assertEquals(
        listOf(Triple("Indomaret", 2, 30_000L)),
        totals(pay("Indomaret", 10_000, app = "com.shopeepay.id"), pay("Indomaret", 20_000, app = "id.co.bri.brimo")),
    )

    @Test
    fun onlyCountedSpendingIsIncluded() = assertEquals(
        listOf(Triple("Warteg", 1, 15_000L)),
        totals(
            pay("Warteg", 15_000), pay("Budi", 900_000, Direction.IN), pay("Warteg", 15_000, duplicateOf = 1),
            pay("DANA", 100_000, excluded = true), pay(null, 5_000, Direction.IN),
        ),
    )

    @Test
    fun caseAndSpacingDoNotSplitAPayee() = assertEquals(
        listOf(Triple("Kopi Kenangan", 4, 100_000L)),
        totals(
            pay("KOPI KENANGAN", 25_000), pay("Kopi Kenangan", 25_000), pay(" Kopi  Kenangan ", 25_000), pay("kopi kenangan", 25_000),
        ),
    )

    @Test
    fun equallyCommonSpellingsUseTheNewest() =
        assertEquals("INDOMARET", totals(pay("INDOMARET", 1_000), pay("Indomaret", 9_000)).single().first)

    @Test
    fun caseFoldingDoesNotFollowThePhoneLanguage() {
        val before = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.forLanguageTag("tr-TR"))
            assertEquals(1, totals(pay("INDOMARET", 1_000), pay("indomaret", 1_000)).size)
        } finally {
            java.util.Locale.setDefault(before)
        }
    }

    @Test
    fun branchesAreNotGuessedToBeTheSameShop() =
        assertEquals(2, totals(pay("Indomaret", 1_000), pay("Indomaret Tembalang", 1_000)).size)

    @Test
    fun unnamedPaymentsAreOneLastLineEvenWhenLargest() = assertEquals(
        listOf(Triple("Parkir", 1, 2_000L), Triple(null, 3, 506_500L)),
        totals(pay(null, 500_000), pay("Parkir", 2_000), pay("  ", 5_000), pay("", 1_500, category = "Admin")),
    )

    @Test
    fun tiesAreOrderedByPaymentsThenName() = assertEquals(
        listOf("C", "A", "B"),
        totals(pay("B", 2_000), pay("A", 2_000), pay("C", 1_000), pay("C", 1_000)).map { it.first },
    )

    @Test
    fun nothingIsLeftOutOfALongList() {
        val rows = (1..40).map { pay("Toko $it", it * 1_000L) } + pay(null, 7_000)
        val result = payeeTotals(rows)
        assertEquals(41, result.size)
        assertEquals(41, result.sumOf { it.payments })
        assertEquals(rows.sumOf { it.amountIdr }, result.sumOf { it.spent }.toLong())
    }

    @Test
    fun hugeAmountsDoNotOverflow() {
        val result = payeeTotals(listOf(pay("A", Long.MAX_VALUE), pay("a", Long.MAX_VALUE)))
        assertEquals(Long.MAX_VALUE.toBigInteger() * BigInteger.TWO, result.single().spent)
    }

    @Test
    fun nothingSpentMeansNoList() = assertTrue(payeeTotals(listOf(pay("Budi", 5_000, Direction.IN))).isEmpty())

    @Test
    fun addsUpToTheSameTotalAsThePlatformsAndTheDays() {
        val rows = listOf(
            pay("A", 10_000), pay("b", 20_000, app = "com.krom.android"), pay(null, 5_000), pay("B", 1_000, duplicateOf = 1),
            pay("A", 3_000, excluded = true), pay("C", 4_000, Direction.IN),
        )
        val chart = SpendingChart(YearMonth.of(1970, 1), rows, ZoneOffset.UTC, LocalDate.of(1970, 1, 31))
        assertEquals(35_000L, chart.payees.sumOf { it.spent }.toLong())
        assertEquals(chart.shares.sumOf { it.spent }, chart.payees.sumOf { it.spent })
        assertEquals(chart.days.sumOf { it.spent }, chart.payees.sumOf { it.spent })
    }
}
