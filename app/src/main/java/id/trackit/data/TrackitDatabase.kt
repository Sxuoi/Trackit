package id.trackit.data

import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.RoomDatabase
import id.trackit.core.Direction
import id.trackit.core.ReviewReason
import id.trackit.core.TxType

internal const val DATABASE_VERSION = 1

internal data class StoredNotification(
    val fingerprint: String,
    val notificationKey: String,
    val sourcePackage: String,
    val occurredAtMillis: Long,
    val title: String,
    val text: String,
)

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["fingerprint"], unique = true),
        Index(value = ["occurredAtMillis"]),
        Index(value = ["amountIdr", "direction", "duplicateOfId", "occurredAtMillis"]),
        Index(value = ["duplicateOfId", "sourcePackage"]),
    ],
    foreignKeys = [
        ForeignKey(
            entity = TransactionRow::class,
            parentColumns = ["id"],
            childColumns = ["duplicateOfId"],
        ),
    ],
)
internal data class TransactionRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @Embedded val notification: StoredNotification,
    val amountIdr: Long,
    val direction: Direction,
    val merchant: String?,
    val type: TxType,
    val bankCategory: String?,
    val duplicateOfId: Long?,
    val excludedFromTotals: Boolean,
)

@Entity(
    tableName = "reviews",
    indices = [
        Index(value = ["fingerprint"], unique = true),
        Index(value = ["occurredAtMillis"]),
    ],
)
internal data class ReviewRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @Embedded val notification: StoredNotification,
    val reason: ReviewReason,
    val suggestedAmountIdr: Long?,
)

@Entity(tableName = "seen", indices = [Index(value = ["seenAtMillis"])])
internal data class SeenRow(
    @PrimaryKey val fingerprint: String,
    val seenAtMillis: Long,
)

@Database(
    entities = [TransactionRow::class, ReviewRow::class, SeenRow::class],
    version = DATABASE_VERSION,
    exportSchema = true,
)
internal abstract class TrackitDatabase : RoomDatabase() {
    abstract fun transactions(): TransactionDao
}
