package id.trackit.core

import id.trackit.core.parse.IndonesianNotificationParser
import id.trackit.core.parse.Redactor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Written by the lead from the requirements, independently of the parser's own tests. */
class AcceptanceTest {
    private val parser = IndonesianNotificationParser()
    private fun parse(pkg: String, title: String, text: String) = parser.parse(RawNotification(pkg, title, text, 0L))

    private fun tx(
        pkg: String, title: String, text: String,
        amount: Long, direction: Direction, merchant: String?, type: TxType, category: String? = null,
    ) = assertEquals(
        "$title | $text",
        ParseResult.Transaction(ParsedTransaction(amount, direction, merchant, type, category)),
        parse(pkg, title, text),
    )

    private fun ignored(pkg: String, title: String, text: String, reason: IgnoreReason) =
        assertEquals("$title | $text", ParseResult.Ignored(reason), parse(pkg, title, text))

    private val mybca = "com.bca.mybca.omni.android"

    @Test fun myBcaConfirmedFormats() {
        tx(mybca, "Catatan Finansial", "Pengeluaran sebesar IDR 26,000.00 di kategori Makanan.", 26_000, Direction.OUT, null, TxType.PAYMENT, "Makanan")
        tx(mybca, "Financial Diary", "You spent IDR 12,000.00 at Food & Beverage.", 12_000, Direction.OUT, null, TxType.PAYMENT, "Food & Beverage")
        tx(mybca, "Financial Diary", "You spent IDR 38,000.00 at Account Transfer.", 38_000, Direction.OUT, null, TxType.TRANSFER, "Account Transfer")
        tx(mybca, "Catatan Finansial", "Pemasukan sebesar IDR 1,231.00 dari ***SKY ****LIA *IJ di kategori Transfer Rekening.", 1_231, Direction.IN, "***SKY ****LIA *IJ", TxType.TRANSFER, "Transfer Rekening")
        tx(mybca, "Financial Diary", "You received IDR 1,000.00 from ***SKY ****LIA *IJ at Account Transfer category.", 1_000, Direction.IN, "***SKY ****LIA *IJ", TxType.TRANSFER, "Account Transfer")
    }

    @Test fun directionDependsOnWhoIsNamed() {
        tx("com.gojek.gopay", "GoPay", "Pembayaran Rp25.000 ke Warung Sederhana berhasil", 25_000, Direction.OUT, "Warung Sederhana", TxType.PAYMENT)
        tx("id.bmri.livin", "Livin' by Mandiri", "Pembayaran QRIS Rp45.000 ke WARUNG BU SRI berhasil", 45_000, Direction.OUT, "WARUNG BU SRI", TxType.PAYMENT)
        tx("id.dana", "DANA", "Kamu menerima Saldo DANA Rp 50.123 dari John", 50_123, Direction.IN, "John", TxType.TRANSFER)
        tx("com.bca", "BCA", "Transfer dari SINTA Rp 1.000.000 telah diterima", 1_000_000, Direction.IN, "SINTA", TxType.TRANSFER)
        tx("com.bca", "m-Transfer", "Transfer ke BUDI SANTOSO sebesar Rp 1.500.000 dari rekening kamu berhasil", 1_500_000, Direction.OUT, "BUDI SANTOSO", TxType.TRANSFER)
    }

    @Test fun balanceIsNeverTheAmount() {
        tx("id.co.bri.brimo", "BRImo", "Sisa saldo Rp 2.345.678. Pembayaran Rp 50.000 di INDOMARET berhasil", 50_000, Direction.OUT, "INDOMARET", TxType.PAYMENT)
        tx("id.co.bri.brimo", "BRImo", "Transfer ke ANI sebesar Rp100.000 berhasil. Biaya admin Rp2.500. Saldo Rp900.000", 100_000, Direction.OUT, "ANI", TxType.TRANSFER)
    }

    @Test fun amountShapes() {
        for ((s, v) in listOf(
            "Rp50.000" to 50_000L, "Rp 50.000" to 50_000L, "Rp. 50.000" to 50_000L, "Rp\u00a050.000" to 50_000L,
            "Rp50,000" to 50_000L, "Rp58.000,50" to 58_001L, "Rp 1.500.000,00" to 1_500_000L, "IDR 1,500,000.00" to 1_500_000L, "Rp 1000" to 1_000L,
        )) tx("ovo.id", "OVO", "Pembayaran $s di Kopi Kenangan berhasil", v, Direction.OUT, "Kopi Kenangan", TxType.PAYMENT)
    }

    @Test fun walletTopUpVersusPulsa() {
        tx("id.bmri.livin", "Livin'", "Top up GoPay Rp 100.000 berhasil", 100_000, Direction.OUT, "GoPay", TxType.WALLET_TOP_UP)
        val pulsa = parse("id.dana", "DANA", "Pembelian pulsa Rp 25.000 berhasil") as ParseResult.Transaction
        assertEquals(TxType.PAYMENT, pulsa.value.type)
        assertEquals(Direction.OUT, pulsa.value.direction)
    }

    @Test fun titleCarriesTheMeaning() =
        tx("com.shopeepay.id", "Pembayaran Berhasil", "Rp25.000 di Kopi Kenangan", 25_000, Direction.OUT, "Kopi Kenangan", TxType.PAYMENT)

    @Test fun notTransactions() {
        ignored(mybca, "BCA", "Kode OTP 482913 untuk transaksi IDR 120,000.00. Jangan berikan ke siapa pun.", IgnoreReason.OTP_OR_SECURITY)
        ignored("com.shopee.id", "Promo 12.12", "Diskon s/d Rp100.000 pakai ShopeePay hari ini!", IgnoreReason.PROMOTION)
        ignored("com.gojek.gopay", "GoPay", "Pembayaran Rp25.000 ke Warung X gagal", IgnoreReason.FAILED_OR_PENDING)
        ignored("id.dana", "DANA", "Budi meminta Rp50.000 dari kamu", IgnoreReason.REQUEST_OR_BILL)
        ignored("com.whatsapp", "Budi", "Transfer Rp50.000 berhasil", IgnoreReason.UNSUPPORTED_APP)
        ignored("ovo.id", "OVO", "Yuk cek fitur baru di OVO", IgnoreReason.NO_AMOUNT)
    }

    @Test fun uncertainGoesToReview() =
        assertTrue(parse("id.dana", "DANA", "Transaksi Rp50.000 tercatat di akun kamu") is ParseResult.NeedsReview)

    @Test fun redactorMasksCodesButKeepsMoney() {
        val out = Redactor.redact("Kode OTP 482913. Transfer ke BCA 1234567890 sebesar Rp 1.500.000 pada 19/12/2026 14:05")
        assertTrue(out, "482913" !in out && "1234567890" !in out && "7890" in out)
        assertTrue(out, "Rp 1.500.000" in out && "19/12/2026 14:05" in out)
    }
}
