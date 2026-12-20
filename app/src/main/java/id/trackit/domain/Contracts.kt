package id.trackit.domain

import id.trackit.core.Direction
import id.trackit.core.ParseResult
import id.trackit.core.RawNotification
import id.trackit.core.ReviewReason
import id.trackit.core.TxType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

data class Transaction(
    val id: Long,
    val amountIdr: Long,
    val direction: Direction,
    val merchant: String?,
    val type: TxType,
    val bankCategory: String?,
    val sourcePackage: String,
    val occurredAtMillis: Long,
    /** Set when this looks like a second notification for transaction [duplicateOfId]. Kept and visible, not counted. */
    val duplicateOfId: Long?,
    /** True for money that is not spending or income, such as topping up your own wallet. */
    val excludedFromTotals: Boolean,
    /** Notification text with codes masked. */
    val rawText: String,
)

data class ReviewItem(
    val id: Long,
    val sourcePackage: String,
    val occurredAtMillis: Long,
    val title: String,
    val text: String,
    val reason: ReviewReason,
    val suggestedAmountIdr: Long?,
)

data class Totals(val spentIdr: Long, val receivedIdr: Long)

/** User-editable part of a transaction. */
data class TransactionDetails(
    val amountIdr: Long,
    val direction: Direction,
    val merchant: String?,
    val type: TxType,
    val excludedFromTotals: Boolean,
)

/** One notification after parsing. [raw] has already been through the redactor. */
data class Capture(
    /** StatusBarNotification.getKey(). */
    val notificationKey: String,
    val raw: RawNotification,
    val result: ParseResult,
)

enum class RecordOutcome { SAVED, SAVED_AS_DUPLICATE, SENT_TO_REVIEW, ALREADY_SEEN, IGNORED }

interface TransactionRepository {
    /** Newest first, from inclusive, to exclusive. Includes duplicates and excluded rows. */
    fun observeTransactions(fromMillis: Long, toMillis: Long): Flow<List<Transaction>>
    /** Skips duplicates and excluded rows. */
    fun observeTotals(fromMillis: Long, toMillis: Long): Flow<Totals>
    fun observeReviewItems(): Flow<List<ReviewItem>>

    /** Atomic and safe to call twice for the same notification. */
    suspend fun record(capture: Capture): RecordOutcome

    suspend fun updateTransaction(id: Long, details: TransactionDetails)
    /** Marks a flagged duplicate as a real, separate transaction. */
    suspend fun clearDuplicate(id: Long)
    suspend fun deleteTransaction(id: Long)
    /** Turns a review item into a transaction, returns its id, and removes the item. */
    suspend fun resolveReview(reviewId: Long, details: TransactionDetails): Long
    suspend fun dismissReview(reviewId: Long)

    /** Keeps the stored files unchanged while [block] runs. Writes wait, reads do not. */
    suspend fun holdingWrites(block: () -> Unit)
}

/** Which source apps the user wants captured. All are on by default. */
interface SourceSettings {
    val disabledPackages: StateFlow<Set<String>>
    fun setEnabled(packageName: String, enabled: Boolean)
}

/** Whether capture can work right now. */
interface CaptureStatus {
    /** The user granted notification access in system settings. */
    fun isAccessGranted(): Boolean
    /** The system currently has the listener bound. */
    val isConnected: StateFlow<Boolean>
    /** Asks the system to bind the listener again. No-op without access. */
    fun requestReconnect()
}
