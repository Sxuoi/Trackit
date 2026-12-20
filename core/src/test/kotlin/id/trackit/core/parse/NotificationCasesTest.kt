package id.trackit.core.parse

import id.trackit.core.Direction
import id.trackit.core.Direction.IN
import id.trackit.core.Direction.OUT
import id.trackit.core.IgnoreReason
import id.trackit.core.IgnoreReason.FAILED_OR_PENDING
import id.trackit.core.IgnoreReason.NO_AMOUNT
import id.trackit.core.IgnoreReason.OTP_OR_SECURITY
import id.trackit.core.IgnoreReason.OWN_ACCOUNT_MOVE
import id.trackit.core.IgnoreReason.PROMOTION
import id.trackit.core.IgnoreReason.REQUEST_OR_BILL
import id.trackit.core.ParseResult
import id.trackit.core.ParsedTransaction
import id.trackit.core.RawNotification
import id.trackit.core.ReviewReason
import id.trackit.core.ReviewReason.AMBIGUOUS_AMOUNT
import id.trackit.core.ReviewReason.NO_DIRECTION
import id.trackit.core.ReviewReason.UNKNOWN_FORMAT
import id.trackit.core.TxType
import id.trackit.core.TxType.CASH_WITHDRAWAL
import id.trackit.core.TxType.FEE
import id.trackit.core.TxType.OTHER
import id.trackit.core.TxType.PAYMENT
import id.trackit.core.TxType.REFUND
import id.trackit.core.TxType.TRANSFER
import id.trackit.core.TxType.WALLET_TOP_UP
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class NotificationCasesTest(
    private val raw: RawNotification,
    private val expected: ParseResult,
) {
    @Test fun parse() {
        assertEquals(expected, IndonesianNotificationParser().parse(raw))
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters
        fun cases() = Cases().apply {
            // Public examples supplied in the brief. Only the myBCA attribution is reliable.
            app("com.bca.mybca.omni.android") {
                tx("Financial Diary: Pengeluaran sebesar IDR 26,000.00 di kategori Makanan.",
                    26000, OUT, PAYMENT, category = "Makanan")
                tx("Pemasukan sebesar IDR 1,231.00 dari ***SKY ****LIA *IJ di kategori Transfer Rekening.",
                    1231, IN, TRANSFER, "***SKY ****LIA *IJ", "Transfer Rekening")
                tx("You spent IDR 38,000.00 at Account Transfer.", 38000, OUT, TRANSFER, category = "Account Transfer")
                tx("You received IDR 1,000.00 from ***SKY ****LIA *IJ at Account Transfer category.",
                    1000, IN, TRANSFER, "***SKY ****LIA *IJ", "Account Transfer")
            }
            // Public examples with unconfirmed wording and illustrative source packages.
            app("com.gojek.gopay") {
                tx("Transaksi di ALFA_1M4T_JLMAMPANGVI Rp 40.600 berhasil", 40600, OUT, PAYMENT, "ALFA_1M4T_JLMAMPANGVI")
                tx("Top up GoPay Rp 100.000 berhasil", 100000, IN, WALLET_TOP_UP)
            }
            app("id.dana") {
                tx("Pembayaran QRIS Rp45.000 ke WARUNG BU SRI berhasil", 45000, OUT, PAYMENT, "WARUNG BU SRI")
                tx("Kamu menerima Saldo DANA Rp 50.123 dari John", 50123, IN, TRANSFER, "John")
                tx("Cashback Rp10.000 masuk ke saldo kamu! Belanja sekarang.", 10000, IN, OTHER)
            }
            app("id.co.bri.brimo") {
                tx("Tarik tunai Rp 500.000 di ATM BRI GAMBIR berhasil", 500000, OUT, CASH_WITHDRAWAL, "ATM BRI GAMBIR")
                tx("Biaya admin Rp 6.500 telah dipotong dari saldo Anda", 6500, OUT, FEE)
                review("Transaksi Rp 50.000 berhasil. Sisa saldo Rp 2.345.678", NO_DIRECTION, 50000)
            }

            // Synthetic fixtures from here on, including direction and amount traps in the brief.
            app("com.bca.mybca.omni.android") {
                tx("You spent IDR 12,000.00 at Food & Beverage.", 12000, OUT, PAYMENT, category = "Food & Beverage")
                tx("IDR 12,000.00 di kategori Transportasi.", 12000, OUT, PAYMENT,
                    category = "Transportasi", title = "Pengeluaran")
                tx("Pengeluaran Rp9.000 di kategori TRANSFER REKENING.", 9000, OUT, TRANSFER, category = "TRANSFER REKENING")
                tx("You received IDR 30,000.00 from Jo An at Gifts category.", 30000, IN, TRANSFER, "Jo An", "Gifts")
                tx("Pemasukan Rp5.000 dari Ani di kategori Lainnya.", 5000, IN, TRANSFER, "Ani", "Lainnya")
            }
            app("com.bca") {
                tx("Transfer ke BCA 1234567890 sebesar Rp1.500.000 berhasil", 1500000, OUT, TRANSFER, "BCA")
                tx("Transfer dari SINTA Rp1.000.000 telah diterima", 1000000, IN, TRANSFER, "SINTA")
                tx("Transfer dari rekening kamu ke Ani sebesar Rp 9.000", 9000, OUT, TRANSFER, "Ani")
                tx("Pembayaran Rp25.000 dari rekening Anda berhasil", 25000, OUT, PAYMENT)
                tx("Transfer ke 1234567890 Rp 5.000 berhasil", 5000, OUT, TRANSFER)
                tx("Transfer Rp 2.000 dari Budi", 2000, IN, TRANSFER, "Budi")
                tx("Rekening Anda didebet Rp. 50.000", 50000, OUT, OTHER)
                tx("Rekening Anda dikreditkan Rp 1.500.000,00", 1500000, IN, OTHER)
                tx("Saldo Anda dikreditkan Rp 3.000", 3000, IN, OTHER)
                tx("Pembayaran kartu kredit Rp 300.000 berhasil", 300000, OUT, PAYMENT)
                tx("Top up GoPay Rp 100.000 berhasil", 100000, OUT, WALLET_TOP_UP, "GoPay")
                review("Transfer Rp 2.000 berhasil", NO_DIRECTION, 2000)
                review("Aktivitas baru senilai Rp33.000", UNKNOWN_FORMAT, 33000)
            }
            app("id.dana") {
                tx("Pembayaran Rp25.000 dari Andi berhasil", 25000, IN, PAYMENT, "Andi")
                tx("Pembayaran Rp25.000 ke Warung X berhasil", 25000, OUT, PAYMENT, "Warung X")
                tx("Kamu menerima pembayaran Rp25.000", 25000, IN, PAYMENT)
                tx("Pembayaran diterima Rp25.000", 25000, IN, PAYMENT)
                tx("Pembayaran Rp25.000 dari saldo kamu berhasil", 25000, OUT, PAYMENT)
                tx("Kamu mengirim Rp58.000,50 kepada Li Na", 58001, OUT, TRANSFER, "Li Na")
                tx("Kamu menerima Rp8.000 dari Ani Putri via DANA.", 8000, IN, TRANSFER, "Ani Putri")
                for (suffix in listOf("udah masuk", "UDAH", "sudah", "telah")) {
                    tx("Refund Rp8.000 dari Toko Hijau $suffix ke saldo kamu.", 8000, IN, REFUND, "Toko Hijau")
                }
                for (note in listOf("Pesan: bayar Rp50.000", "BERITA: OTP gagal", "Note: refund dari Budi",
                    "Catatan: dikirim ke Rini", "Keterangan : promo\nTop up")) {
                    tx("Kamu menerima Rp8.000 dari Ani $note", 8000, IN, TRANSFER, "Ani")
                }
                ignore("Transfer berhasil. Pesan: bayar Rp50.000", NO_AMOUNT)
                ignore("  Catatan: kode OTP untuk transfer Rp50.000", OTP_OR_SECURITY, title = "DANA")
                ignore("OTP 123456 untuk Rp5.000. Catatan: rahasia", OTP_OR_SECURITY)
                tx("Rp25.000 di Kopi Kenangan", 25000, OUT, PAYMENT, "Kopi Kenangan", title = "Pembayaran Berhasil")
                tx("Rp 18.000 dari Rizky", 18000, IN, PAYMENT, "Rizky", title = "Pembayaran Diterima")
                tx("Dana masuk Rp 1000", 1000, IN, OTHER)
                tx("Pengembalian dana Rp 25.000 dari Toko ABC berhasil", 25000, IN, REFUND, "Toko ABC")
                tx("Pembayaran di Toko A Rp20.000 berhasil. Cashback Rp1.000", 20000, OUT, PAYMENT, "Toko A")
                tx("Pembayaran Rp 15.000 berhasil, diskon Rp5.000", 15000, OUT, PAYMENT)
                tx("Pembayaran Rp42.000 berhasil. Cashback Rp500 masuk ke saldo kamu!", 42000, OUT, PAYMENT)
                tx("Pembayaran Rp42.000 berhasil. Cashback hingga Rp10rb", 42000, OUT, PAYMENT)
                tx("Pembayaran Rp 30.000 berhasil. Total tagihan Rp 50.000.", 30000, OUT, PAYMENT)
                tx("Pembayaran Rp 30.000 berhasil. Sisa limit Rp 5.000.000", 30000, OUT, PAYMENT)
                tx("Saldo Rp300.000. Pembayaran Rp20.000 di Kedai Kopi berhasil", 20000, OUT, PAYMENT, "Kedai Kopi")
                tx("Pembayaran Rp 50.000 berhasil. Saldo Rp 200.000.", 50000, OUT, PAYMENT)
                tx("Pembayaran Rp25.000 di Kedai", 25000, OUT, PAYMENT, "Kedai", title = "Pembayaran Rp25.000 berhasil")
                review("Pembayaran Rp 50.000 atau Rp 25.000 berhasil", AMBIGUOUS_AMOUNT)
                review("Transfer Rp 20.000 ke Yuni dan Rp 30.000 ke Vina", AMBIGUOUS_AMOUNT)
                review("Transaksi berhasil. Saldo Rp 600.000", AMBIGUOUS_AMOUNT)
                review("Transfer berhasil. Biaya admin Rp 2.500", AMBIGUOUS_AMOUNT)
                review("Pembayaran Rp5rb berhasil", AMBIGUOUS_AMOUNT)
                review("Pembayaran Rp1..500 berhasil", AMBIGUOUS_AMOUNT)
                review("Transaksi Rp 12.000", NO_DIRECTION, 12000)
                review("Dana masuk dan keluar Rp 12.000", NO_DIRECTION, 12000)
                ignore("Pembayaran berhasil", NO_AMOUNT)
                ignore("Saldo Anda telah diperbarui", NO_AMOUNT)
                ignore("Kode OTP Anda 123456 untuk transfer Rp2.000", OTP_OR_SECURITY)
                ignore("PIN baru untuk pembayaran Rp2.000", OTP_OR_SECURITY)
                ignore("Verifikasi transaksi Rp1.000", OTP_OR_SECURITY)
                ignore("Sensitive notification content hidden", OTP_OR_SECURITY)
                ignore("Dapatkan cashback hingga Rp50.000", PROMOTION)
                ignore("Diskon Rp30.000", PROMOTION)
                ignore("Voucher Rp10.000", PROMOTION)
                ignore("Promo Rp15.000", PROMOTION)
                ignore("Menangkan Rp1.000.000", PROMOTION)
                ignore("Rp50rb", PROMOTION)
                ignore("Pembayaran Rp10.000 gagal", FAILED_OR_PENDING)
                ignore("Transfer Rp20.000 dibatalkan", FAILED_OR_PENDING)
                ignore("Menunggu pembayaran Rp50.000", FAILED_OR_PENDING)
                ignore("Pembayaran Rp10.000 sedang diproses", FAILED_OR_PENDING)
                ignore("Andi meminta Rp25.000", REQUEST_OR_BILL)
                ignore("Tagihan Rp500.000 jatuh tempo besok", REQUEST_OR_BILL)
                ignore("Segera bayar Rp50.000", REQUEST_OR_BILL)
            }
            app("com.gojek.gopay") {
                tx("Top up pulsa Rp50.000 berhasil", 50000, OUT, PAYMENT)
                tx("Top up paket data Rp50,000 berhasil", 50000, OUT, PAYMENT)
                tx("Pembelian token PLN Rp 50.000", 50000, OUT, PAYMENT)
                tx("Isi saldo GoPay Rp. 50.000 berhasil", 50000, IN, WALLET_TOP_UP)
                tx("Top up GoPay Rp50.000 VIA Bank Mandiri berhasil", 50000, IN, WALLET_TOP_UP, "Bank Mandiri")
                tx("Pengisian saldo GoPay Rp50.000 berhasil", 50000, IN, WALLET_TOP_UP)
                tx("Saldo masuk Rp\u00A050.000", 50000, IN, OTHER)
                tx("Pembayaran Rp.\u202F50.000 ke TOKO-1 sebesar Rp50.000 berhasil", 50000, OUT, PAYMENT, "TOKO-1")
                tx("Pembayaran Rp50.000 di Kafe 27 pada 20/11/2026", 50000, OUT, PAYMENT, "Kafe 27")
            }
            app("com.gojek.app") {
                tx("GoPay top-up IDR 38,000.00 successful", 38000, IN, WALLET_TOP_UP)
                tx("You paid IDR 1,500,000.00 at Blue Bird.", 1500000, OUT, PAYMENT, "Blue Bird")
            }
            app("ovo.id") {
                tx("Saldo OVO telah dipotong Rp 10.000", 10000, OUT, OTHER)
                tx("Pembayaran Rp 9.999,49 berhasil", 9999, OUT, PAYMENT)
                tx("Pembayaran Rp 9.999,5 berhasil", 10000, OUT, PAYMENT)
                tx("Pembayaran Rp 0,50 berhasil", 1, OUT, PAYMENT)
                tx("Pembayaran Rp 9223372036854775807", Long.MAX_VALUE, OUT, PAYMENT)
                for (amount in listOf("0", "0,49", "9223372036854775807,50", "9223372036854775808",
                    "123456789012345678901234567890123456789", "1.23.456", "10,1234", "1,000.000")) {
                    review("Pembayaran Rp$amount berhasil", AMBIGUOUS_AMOUNT)
                }
            }
            app("com.shopeepay.id") {
                tx("Topup ShopeePay sebesar Rp 34.000 berhasil", 34000, IN, WALLET_TOP_UP)
                tx("Pembayaran berhasil Rp45.000 di Ayam & Ikan", 45000, OUT, PAYMENT, "Ayam & Ikan")
            }
            app("com.shopee.id") {
                tx("Pengembalian dana berhasil sebesar Rp 3.000", 3000, IN, REFUND)
                ignore("Bayar sekarang Rp2.000", REQUEST_OR_BILL)
            }
            app("com.telkom.mwallet") {
                tx("Top Up LinkAja Rp20.000", 20000, IN, WALLET_TOP_UP)
            }
            app("com.bcadigital.blu") {
                tx("Transfer Rp25.000 ke Anisa, biaya admin Rp2.500. Saldo Rp55.000", 25000, OUT, TRANSFER, "Anisa")
                tx("Biaya admin Rp6.500. Transfer Rp50.000 ke Budi berhasil", 50000, OUT, TRANSFER, "Budi")
            }
            app("id.co.bri.brimo") {
                tx("TOP UP SHOPEEPAY 08123456789 sebesar Rp30.000", 30000, OUT, WALLET_TOP_UP, "SHOPEEPAY",
                    title = "Top Up berhasil")
                tx("Tarik tunai Rp200.000 di ATM BRI, biaya Rp5.000", 200000, OUT, CASH_WITHDRAWAL, "ATM BRI")
                tx("Transfer Rp 90.000 ke Dini pada 21-01-2026 pukul 19:22", 90000, OUT, TRANSFER, "Dini")
            }
            app("id.bmri.livin") {
                tx("Isi ulang OVO Rp250.000 berhasil", 250000, OUT, WALLET_TOP_UP, "OVO")
                tx("Pembayaran tagihan PLN Rp120.000 berhasil", 120000, OUT, PAYMENT)
            }
            app("src.com.bni") {
                tx("Transfer Rp1.500.000,00 kepada NANA telah berhasil", 1500000, OUT, TRANSFER, "NANA")
            }
            app("id.bni.wondr") {
                tx("You sent IDR 10,000 to Adrian on 11/12/2026", 10000, OUT, TRANSFER, "Adrian")
                tx("Payment IDR 4,000 from Miko", 4000, IN, PAYMENT, "Miko")
            }
            app("com.bsm.activity2") {
                tx("Transfer Rp 15.000 ke Tini berhasil", 15000, OUT, TRANSFER, "Tini")
            }
            app("co.id.bankbsi.superapp") {
                tx("Pembayaran sebesar Rp 9000 telah berhasil", 9000, OUT, PAYMENT)
            }
            app("id.co.bankbkemobile.digitalbank") {
                tx("Your account was credited IDR 10,000", 10000, IN, OTHER)
                tx("Cash withdrawal IDR 500,000 at ATM ABC", 500000, OUT, CASH_WITHDRAWAL, "ATM ABC")
            }
            app("com.jago.digitalBanking") {
                tx("AUTODEBIT Rp20.000 DARI KANTONG HIBURAN UNTUK TV KABEL.", 20000, OUT, PAYMENT, "TV KABEL")
                tx("Debit Rp20.000 dari Kantong Liburan.", 20000, OUT, PAYMENT)
                tx("Pembayaran dari Kantong Uang Masuk Rp20.000 ke Toko A.", 20000, OUT, PAYMENT, "Toko A")
                tx("Dari Kantong Bulanan dibayarkan Rp20.000 untuk Toko A.", 20000, OUT, PAYMENT, "Toko A")
                tx("Rp20.000 untuk Toko A dibayar dari Kantong Belanja.", 20000, OUT, PAYMENT, "Toko A")
                tx("Transfer dari saldo kamu ke Beni Rp20.000.", 20000, OUT, TRANSFER, "Beni")
                tx("Transfer dari Kantong Belanja ke rekening 1234567890 Rp20.000.", 20000, OUT, TRANSFER)
                tx("Rp20.000 dibayarkan dari rekeningmu untuk Toko Kantong Plastik.", 20000, OUT, PAYMENT, "Toko Kantong Plastik")
                tx("Rp20.000 dibayar dari akun-mu.", 20000, OUT, PAYMENT)
                tx("Transfer dari Kantong Dana Darurat ke Rina Rp25.000", 25000, OUT, TRANSFER, "Rina")
                tx("Transfer Rp25.000 dari Rina ke Kantong Dana Darurat", 25000, IN, TRANSFER, "Rina")
                tx("Rp25.000 dipindahkan dari Kantong Bisnis ke Budi.", 25000, OUT, TRANSFER, "Budi")
                ignore("PINDAH UANG Rp30.000 DARI KANTONG GAJI KE KANTONG SEWA.", OWN_ACCOUNT_MOVE)
                ignore("Rp30.000 dipindahkan dari rekening Anda ke akun kamu.", OWN_ACCOUNT_MOVE)
                ignore("Pindah uang Rp30.000 dari saldomu ke Kantong Belanja.", OWN_ACCOUNT_MOVE)
                ignore("Pindah uang dari Kantong Bisnis ke saldo Anda sebesar Rp30.000.", OWN_ACCOUNT_MOVE)
                tx("Payment IDR 3,500 at Food category", 3500, OUT, PAYMENT, category = "Food")
                tx("Refund IDR 39,000.50 from Market Place", 39001, IN, REFUND, "Market Place")
                tx("You paid IDR 30,000 at Starbucks. Balance IDR 10,000", 30000, OUT, PAYMENT, "Starbucks")
            }
            app("com.btpn.dc") {
                ignore("Verification code 123456 for IDR 200,000", OTP_OR_SECURITY)
                ignore("Payment IDR 24,000 pending", FAILED_OR_PENDING)
                ignore("Transfer failed IDR 20,000", FAILED_OR_PENDING)
                ignore("Payment request IDR 50,000", REQUEST_OR_BILL)
                ignore("Bill due IDR 500,000", REQUEST_OR_BILL)
            }
            app("com.alloapp.yump") {
                tx("Admin fee IDR 2,500 debited", 2500, OUT, FEE)
            }
            app("id.dana.fake") {
                ignore("Pembayaran Rp25.000 berhasil", IgnoreReason.UNSUPPORTED_APP)
            }
        }.rows
    }
}

private class Cases {
    val rows = mutableListOf<Array<Any>>()

    fun app(pkg: String, cases: AppCases.() -> Unit) = AppCases(pkg).cases()

    inner class AppCases(private val pkg: String) {
        fun tx(
            body: String, amount: Long, direction: Direction, type: TxType,
            merchant: String? = null, category: String? = null, title: String = "",
        ) = add(title, body, ParseResult.Transaction(ParsedTransaction(amount, direction, merchant, type, category)))

        fun review(body: String, reason: ReviewReason, amount: Long? = null) =
            add("", body, ParseResult.NeedsReview(reason, amount))

        fun ignore(body: String, reason: IgnoreReason, title: String = "") = add(title, body, ParseResult.Ignored(reason))

        private fun add(title: String, body: String, expected: ParseResult) {
            rows.add(arrayOf(RawNotification(pkg, title, body, 0), expected))
        }
    }
}
