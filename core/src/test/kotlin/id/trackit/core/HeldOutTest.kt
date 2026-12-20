package id.trackit.core

import id.trackit.core.parse.IndonesianNotificationParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Wordings the parser was not written against: checks that the rules generalise. */
class HeldOutTest {
    private val parser = IndonesianNotificationParser()
    private fun parse(pkg: String, title: String, text: String) = parser.parse(RawNotification(pkg, title, text, 0L))
    private fun money(pkg: String, title: String, text: String, amount: Long, direction: Direction) {
        val r = parse(pkg, title, text)
        assertTrue("$text -> $r", r is ParseResult.Transaction)
        r as ParseResult.Transaction
        assertEquals(text, amount to direction, r.value.amountIdr to r.value.direction)
    }

    @Test fun jagoPocketNamedLikeAPerson() = money("com.jago.digitalBanking", "Pembayaran berhasil", "Kamu bayar Rp72.500 ke GRAMEDIA dari Kantong Jajan Budi.", 72_500, Direction.OUT)
    @Test fun jagoTransferOutFromPocket() = money("com.jago.digitalBanking", "Transfer berhasil", "Transfer ke RINA WATI Rp300.000 dari Kantong Belanja sudah berhasil", 300_000, Direction.OUT)
    @Test fun danaSend() = money("id.dana", "Kirim Uang Berhasil", "Kamu berhasil kirim Rp40.000 ke RINA", 40_000, Direction.OUT)
    @Test fun danaIncoming() = money("id.dana", "Uang Masuk!", "RINA baru saja mengirim Rp40.000 ke akun DANA kamu", 40_000, Direction.IN)
    @Test fun goPayIncomingFromFriend() = money("com.gojek.gopay", "GoPay", "Budi mengirim Rp15.000 ke saldo GoPay-mu", 15_000, Direction.IN)
    @Test fun ownerSendingToOwnAccountIsNotIncome() = assertTrue((parse("id.dana", "DANA", "Kamu berhasil mengirim Rp40.000 ke rekening kamu") as? ParseResult.Transaction)?.value?.direction != Direction.IN)
    @Test fun briIncoming() = money("id.co.bri.brimo", "BRImo", "Dana masuk Rp250.000,00 dari BUDI ke rekening 0012xxxx901. Saldo Rp1.250.000,00", 250_000, Direction.IN)
    @Test fun briBriva() = money("id.co.bri.brimo", "BRImo", "Pembayaran BRIVA 88810081234567890 sebesar Rp149.000,00 BERHASIL", 149_000, Direction.OUT)
    @Test fun shopeePayQris() = money("com.shopeepay.id", "ShopeePay", "Pembayaran QRIS sebesar Rp22.000 ke KEDAI KOPI telah berhasil. Saldo ShopeePay: Rp78.000", 22_000, Direction.OUT)
    @Test fun shopeePayIncoming() = money("com.shopeepay.id", "Transfer Masuk", "Kamu menerima Rp60.000 dari dina_w. Cek saldo ShopeePay-mu sekarang!", 60_000, Direction.IN)
    @Test fun kromInterest() = money("com.krom.android", "Bunga masuk", "Bunga tabungan Rp3.214 sudah masuk ke rekening kamu", 3_214, Direction.IN)
    @Test fun goPayMerchantPayment() = money("com.gojek.gopay", "Pembayaran berhasil", "Kamu udah bayar Rp31.000 ke Ayam Geprek Bensu pakai GoPay", 31_000, Direction.OUT)

    @Test fun paylaterOfferIsNotMoney() = assertTrue(parse("com.shopee.id", "SPayLater", "Limit Rp5.000.000 menunggumu! Aktifkan sekarang") !is ParseResult.Transaction)
    @Test fun voucherIsNotMoney() = assertTrue(parse("id.dana", "DANA Kaget", "Klaim voucher Rp15.000 sebelum habis!") !is ParseResult.Transaction)
    @Test fun billReminderIsNotMoney() = assertTrue(parse("com.gojek.gopay", "GoPay Later", "Tagihan Rp120.000 jatuh tempo besok. Bayar sekarang ya") !is ParseResult.Transaction)
}
