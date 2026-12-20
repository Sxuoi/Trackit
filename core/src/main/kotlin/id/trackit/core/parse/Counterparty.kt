package id.trackit.core.parse

import id.trackit.core.Direction

internal data class Counterparty(
    val sender: String? = null,
    val recipient: String? = null,
    val location: String? = null,
    val category: String? = null,
    val channel: String? = null,
    val fromOwn: Boolean = false,
    val toOwn: Boolean = false,
) {
    fun merchant(direction: Direction) = when (direction) {
        Direction.IN -> sender ?: location
        Direction.OUT -> recipient ?: location
    }
}

internal object Counterparties {
    private val preposition = words("di kategori|di|ke|kepada|dari|untuk|via|at|from|to")
    private val ownAccount = words("kantong|(?:rekening|saldo|akun)(?: [a-z]+)?(?: (?:kamu|anda)|[ -]?mu)")
    private val end = Regex(
        """(?i)[#|;\n!()]|[.,](?= |$)|\b(?:berhasil|sukses|telah|sudah|udah|pada|sebesar|senilai|sejumlah|""" +
            """tanggal|tgl|jam|pukul|dengan|melalui|sebagai|diterima|dikirim|$DEBIT_PAYMENT|saldo|sisa|biaya|""" +
            """no\.?|nomor|rekening|rek|kartu|ref|referensi|cashback|diskon|dan|""" +
            """successful(?:ly)?|completed|on|for|using|with|was|has|balance|fee|and|""" +
            """account number|account no|card|amount|reference)\b|(?:\*{1,20}|[xX]{2,20})?\d{4,}"""
    )
    // Pocket names can themselves be transaction words, e.g. "Kantong Uang Masuk".
    private val pocket = Regex(
        """(?i)\b((?:dari|ke|kepada) kantong)\b.*?(?=${preposition.pattern}|${end.pattern}|${currency.pattern}|$)"""
    )
    private val categoryEnd = Regex("""(?i)[#|;!]|\.(?= |$)|\b(?:pada|sebesar|berhasil|on)\b""")
    private val ownOrGeneric = words(
        "anda|kamu|your|my|you|me|dompet|wallet|rekening|saldo|kartu|akun|kategori|bank account|account|balance"
    )
    private val englishCategory = words("category")
    private val categorySuffix = Regex("""(?i) category$""")
    private val spaces = Regex("""\s+""")

    fun withoutPocketNames(text: String) = pocket.replace(text, "$1 ")

    fun extract(text: String, myBca: Boolean): Counterparty {
        val markers = preposition.findAll(text).toList()
        var result = Counterparty()
        for ((index, marker) in markers.withIndex()) {
            val stop = markers.getOrNull(index + 1)?.range?.first ?: text.length
            val span = text.substring(marker.range.last + 1, stop).trimStart(' ', ':')
            val key = marker.value.lowercase()
            val isCategory = key == "di kategori" || key == "at" && (myBca || englishCategory.containsMatchIn(span))
            if (!isCategory && ownAccount.matchesAt(span, 0)) {
                result = when (key) {
                    "dari", "from" -> result.copy(fromOwn = true)
                    "ke", "kepada", "to" -> result.copy(toOwn = true)
                    else -> result
                }
                continue
            }
            val terminator = if (isCategory) categoryEnd else end
            val value = span.substring(0, terminator.find(span)?.range?.first ?: span.length)
                .trim { it.isWhitespace() || it in ".,:-" }
            if (value.isEmpty() || value.first().isDigit() || value.none(Char::isLetter)) continue
            if (isCategory) {
                result = result.copy(category = Redactor.redact(value.replace(categorySuffix, "")))
                continue
            }
            if (ownOrGeneric.matchesAt(value, 0)) continue
            val name = Redactor.redact(value.replace(spaces, " "))
            result = when (key) {
                "dari", "from" -> result.copy(sender = result.sender ?: name)
                "ke", "kepada", "to", "untuk" -> result.copy(recipient = result.recipient ?: name)
                "via" -> result.copy(channel = result.channel ?: name)
                else -> result.copy(location = result.location ?: name)
            }
        }
        return result
    }
}
