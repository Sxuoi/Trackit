package id.trackit.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import id.trackit.core.Direction
import id.trackit.core.TxType
import id.trackit.domain.ReviewItem
import id.trackit.domain.Totals
import id.trackit.domain.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
internal interface TransactionDao {
    @Query(
        """
        SELECT id, amountIdr, direction, merchant, type, bankCategory, sourcePackage,
               occurredAtMillis, duplicateOfId, excludedFromTotals,
               CASE WHEN title = '' THEN text
                    WHEN text = '' THEN title
                    ELSE title || char(10) || text END AS rawText
        FROM transactions
        WHERE occurredAtMillis >= :fromMillis AND occurredAtMillis < :toMillis
        ORDER BY occurredAtMillis DESC, id DESC
        """,
    )
    fun observeTransactions(fromMillis: Long, toMillis: Long): Flow<List<Transaction>>

    @Query(
        """
        SELECT COALESCE(SUM(CASE WHEN direction = 'OUT' THEN amountIdr END), 0) AS spentIdr,
               COALESCE(SUM(CASE WHEN direction = 'IN' THEN amountIdr END), 0) AS receivedIdr
        FROM transactions
        WHERE occurredAtMillis >= :fromMillis AND occurredAtMillis < :toMillis
          AND duplicateOfId IS NULL AND excludedFromTotals = 0
        """,
    )
    fun observeTotals(fromMillis: Long, toMillis: Long): Flow<Totals>

    @Query(
        """
        SELECT id, sourcePackage, occurredAtMillis, title, text, reason, suggestedAmountIdr
        FROM reviews ORDER BY occurredAtMillis DESC, id DESC
        """,
    )
    fun observeReviewItems(): Flow<List<ReviewItem>>

    @Query(
        """
        SELECT EXISTS(SELECT 1 FROM seen WHERE fingerprint = :fingerprint)
            OR EXISTS(SELECT 1 FROM transactions WHERE fingerprint = :fingerprint)
            OR EXISTS(SELECT 1 FROM reviews WHERE fingerprint = :fingerprint)
        """,
    )
    suspend fun contains(fingerprint: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun remember(row: SeenRow)

    @Query("DELETE FROM seen WHERE seenAtMillis < :cutoff")
    suspend fun pruneSeen(cutoff: Long)

    @Query(
        """
        SELECT t.id, t.amountIdr, t.direction, t.sourcePackage, t.notificationKey, t.title,
               t.text, t.occurredAtMillis, t.duplicateOfId,
               EXISTS(SELECT 1 FROM transactions AS d
                      WHERE d.duplicateOfId = t.id AND d.sourcePackage = :incomingPackage)
                   AS hasDuplicateFromIncomingPackage
        FROM transactions AS t
        WHERE t.amountIdr = :amountIdr AND t.direction = :direction
          AND t.duplicateOfId IS NULL AND t.occurredAtMillis BETWEEN :earliest AND :latest
        """,
    )
    suspend fun candidates(
        amountIdr: Long,
        direction: Direction,
        incomingPackage: String,
        earliest: Long,
        latest: Long,
    ): List<DuplicateCandidate>

    @Insert
    suspend fun insertTransaction(row: TransactionRow): Long

    @Query(
        """
        UPDATE transactions SET amountIdr = :amountIdr, direction = :direction, merchant = :merchant,
            type = :type, excludedFromTotals = :excludedFromTotals
        WHERE id = :id
        """,
    )
    suspend fun updateTransaction(
        id: Long,
        amountIdr: Long,
        direction: Direction,
        merchant: String?,
        type: TxType,
        excludedFromTotals: Boolean,
    )

    @Query("UPDATE transactions SET duplicateOfId = NULL WHERE id = :id")
    suspend fun clearDuplicate(id: Long)

    @Query("SELECT fingerprint FROM transactions WHERE id = :id")
    suspend fun transactionFingerprint(id: Long): String?

    @Query("SELECT id FROM transactions WHERE duplicateOfId = :id ORDER BY occurredAtMillis, id LIMIT 1")
    suspend fun oldestDuplicate(id: Long): Long?

    @Query("UPDATE transactions SET duplicateOfId = :newId WHERE duplicateOfId = :oldId")
    suspend fun repointDuplicates(oldId: Long, newId: Long)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteTransaction(id: Long)

    @Insert
    suspend fun insertReview(row: ReviewRow)

    @Query("SELECT * FROM reviews WHERE id = :id")
    suspend fun review(id: Long): ReviewRow?

    @Query("DELETE FROM reviews WHERE id = :id")
    suspend fun deleteReview(id: Long)
}
