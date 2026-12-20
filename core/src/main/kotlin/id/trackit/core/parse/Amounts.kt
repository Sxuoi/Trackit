package id.trackit.core.parse

internal enum class AmountRole { PRIMARY, BALANCE, FEE, CASHBACK, OTHER }

internal data class AmountSelection(
    val amount: Long,
    val description: String,
    val role: AmountRole,
)

internal object Amounts {
    private val labels = words(
        "(sisa saldo|saldo (?:akhir|tersisa|tersedia|saat ini|sekarang)|(?<!dari )(?<!ke )saldo|balance)|" +
            "(biaya(?: admin(?:istrasi)?)?|admin(?:istration)? fee|fee|charges?)|" +
            "(cash ?back)|" +
            "(potongan harga|diskon|discount|limit|plafon|total tagihan|jumlah tagihan|tagihan total|bill total|total bill|" +
            "voucher|minimum|minimal|hingga|up to)|" +
            "pembayaran|bayar|$DEBIT_PAYMENT|payment|paid|spent|transfer|transaksi|transaction|pembelian|" +
            "top[ -]?up|isi ulang|tarik tunai|withdrawal|refund|pengembalian dana|debet|kredit|" +
            "diterima|dikirim|dipotong|terpotong|dikreditkan|didebet|didebit|received|sent|credited|debited|" +
            "masuk|keluar|bertambah|berkurang|ditambahkan|topped up|pemasukan|pengeluaran"
    )
    private val balanceMovement = words(
        "menerima|received|top[ -]?up|isi(?: ulang)?|pengisian|penambahan|pengurangan|tambah"
    )
    private val incomplete = Regex("""(?i) *(?:rb|ribu|k|jt|juta)\b|[.,]++\d| \d{3}\b""")
    private val otherActivity = words("pembayaran|bayar|$DEBIT_PAYMENT|payment|paid|spent|transfer|top[ -]?up|withdrawal|tarik tunai")
    private val secondaryAction = Regex(
        """(?i)\| *(?:(?:telah|sudah|berhasil|akan) )?(?:masuk|dikreditkan|diterima|credited|dipotong)\b"""
    )

    private data class Mention(val role: AmountRole, val start: Int, val match: MatchResult)

    // Associate each number with its own label, never with the label of a previous number.
    fun select(text: String): AmountSelection? {
        val mentions = mutableListOf<Mention>()
        var previousEnd = 0
        for (match in currency.findAll(text)) {
            val prefix = text.substring(previousEnd, match.range.first)
            val label = labels.findAll(prefix).lastOrNull()
            val role = when {
                label == null -> AmountRole.PRIMARY
                label.groups[1] != null -> {
                    if (label.value.equals("saldo", true) && balanceMovement.containsMatchIn(prefix)) {
                        AmountRole.PRIMARY
                    } else AmountRole.BALANCE
                }
                label.groups[2] != null -> AmountRole.FEE
                label.groups[3] != null -> AmountRole.CASHBACK
                label.groups[4] != null -> AmountRole.OTHER
                else -> AmountRole.PRIMARY
            }
            mentions += Mention(role, previousEnd + (label?.range?.first ?: 0), match)
            previousEnd = match.range.last + 1
        }

        val role = when {
            mentions.any { it.role == AmountRole.PRIMARY } -> AmountRole.PRIMARY
            otherActivity.containsMatchIn(text) -> return null
            mentions.any { it.role == AmountRole.CASHBACK } && NotificationFilters.cashbackReceived(text) -> AmountRole.CASHBACK
            mentions.any { it.role == AmountRole.FEE } -> AmountRole.FEE
            else -> return null
        }

        var amount: Long? = null
        val description = StringBuilder()
        var start = 0
        for (mention in mentions) {
            val match = mention.match
            val end = match.range.last + 1
            if (mention.role == role) {
                if (incomplete.matchesAt(text, end)) return null
                val value = wholeRupiah(match.groupValues[1]) ?: return null
                // Expanded text and its summary can repeat the same amount.
                if (amount != null && amount != value) return null
                amount = value
                description.append(text, start, match.range.first).append(" # ")
            } else {
                description.append(text, start, mention.start).append(" | ")
            }
            start = end
        }
        description.append(text, start, text.length)
        // A cashback credit or a fee deduction belongs to the secondary amount.
        return AmountSelection(amount ?: return null, description.toString().replace(secondaryAction, "|"), role)
    }
}
