package id.trackit.capture

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class CaptureQueueTest {
    @Test
    fun suspendedWorkFinishesBeforeSnapshotAndSubsequentPosts() = runTest {
        val queue = CaptureQueue(backgroundScope) { error("Unexpected failure") }
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val finished = CompletableDeferred<Unit>()
        val events = mutableListOf<String>()
        queue.enqueue {
            started.complete(Unit)
            release.await()
            events += "first"
        }
        queue.enqueueSnapshot({ listOf("a", "b") }) { events += it }
        queue.enqueue {
            events += "last"
            finished.complete(Unit)
        }
        started.await()
        assertEquals(emptyList<String>(), events)
        release.complete(Unit)
        finished.await()
        assertEquals(listOf("first", "a", "b", "last"), events)
    }

    @Test
    fun inaccessibleSnapshotBadItemAndCancellationDoNotStopConsumer() = runTest {
        var failures = 0
        val queue = CaptureQueue(backgroundScope) { failures++ }
        val events = mutableListOf<Int>()
        val finished = CompletableDeferred<Unit>()
        queue.enqueueSnapshot<Int>({ throw SecurityException() }) { events += it }
        queue.enqueueSnapshot({ listOf(1, 2, 3, 4) }) {
            when (it) {
                2 -> error("Malformed")
                3 -> throw CancellationException()
                else -> events += it
            }
        }
        queue.enqueue {
            events += 5
            finished.complete(Unit)
        }
        finished.await()
        assertEquals(listOf(1, 4, 5), events)
        assertEquals(2, failures)
    }
}
