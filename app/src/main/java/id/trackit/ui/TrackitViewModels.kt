package id.trackit.ui

import android.app.AppOpsManager
import android.app.Application
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import id.trackit.R
import id.trackit.TrackitApp
import id.trackit.core.Direction
import id.trackit.core.TxType
import id.trackit.domain.ReviewItem
import id.trackit.domain.Totals
import id.trackit.domain.Transaction
import id.trackit.domain.TransactionDetails
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

internal class AccessViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as TrackitApp
    private val status = app.captureStatus
    val connected = status.isConnected
    val disabledPackages = app.sourceSettings.disabledPackages

    var granted by mutableStateOf(status.isAccessGranted())
        private set
    var showSensitiveHelp by mutableStateOf(shouldShowSensitiveHelp())
        private set
    var zone by mutableStateOf(ZoneId.systemDefault())
        private set

    fun refresh() {
        granted = status.isAccessGranted()
        showSensitiveHelp = shouldShowSensitiveHelp()
        zone = ZoneId.systemDefault()
    }

    private fun shouldShowSensitiveHelp(): Boolean {
        if (Build.VERSION.SDK_INT < 35) return false
        return try {
            app.getSystemService(AppOpsManager::class.java)?.checkOpNoThrow(
                "android:receive_sensitive_notifications", app.applicationInfo.uid, app.packageName,
            ) != AppOpsManager.MODE_ALLOWED
        } catch (_: Exception) {
            true
        }
    }

    fun reconnect() = status.requestReconnect()

    fun setEnabled(packageName: String, enabled: Boolean) =
        app.sourceSettings.setEnabled(packageName, enabled)
}

internal sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data object Error : Load<Nothing>
    data class Ready<T>(val data: T) : Load<T>
}

private fun <T> Flow<T>.asLoad(): Flow<Load<T>> =
    map<T, Load<T>> { Load.Ready(it) }.catch { emit(Load.Error) }

internal data class Ledger(val rows: List<Transaction>, val totals: Load<Totals>)

internal enum class Tab(val title: Int, val icon: Int) {
    Transactions(R.string.transactions, R.drawable.ic_transactions),
    Review(R.string.review, R.drawable.ic_review),
    Settings(R.string.settings, R.drawable.ic_settings),
}

internal class LedgerViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = (application as TrackitApp).repository
    val reviews = repository.observeReviewItems().asLoad()
    var month by mutableStateOf(YearMonth.now())
    var tab by mutableStateOf(Tab.Transactions)
    var editor by mutableStateOf<Editor?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    var failedDuplicateId by mutableStateOf<Long?>(null)
        private set

    fun ledger(zone: ZoneId): Flow<Load<Ledger>> {
        val range = monthRange(month, zone)
        return combine(
            repository.observeTransactions(range.fromMillis, range.toMillis),
            // A sum can overflow even when every individual amount is valid and editable.
            repository.observeTotals(range.fromMillis, range.toMillis).asLoad(),
            ::Ledger,
        ).asLoad()
    }

    fun edit(row: Transaction) {
        editor = Editor.Existing(row)
        failed = false
    }

    fun review(item: ReviewItem) {
        editor = Editor.Pending(item)
        failed = false
    }

    fun closeEditor() {
        if (!busy) {
            editor = null
            failed = false
        }
    }

    fun count(id: Long) = write(duplicateId = id) { repository.clearDuplicate(id) }

    fun save() {
        val current = editor ?: return
        val details = current.details() ?: return
        write {
            when (current) {
                is Editor.Existing -> repository.updateTransaction(current.row.id, details)
                is Editor.Pending -> repository.resolveReview(current.item.id, details)
            }
            editor = null
        }
    }

    fun remove() {
        val current = editor ?: return
        write {
            when (current) {
                is Editor.Existing -> repository.deleteTransaction(current.row.id)
                is Editor.Pending -> repository.dismissReview(current.item.id)
            }
            editor = null
        }
    }

    private fun write(duplicateId: Long? = null, action: suspend () -> Unit) {
        if (busy) return
        busy = true
        failed = false
        failedDuplicateId = null
        viewModelScope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = duplicateId == null
                failedDuplicateId = duplicateId
            } finally {
                busy = false
            }
        }
    }
}

internal sealed class Editor(amountIdr: Long?, existing: Transaction? = null) {
    class Pending(val item: ReviewItem) : Editor(item.suggestedAmountIdr)
    class Existing(val row: Transaction) : Editor(row.amountIdr, row)

    var amount by mutableStateOf(amountIdr?.toString().orEmpty())
    var direction by mutableStateOf(existing?.direction)
    var merchant by mutableStateOf(existing?.merchant.orEmpty())
    var type by mutableStateOf(existing?.type)
        private set
    var excluded by mutableStateOf(existing?.excludedFromTotals ?: false)
        private set
    private var exclusionChosen = existing != null

    fun selectType(value: TxType) {
        type = value
        if (!exclusionChosen) excluded = value == TxType.WALLET_TOP_UP
    }

    fun setExclusion(value: Boolean) {
        exclusionChosen = true
        excluded = value
    }

    fun details(): TransactionDetails? {
        return TransactionDetails(
            amountIdr = parseAmount(amount) ?: return null,
            direction = direction ?: return null,
            merchant = merchant.trim().ifEmpty { null },
            type = type ?: return null,
            excludedFromTotals = excluded,
        )
    }
}
