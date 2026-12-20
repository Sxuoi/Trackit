package id.trackit.capture

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

internal class CaptureQueue(scope: CoroutineScope, private val onFailure: () -> Unit) {
    // Listener callbacks cannot suspend or drop a post when the database is busy.
    private val pending = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    init {
        scope.launch {
            for (task in pending) runIsolated(task)
        }
    }

    fun enqueue(task: suspend () -> Unit) {
        pending.trySend(task).getOrThrow()
    }

    fun <T> enqueueSnapshot(read: () -> List<T>, process: suspend (T) -> Unit) {
        enqueue {
            for (item in read()) runIsolated { process(item) }
        }
    }

    // A cancelled capture must not cancel the process-wide consumer or the rest of a snapshot.
    private suspend fun runIsolated(task: suspend () -> Unit) = coroutineScope {
        launch {
            try {
                task()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                onFailure()
            }
        }.join()
    }
}
