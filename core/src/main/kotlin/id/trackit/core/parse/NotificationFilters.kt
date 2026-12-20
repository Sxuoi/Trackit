package id.trackit.core.parse

import id.trackit.core.IgnoreReason

internal fun words(pattern: String) = Regex("""(?i)\b(?:$pattern)\b""")

internal object NotificationFilters {
    private val unsuccessful = words(
        "gagal|dibatalkan|batal|ditolak|tidak berhasil|belum berhasil|menunggu|tertunda|" +
            "pending|sedang (?:di)?proses|dalam proses|diproses|failed|unsuccessful|declined|" +
            "cancel(?:l)?ed|rejected|awaiting|processing|in progress"
    )
    private val requested = words(
        "meminta|permintaan (?:uang|dana|pembayaran|transfer)|minta (?:uang|dana)|" +
            "jatuh tempo|segera bayar|bayar sekarang|belum dibayar|request(?:ed|s|ing)?|" +
            "due (?:on|date|today|soon)|bill (?:is )?due|pay now|reminder"
    )
    private val promotion = words(
        "promo(?:si|tion)?|diskon|discount|voucher|menangkan|dapatkan|hingga|hemat|penawaran|" +
            "gratis|cash ?back|reward|up to|belanja sekarang|shop now|claim|klaim"
    )
    private val abbreviated = Regex("""(?i)\b(?:rp\.?|idr) *\d++(?:[.,]\d++)? *(?:rb|ribu|k|jt|juta)\b""")
    private val completed = words(
        "berhasil|sukses|telah dibayar|dibayarkan|sudah dibayar|menerima|diterima|mengirim|" +
            "dikirim|dipotong|didebet|didebit|dikreditkan|dibebankan|terpotong|paid|spent|" +
            "received|sent|debited|credited|successful(?:ly)?|completed|refunded|pemasukan|pengeluaran"
    )
    private val arrived = words("masuk|bertambah|ditambahkan|credited|received|diterima|menerima")
    private val offer = words("hingga|up to|dapatkan|menangkan|kesempatan|bisa dapat|akan|will")

    fun ignore(text: String): IgnoreReason? = when {
        security.containsMatchIn(text) -> IgnoreReason.OTP_OR_SECURITY
        unsuccessful.containsMatchIn(text) -> IgnoreReason.FAILED_OR_PENDING
        requested.containsMatchIn(text) -> IgnoreReason.REQUEST_OR_BILL
        (promotion.containsMatchIn(text) || abbreviated.containsMatchIn(text)) &&
            !completed.containsMatchIn(text) && !cashbackReceived(text) -> IgnoreReason.PROMOTION
        !currency.containsMatchIn(text) -> IgnoreReason.NO_AMOUNT
        else -> null
    }

    fun cashbackReceived(text: String) =
        wordsCashback.containsMatchIn(text) && arrived.containsMatchIn(text) && !offer.containsMatchIn(text)

    private val wordsCashback = words("cash ?back")
}
