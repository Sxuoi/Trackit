package id.trackit.core

import id.trackit.core.parse.IndonesianNotificationParser
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * One set of examples per app. All names, numbers and dates are made up.
 * REAL WORDING = the text the app really used in 2022 (seen in the moneytoring project), so it may have changed.
 * ASSUMED = plausible wording. Replace with real samples when available.
 */
class PriorityAppsTest {
    private val parser = IndonesianNotificationParser()
    private val shopeePay = "com.shopeepay.id"
    private val goPay = "com.gojek.gopay"
    private val dana = "id.dana"
    private val jago = "com.jago.digitalBanking"
    private val bri = "id.co.bri.brimo"
    private val krom = "com.krom.android"

    private fun parse(pkg: String, title: String, text: String) = parser.parse(RawNotification(pkg, title, text, 0L))
    private fun tx(pkg: String, title: String, text: String, amount: Long, direction: Direction, merchant: String?, type: TxType) =
        assertEquals(text, ParseResult.Transaction(ParsedTransaction(amount, direction, merchant, type)), parse(pkg, title, text))
    private fun ignored(pkg: String, title: String, text: String, reason: IgnoreReason) =
        assertEquals(text, ParseResult.Ignored(reason), parse(pkg, title, text))

    // REAL WORDING
    @Test fun briTopUpOfAWallet() = tx(bri, "BRImo", "01/02/2022 10:20:30 - Transaksi Top Up OVO 08999999999 sebesar Rp20.000,00 BERHASIL. Info lebih lanjut hubungi Call Center BRI 14017", 20_000, Direction.OUT, "OVO", TxType.WALLET_TOP_UP)
    @Test fun danaTopUpFromBri() = tx(dana, "DANA", "Berhasil top up saldo Rp20.000 dari BRI BANK RAKYAT INDONESIA. Lihat detailnya di sini!", 20_000, Direction.IN, "BRI BANK RAKYAT INDONESIA", TxType.WALLET_TOP_UP)
    @Test fun goPayTopUp() = tx(goPay, "GoPay", "Top up saldo sebesar Rp10.000 via ATM Bersama Permata berhasil.", 10_000, Direction.IN, "ATM Bersama Permata", TxType.WALLET_TOP_UP)
    @Test fun shopeePayTopUpIgnoresBalance() {
        val r = parse("com.shopee.id", "Isi saldo", "ABCDEFGHIJKLMNOPQRSTUVW sebesar Rp10.000 telah ditambahkan ke ShopeePay-mu. Saldo saat ini Rp140.329") as ParseResult.Transaction
        assertEquals(listOf(10_000L, Direction.IN, TxType.WALLET_TOP_UP), listOf(r.value.amountIdr, r.value.direction, r.value.type))
    }

    // ASSUMED
    @Test fun jagoPayment() = tx(jago, "Pembayaran berhasil", "Pembayaran ke KOPI KENANGAN sebesar Rp25.000 dari Kantong Utama berhasil.", 25_000, Direction.OUT, "KOPI KENANGAN", TxType.PAYMENT)
    @Test fun jagoIncoming() = tx(jago, "Uang masuk", "Kamu menerima Rp1.500.000 dari BUDI SANTOSO ke Kantong Utama.", 1_500_000, Direction.IN, "BUDI SANTOSO", TxType.TRANSFER)
    @Test fun jagoPaysGojek() = tx(jago, "Pembayaran GoPay berhasil", "Rp32.000 telah dibayarkan ke Gojek dari Kantong Utama.", 32_000, Direction.OUT, "Gojek", TxType.PAYMENT)
    @Test fun jagoCard() = tx(jago, "Transaksi kartu", "Transaksi kartu debit Rp150.000,00 di TOKOPEDIA pada 04/11/2026 10:21 WIB.", 150_000, Direction.OUT, "TOKOPEDIA", TxType.PAYMENT)
    @Test fun jagoAutodebit() = tx(jago, "Autodebit berhasil", "Autodebit Rp186.000 untuk NETFLIX berhasil dari Kantong Langganan.", 186_000, Direction.OUT, "NETFLIX", TxType.PAYMENT)
    @Test fun jagoFailed() = ignored(jago, "Transfer gagal", "Transfer Rp200.000 ke SITI AMINAH gagal. Saldo kamu tidak terpotong.", IgnoreReason.FAILED_OR_PENDING)
    /** Moving money between your own pockets must never count as spending or income. */
    @Test fun jagoPocketMoveIsNotCounted() {
        val r = parse(jago, "Pindah uang berhasil", "Rp500.000 dipindahkan dari Kantong Utama ke Kantong Tabungan.")
        assertEquals(ParseResult.Ignored(IgnoreReason.OWN_ACCOUNT_MOVE), r)
    }
    @Test fun goPayPaymentAmountLast() = tx("com.gojek.app", "GoPay", "Pembayaran ke Sate Khas Senayan berhasil Rp25.000", 25_000, Direction.OUT, "Sate Khas Senayan", TxType.PAYMENT)
    @Test fun goPaySent() = tx(goPay, "Transfer ke Budi berhasil", "Rp100.000 udah dikirim ke Budi.", 100_000, Direction.OUT, "Budi", TxType.TRANSFER)
    @Test fun goPayReceived() = tx(goPay, "Kamu menerima uang", "Kamu menerima Rp50.000 dari Andi Wijaya via GoPay.", 50_000, Direction.IN, "Andi Wijaya", TxType.TRANSFER)
    @Test fun goPayRefund() = tx("com.gojek.app", "Refund berhasil", "Refund Rp25.000 dari GoFood udah masuk ke GoPay kamu.", 25_000, Direction.IN, "GoFood", TxType.REFUND)
    @Test fun paymentWithReward() = tx("com.gojek.app", "GoPay", "Pembayaran ke KOPI KENANGAN berhasil Rp25.000. Kamu dapat cashback Rp2.500!", 25_000, Direction.OUT, "KOPI KENANGAN", TxType.PAYMENT)
    /** A note typed by the sender must not change the meaning. */
    @Test fun senderNoteIsNotParsed() = tx(jago, "Uang masuk", "Kamu menerima Rp75.000 dari BUDI SANTOSO. Berita: ganti OTP gagal kemarin", 75_000, Direction.IN, "BUDI SANTOSO", TxType.TRANSFER)
    @Test fun shopeePayPayment() = tx(shopeePay, "Pembayaran Berhasil", "Pembayaran Rp18.500 ke Indomaret berhasil dengan ShopeePay.", 18_500, Direction.OUT, "Indomaret", TxType.PAYMENT)
    @Test fun danaPayment() = tx(dana, "DANA", "Pembayaran Rp25.000 ke Alfamart berhasil.", 25_000, Direction.OUT, "Alfamart", TxType.PAYMENT)
    @Test fun briQris() = tx(bri, "BRImo", "Transaksi QRIS Rp35.000 di WARUNG MAKAN PADANG berhasil", 35_000, Direction.OUT, "WARUNG MAKAN PADANG", TxType.PAYMENT)
    @Test fun kromTransferOut() = tx(krom, "Transfer berhasil", "Transfer Rp200.000 ke SITI AMINAH berhasil.", 200_000, Direction.OUT, "SITI AMINAH", TxType.TRANSFER)
    @Test fun kromIncoming() = tx(krom, "Uang masuk", "Kamu menerima Rp75.000 dari BUDI SANTOSO.", 75_000, Direction.IN, "BUDI SANTOSO", TxType.TRANSFER)
}
