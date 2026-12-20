package id.trackit.data

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import id.trackit.core.ParseResult
import id.trackit.core.TxType
import id.trackit.domain.Capture
import id.trackit.domain.RecordOutcome
import id.trackit.domain.TransactionDetails
import id.trackit.domain.TransactionRepository
import java.util.concurrent.TimeUnit

fun createTransactionRepository(context: Context): TransactionRepository {
    val database = Room.databaseBuilder(
        context.applicationContext,
        TrackitDatabase::class.java,
        "trackit.db",
    ).addMigrations(*MIGRATIONS).build()
    return RoomTransactionRepository(database)
}

internal class RoomTransactionRepository(
    private val database: TrackitDatabase,
) : TransactionRepository {
    private val dao = database.transactions()

    override fun observeTransactions(fromMillis: Long, toMillis: Long) =
        dao.observeTransactions(fromMillis, toMillis)

    override fun observeTotals(fromMillis: Long, toMillis: Long) =
        dao.observeTotals(fromMillis, toMillis)

    override fun observeReviewItems() = dao.observeReviewItems()

    override suspend fun record(capture: Capture): RecordOutcome = database.withTransaction {
        val raw = capture.raw
        val fingerprint = notificationFingerprint(capture.notificationKey, raw)
        if (dao.contains(fingerprint)) return@withTransaction RecordOutcome.ALREADY_SEEN
        val notification = StoredNotification(
            fingerprint, capture.notificationKey, raw.packageName, raw.postedAtMillis, raw.title, raw.text,
        )
        val outcome = when (val result = capture.result) {
            is ParseResult.Ignored -> return@withTransaction RecordOutcome.IGNORED
            is ParseResult.NeedsReview -> {
                dao.insertReview(
                    ReviewRow(
                        notification = notification,
                        reason = result.reason,
                        suggestedAmountIdr = result.amountIdr,
                    ),
                )
                RecordOutcome.SENT_TO_REVIEW
            }
            is ParseResult.Transaction -> {
                val parsed = result.value
                val details = TransactionDetails(
                    parsed.amountIdr, parsed.direction, parsed.merchant, parsed.type,
                    excludedFromTotals = parsed.type == TxType.WALLET_TOP_UP,
                )
                val row = prepareTransaction(notification, details, parsed.bankCategory)
                dao.insertTransaction(row)
                if (row.duplicateOfId == null) RecordOutcome.SAVED else RecordOutcome.SAVED_AS_DUPLICATE
            }
        }
        remember(fingerprint)
        outcome
    }

    private suspend fun prepareTransaction(
        notification: StoredNotification,
        details: TransactionDetails,
        bankCategory: String?,
    ): TransactionRow {
        require(details.amountIdr > 0)
        val matcher = DuplicateMatcher(
            details.amountIdr, details.direction, notification.sourcePackage,
            notification.notificationKey, notification.title, notification.text, notification.occurredAtMillis,
        )
        val candidates = dao.candidates(
            details.amountIdr, details.direction, notification.sourcePackage, matcher.earliest, matcher.latest,
        )
        return TransactionRow(
            notification = notification,
            amountIdr = details.amountIdr,
            direction = details.direction,
            merchant = details.merchant,
            type = details.type,
            bankCategory = bankCategory,
            duplicateOfId = matcher.findOriginal(candidates),
            excludedFromTotals = details.excludedFromTotals,
        )
    }

    override suspend fun updateTransaction(id: Long, details: TransactionDetails) {
        require(details.amountIdr > 0)
        dao.updateTransaction(
            id, details.amountIdr, details.direction, details.merchant, details.type, details.excludedFromTotals,
        )
    }

    override suspend fun clearDuplicate(id: Long) = dao.clearDuplicate(id)

    override suspend fun deleteTransaction(id: Long) = database.withTransaction {
        val fingerprint = dao.transactionFingerprint(id) ?: return@withTransaction
        dao.oldestDuplicate(id)?.let { promotedId ->
            dao.clearDuplicate(promotedId)
            dao.repointDuplicates(id, promotedId)
        }
        remember(fingerprint)
        dao.deleteTransaction(id)
    }

    override suspend fun resolveReview(reviewId: Long, details: TransactionDetails): Long =
        database.withTransaction {
            val review = checkNotNull(dao.review(reviewId)) { "Review item no longer exists" }
            val row = prepareTransaction(review.notification, details, bankCategory = null)
            val id = dao.insertTransaction(row)
            remember(review.notification.fingerprint)
            dao.deleteReview(reviewId)
            id
        }

    override suspend fun dismissReview(reviewId: Long) = database.withTransaction {
        val review = dao.review(reviewId) ?: return@withTransaction
        remember(review.notification.fingerprint)
        dao.deleteReview(reviewId)
    }

    // Other writes wait for this transaction, and SQLite moves nothing between its files meanwhile.
    override suspend fun holdingWrites(block: () -> Unit) = database.withTransaction { block() }

    // A row may outlive its seen entry. Restart the retention window when removing it.
    private suspend fun remember(fingerprint: String) {
        val now = System.currentTimeMillis()
        dao.pruneSeen(now - TimeUnit.DAYS.toMillis(90))
        dao.remember(SeenRow(fingerprint, now))
    }
}
