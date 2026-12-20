package id.trackit.capture

import id.trackit.core.Direction
import id.trackit.core.IgnoreReason
import id.trackit.core.NotificationParser
import id.trackit.core.ParseResult
import id.trackit.core.ParsedTransaction
import id.trackit.core.RawNotification
import id.trackit.core.ReviewReason
import id.trackit.core.TxType
import id.trackit.core.parse.IndonesianNotificationParser
import id.trackit.domain.Capture
import id.trackit.domain.RecordOutcome
import id.trackit.domain.TransactionDetails
import id.trackit.domain.TransactionRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class CapturePipelineTest {
    private val raw = RawNotification("id.dana", "Kode 1234567890", "Rp25.000 ke 081234567890", 1234L)
    private val masked = raw.copy(title = "Kode ****7890", text = "Rp25.000 ke ****7890")
    private val repository = RecordingRepository()

    @Test
    fun parsesOriginalAndRecordsOnlyRedactedFieldsWithOriginalKeyAndTimestamp() = runTest {
        val result = ParseResult.Transaction(
            ParsedTransaction(25_000, Direction.OUT, null, TxType.TRANSFER),
        )
        val parser = NotificationParser {
            assertEquals(raw, it)
            result
        }
        val outcome = CapturePipeline(parser, repository).process("key", raw)
        assertEquals(RecordOutcome.SAVED, outcome)
        assertEquals(Capture("key", masked, result), repository.captures.single())
    }

    @Test
    fun currentSystemMessageGoesToReviewWithoutParsingOrGuessingAnAmount() = runTest {
        val pipeline = CapturePipeline({ throw AssertionError("Parsed hidden text") }, repository)
        for (message in listOf("Sensitive notification content hidden", "Konten notifikasi sensitif disembunyikan")) {
            val outcome = pipeline.process("key", raw.copy(text = message), redactedMessage = message)
            assertEquals(RecordOutcome.SENT_TO_REVIEW, outcome)
            val result = ParseResult.NeedsReview(ReviewReason.HIDDEN_BY_ANDROID, null)
            assertEquals(Capture("key", masked.copy(text = message), result), repository.captures.last())
        }
    }

    @Test
    fun onlyAnExactMatchWithAnAvailableSystemMessageBypassesParsing() = runTest {
        val pipeline = CapturePipeline(IndonesianNotificationParser(), repository)
        val message = "Sensitive notification content hidden"
        assertEquals(RecordOutcome.IGNORED, pipeline.process("older", raw.copy(text = message)))
        assertEquals(RecordOutcome.IGNORED, pipeline.process("partial", raw.copy(text = "Info: $message"), message))
        val otp = raw.copy(title = "DANA", text = "Kode OTP 123456 untuk pembayaran Rp25.000")
        assertEquals(RecordOutcome.IGNORED, pipeline.process("otp", otp, message))
        assertTrue(repository.captures.isEmpty())
    }

    @Test
    fun reviewPreservesSuggestionAndMasksBothFields() = runTest {
        val result = ParseResult.NeedsReview(ReviewReason.NO_DIRECTION, 25_000L)
        val pipeline = CapturePipeline({ result }, repository)
        assertEquals(RecordOutcome.SENT_TO_REVIEW, pipeline.process("review", raw))
        assertEquals(Capture("review", masked, result), repository.captures.single())
    }

    @Test
    fun ignoredNotificationsNeverReachRepository() = runTest {
        for (reason in IgnoreReason.entries) {
            val pipeline = CapturePipeline({ ParseResult.Ignored(reason) }, repository)
            assertEquals(RecordOutcome.IGNORED, pipeline.process("key", raw))
        }
        assertTrue(repository.captures.isEmpty())
    }

    @Test
    fun parserFailureGoesToReviewWithoutGuessing() = runTest {
        val pipeline = CapturePipeline({ error("Cannot parse") }, repository)
        pipeline.process("bad", raw)
        val result = ParseResult.NeedsReview(ReviewReason.UNKNOWN_FORMAT, null)
        assertEquals(Capture("bad", masked, result), repository.captures.single())
    }

    @Test
    fun cancellationPropagatesWithoutRecording() = runTest {
        val cancellation = CancellationException()
        val pipeline = CapturePipeline({ throw cancellation }, repository)
        try {
            pipeline.process("key", raw)
            fail("Cancellation was swallowed")
        } catch (caught: CancellationException) {
            assertSame(cancellation, caught)
        }
        assertTrue(repository.captures.isEmpty())
    }

    @Test
    fun transientWriteFailureRetriesOnlyTheRedactedCapture() = runTest {
        var parses = 0
        val result = ParseResult.NeedsReview(ReviewReason.UNKNOWN_FORMAT, null)
        val pipeline = CapturePipeline({
            parses++
            result
        }, repository)
        repository.nextFailure = IllegalStateException()
        assertEquals(RecordOutcome.SENT_TO_REVIEW, pipeline.process("key", raw))
        assertEquals(1, parses)
        val expected = Capture("key", masked, result)
        assertEquals(listOf(expected, expected), repository.captures)
    }

    @Test
    fun cancelledWriteIsNeverRetried() = runTest {
        val pipeline = CapturePipeline({ ParseResult.NeedsReview(ReviewReason.NO_DIRECTION, null) }, repository)
        val cancellation = CancellationException()
        repository.nextFailure = cancellation
        try {
            pipeline.process("key", raw)
            fail("Cancelled write was retried or swallowed")
        } catch (caught: CancellationException) {
            assertSame(cancellation, caught)
        }
        assertEquals(1, repository.captures.size)
    }
}

private class RecordingRepository : TransactionRepository {
    val captures = mutableListOf<Capture>()
    var nextFailure: Exception? = null

    override suspend fun record(capture: Capture): RecordOutcome {
        captures += capture
        nextFailure?.let {
            nextFailure = null
            throw it
        }
        return when (capture.result) {
            is ParseResult.NeedsReview -> RecordOutcome.SENT_TO_REVIEW
            is ParseResult.Transaction -> RecordOutcome.SAVED
            is ParseResult.Ignored -> error("Ignored notification reached repository")
        }
    }

    private fun unexpected(): Nothing = error("Capture must only call record")
    override fun observeTransactions(fromMillis: Long, toMillis: Long) = unexpected()
    override fun observeTotals(fromMillis: Long, toMillis: Long) = unexpected()
    override fun observeReviewItems() = unexpected()
    override suspend fun updateTransaction(id: Long, details: TransactionDetails) = unexpected()
    override suspend fun clearDuplicate(id: Long) = unexpected()
    override suspend fun deleteTransaction(id: Long) = unexpected()
    override suspend fun resolveReview(reviewId: Long, details: TransactionDetails) = unexpected()
    override suspend fun dismissReview(reviewId: Long) = unexpected()
    override suspend fun holdingWrites(block: () -> Unit) = unexpected()
}
