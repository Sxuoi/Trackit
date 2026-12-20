package id.trackit.core.parse

import id.trackit.core.Direction
import id.trackit.core.IgnoreReason
import id.trackit.core.NotificationParser
import id.trackit.core.ParseResult
import id.trackit.core.ParsedTransaction
import id.trackit.core.RawNotification
import id.trackit.core.ReviewReason
import id.trackit.core.SourceApp
import id.trackit.core.SourceApps
import id.trackit.core.TxType

internal const val DEBIT_PAYMENT = "membayar|dibayar(?:kan)?|(?:auto)?debit"

class IndonesianNotificationParser : NotificationParser {
    override fun parse(raw: RawNotification): ParseResult {
        val app = SourceApps.find(raw.packageName)
            ?: return ParseResult.Ignored(IgnoreReason.UNSUPPORTED_APP)
        // A leading label can introduce the actual message, including an OTP.
        val body = raw.text.trimStart().replace(senderNote, "")
        val text = "${raw.title} $body".replace(spaces, " ").trim()
        NotificationFilters.ignore(text)?.let { return ParseResult.Ignored(it) }
        val selection = Amounts.select(Counterparties.withoutPocketNames(text))
            ?: return ParseResult.NeedsReview(ReviewReason.AMBIGUOUS_AMOUNT, null)
        val description = selection.description.replace(spaces, " ")
        val parties = Counterparties.extract(description, app.packageName == "com.bca.mybca.omni.android")
        if (parties.fromOwn && parties.toOwn) return ParseResult.Ignored(IgnoreReason.OWN_ACCOUNT_MOVE)
        val type = when (selection.role) {
            AmountRole.FEE -> TxType.FEE
            AmountRole.CASHBACK -> TxType.OTHER
            else -> classify(description, parties)
        }
        val direction = direction(app, description, type, parties, selection.role == AmountRole.CASHBACK)
        if (direction == null) {
            val reason = if (type != TxType.OTHER || known.containsMatchIn(description)) {
                ReviewReason.NO_DIRECTION
            } else ReviewReason.UNKNOWN_FORMAT
            return ParseResult.NeedsReview(reason, selection.amount)
        }
        val category = parties.category
        val finalType = if (app.family == "bca" && direction == Direction.OUT && category != null) {
            if (transfer.containsMatchIn(category)) TxType.TRANSFER else TxType.PAYMENT
        } else type
        val merchant = when {
            finalType != TxType.WALLET_TOP_UP -> parties.merchant(direction)
            app.family in wallets -> parties.sender ?: parties.channel ?: parties.location
            else -> walletTarget.find(description)?.groupValues?.get(1) ?: parties.merchant(direction)
        }
        return ParseResult.Transaction(ParsedTransaction(selection.amount, direction, merchant, finalType, category))
    }

    private fun classify(text: String, parties: Counterparty): TxType = when {
        refund.containsMatchIn(text) -> TxType.REFUND
        withdrawal.containsMatchIn(text) -> TxType.CASH_WITHDRAWAL
        utility.containsMatchIn(text) -> TxType.PAYMENT
        topUp.containsMatchIn(text) -> TxType.WALLET_TOP_UP
        payment.containsMatchIn(text) -> TxType.PAYMENT
        transfer.containsMatchIn(text) -> TxType.TRANSFER
        parties.location != null && transaction.containsMatchIn(text) -> TxType.PAYMENT
        parties.sender != null || parties.recipient != null -> TxType.TRANSFER
        else -> TxType.OTHER
    }

    private fun direction(
        app: SourceApp,
        text: String,
        type: TxType,
        parties: Counterparty,
        cashback: Boolean,
    ): Direction? {
        // "RINA mengirim Rp40.000 ke akun DANA kamu": the verb says sent, but someone else sent it to the owner.
        if (parties.toOwn && !parties.fromOwn && sends.containsMatchIn(text) && !ownerSends.containsMatchIn(text)) {
            return Direction.IN
        }
        val movement = card.replace(text, "")
        val incoming = credit.containsMatchIn(movement) || type == TxType.REFUND || cashback
        val outgoing = debit.containsMatchIn(movement) || type == TxType.CASH_WITHDRAWAL || type == TxType.FEE
        return when {
            incoming && outgoing -> null
            incoming -> Direction.IN
            outgoing -> Direction.OUT
            type == TxType.WALLET_TOP_UP -> if (app.family in wallets) Direction.IN else Direction.OUT
            parties.sender != null && parties.recipient != null -> null
            parties.sender != null || fromAccount.containsMatchIn(text) -> Direction.IN
            parties.recipient != null || !parties.toOwn && toAccount.containsMatchIn(text) -> Direction.OUT
            type == TxType.PAYMENT -> Direction.OUT
            else -> null
        }
    }

    private companion object {
        val spaces = Regex("""[\s\p{Zs}]++""")
        val senderNote = Regex("""(?is)(?!^)\b(?:berita|pesan|catatan|note|keterangan)\s*:.*""")
        val wallets = setOf("gopay", "ovo", "dana", "shopeepay", "linkaja")
        val card = words("kartu (?:kredit|debit|debet)|(?:credit|debit) card")
        val refund = words("refund(?:ed)?|pengembalian dana|dana dikembalikan|uang dikembalikan")
        val withdrawal = words("tarik tunai|penarikan tunai|cash withdrawal|withdrew|withdrawn")
        val utility = words("pulsa|paket data|paket internet|(?:token )?pln|token listrik|airtime|data package")
        const val TOP_UP = "top[ -]?up|topped up|isi ulang|isi saldo|pengisian saldo|tambah saldo|recharge"
        val topUp = words(TOP_UP)
        val walletTarget = words("(?:$TOP_UP) (?:saldo )?(${wallets.joinToString("|")})")
        val payment = words("pembayaran|bayar|$DEBIT_PAYMENT|pembelian|belanja|qris|payment|paid|purchase")
        val transfer = words("transfer(?:red)?|kirim|mengirim|pengiriman|dikirim|sent|remittance")
        val sends = words("mengirim(?:kan)?|sent")
        val ownerSends = words("(?:kamu|anda|you) (?:(?:berhasil|telah|sudah|udah|baru saja|just) )*(?:mengirim(?:kan)?|kirim|sent)")
        val transaction = words("transaksi|transaction")
        val known = words("transaksi|transaction|mutasi|saldo|balance|nominal|amount|dana|berhasil|sukses")
        val credit = words(
            "menerima|diterima|penerimaan|pemasukan|masuk|bertambah|ditambahkan|dikredit(?:kan)?|" +
                "kredit|credited|received|incoming|deposit(?:ed)?|income|added"
        )
        val debit = words(
            "mengirim|dikirim|pengeluaran|keluar|dipotong|terpotong|berkurang|didebet|didebit(?:kan)?|" +
                "debet|dibebankan|$DEBIT_PAYMENT|spent|paid|sent|debited|deducted|charged|outgoing"
        )
        val fromAccount = Regex("""(?i)\b(?:dari (?:rek(?:ening)?|kartu)|from account) +(?:\*|\d|[xX]{2})""")
        val toAccount = Regex("""(?i)\b(?:ke|kepada|to) +(?:rek(?:ening)?\b|account\b|kartu\b|\d|\*)""")
    }
}
