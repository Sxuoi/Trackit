package id.trackit.capture

import id.trackit.core.NotificationParser
import id.trackit.core.ParseResult
import id.trackit.core.RawNotification
import id.trackit.core.ReviewReason
import id.trackit.core.parse.Redactor
import id.trackit.domain.Capture
import id.trackit.domain.RecordOutcome
import id.trackit.domain.TransactionRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

class CapturePipeline(
    private val parser: NotificationParser,
    private val repository: TransactionRepository,
) {
    suspend fun process(
        notificationKey: String,
        raw: RawNotification,
        redactedMessage: String? = null,
    ): RecordOutcome {
        val result = try {
            if (raw.text == redactedMessage) {
                ParseResult.NeedsReview(ReviewReason.HIDDEN_BY_ANDROID, null)
            } else {
                parser.parse(raw)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            ParseResult.NeedsReview(ReviewReason.UNKNOWN_FORMAT, null)
        }
        if (result is ParseResult.Ignored) return RecordOutcome.IGNORED

        val redacted = raw.copy(
            title = Redactor.redact(raw.title),
            text = Redactor.redact(raw.text),
        )
        val capture = Capture(notificationKey, redacted, result)
        return try {
            repository.record(capture)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // record is idempotent even if the first attempt committed before failing.
            delay(500)
            repository.record(capture)
        }
    }
}
