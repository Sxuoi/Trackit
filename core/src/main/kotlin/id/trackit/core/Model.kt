package id.trackit.core

enum class Direction { IN, OUT }

enum class TxType {
    PAYMENT, TRANSFER,
    /** Moving your own money into a wallet. Not spending: excluded from totals by default. Phone credit (pulsa) is PAYMENT. */
    WALLET_TOP_UP,
    CASH_WITHDRAWAL, REFUND, FEE, OTHER,
}

data class RawNotification(
    val packageName: String,
    val title: String,
    /** Full body: big text when present, otherwise the short text. */
    val text: String,
    val postedAtMillis: Long,
)

data class ParsedTransaction(
    /** Whole rupiah, always > 0. */
    val amountIdr: Long,
    val direction: Direction,
    /** Shop or person on the other side, or null when the notification does not name one. */
    val merchant: String?,
    val type: TxType,
    /** The bank's own spending category (BCA sends this instead of a merchant), or null. */
    val bankCategory: String? = null,
)

enum class ReviewReason { NO_DIRECTION, AMBIGUOUS_AMOUNT, UNKNOWN_FORMAT, HIDDEN_BY_ANDROID }

enum class IgnoreReason { UNSUPPORTED_APP, NO_AMOUNT, OTP_OR_SECURITY, PROMOTION, FAILED_OR_PENDING, REQUEST_OR_BILL, OWN_ACCOUNT_MOVE }

sealed interface ParseResult {
    data class Transaction(val value: ParsedTransaction) : ParseResult
    /** Looks like money moved but a field is uncertain: kept for the user, never guessed. */
    data class NeedsReview(val reason: ReviewReason, val amountIdr: Long?) : ParseResult
    data class Ignored(val reason: IgnoreReason) : ParseResult
}

fun interface NotificationParser {
    fun parse(raw: RawNotification): ParseResult
}
