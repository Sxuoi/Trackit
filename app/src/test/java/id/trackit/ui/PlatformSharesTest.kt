package id.trackit.ui

import id.trackit.core.Direction
import id.trackit.core.TxType
import id.trackit.domain.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformSharesTest {
    private val jago = "com.jago.digitalBanking"
    private val goPay = "com.gojek.gopay"
    private val gojek = "com.gojek.app"
    private val shopee = "com.shopee.id"
    private val dana = "id.dana"
    private val bri = "id.co.bri.brimo"
    private val krom = "com.krom.android"

    private fun spend(
        app: String, amount: Long, direction: Direction = Direction.OUT, duplicateOf: Long? = null, excluded: Boolean = false,
    ) = Transaction(0, amount, direction, null, TxType.PAYMENT, null, app, 0, duplicateOf, excluded, "")

    private fun shares(vararg rows: Transaction) =
        platformShares(rows.toList()).map { Triple(it.name, it.spent.toLong(), it.percent) }

    @Test
    fun largestPlatformComesFirst() = assertEquals(
        listOf(Triple("Bank Jago", 75_000L, 75), Triple("DANA", 25_000L, 25)),
        shares(spend(dana, 25_000), spend(jago, 50_000), spend(jago, 25_000)),
    )

    @Test
    fun onlyCountedSpendingIsIncluded() = assertEquals(
        listOf(Triple("DANA", 10_000L, 100)),
        shares(
            spend(dana, 10_000), spend(krom, 900_000, Direction.IN),
            spend(goPay, 31_000, duplicateOf = 1), spend(bri, 100_000, excluded = true),
        ),
    )

    @Test
    fun appsOfOnePlatformAreAddedUp() = assertEquals(
        listOf(Triple("GoPay", 60_000L, 60), Triple("Shopee", 40_000L, 40)),
        shares(spend(gojek, 20_000), spend(goPay, 40_000), spend(shopee, 40_000)),
    )

    @Test
    fun percentagesAlwaysAddUpToOneHundred() {
        assertEquals(listOf(34, 33, 33), shares(spend(dana, 1), spend(bri, 1), spend(jago, 1)).map { it.third })
        for (amounts in listOf(listOf(1L, 999_999L), listOf(5L, 5L, 5L, 5L, 5L, 5L), listOf(17L, 29L, 31L, 41L), listOf(1L, 1L, 1_000_000L))) {
            val apps = listOf(jago, goPay, dana, bri, krom, shopee)
            val result = platformShares(amounts.mapIndexed { i, amount -> spend(apps[i], amount) })
            assertEquals(amounts.toString(), 100, result.sumOf { it.percent })
            assertTrue(result.all { it.percent in 0..100 })
        }
    }

    @Test
    fun sixPlatformsKeepTheirNamesAndSevenBecomeOthers() {
        val six = listOf(jago, goPay, dana, bri, krom, shopee).mapIndexed { i, app -> spend(app, 60_000L - i * 1_000) }
        assertEquals(6, platformShares(six).count { it.name != null })
        val more = platformShares(six + spend("ovo.id", 2_000) + spend("com.bca", 1_000))
        assertEquals(6, more.size)
        assertEquals(null, more.last().name)
        // The sixth platform joins the two small ones.
        assertEquals(55_000L + 2_000 + 1_000, more.last().spent.toLong())
    }

    @Test
    fun hugeAmountsDoNotOverflow() {
        val result = platformShares(listOf(spend(jago, Long.MAX_VALUE), spend(jago, Long.MAX_VALUE), spend(dana, Long.MAX_VALUE)))
        assertEquals(Long.MAX_VALUE.toBigInteger() * 2.toBigInteger(), result.first().spent)
        assertEquals(listOf(67, 33), result.map { it.percent })
    }

    @Test
    fun nothingSpentMeansNoChart() = assertTrue(platformShares(listOf(spend(krom, 5_000, Direction.IN))).isEmpty())

    @Test
    fun unknownPackageIsStillShown() =
        assertEquals(listOf(Triple("com.example.bank", 5_000L, 100)), shares(spend("com.example.bank", 5_000)))
}
