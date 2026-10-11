// Modified for Nyanime.
package tachiyomi.data.handlers

import app.cash.sqldelight.SuspendingTransacter
import app.cash.sqldelight.db.SqlDriver
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.asContextElement
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.concurrent.RejectedExecutionException
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.ContinuationInterceptor
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume

/** One owner per database. Nested DAOs must resume on the thread that actually began the transaction. */
internal class DatabaseTransactions(
    private val db: SuspendingTransacter,
    private val driver: SqlDriver,
    private val readers: CoroutineDispatcher,
    private val fallbackWriter: CoroutineDispatcher,
    private val transactionId: ThreadLocal<Int>,
) {
    private class Owner(
        key: CoroutineContext.Key<Owner>,
        val dispatcher: ContinuationInterceptor,
    ) : AbstractCoroutineContextElement(key)

    private val ownerKey = object : CoroutineContext.Key<Owner> {}

    suspend fun <T> dispatch(inTransaction: Boolean, block: suspend () -> T): T {
        val inherited = currentCoroutineContext()[ownerKey]?.dispatcher
        if (!inTransaction) {
            if (driver.currentTransaction() != null) return block()
            return withContext(inherited ?: readers) { block() }
        }
        if (inherited != null) {
            return withContext(inherited) { db.transactionWithResult { block() } }
        }

        // AndroidX owns the writer and its event loop. Pinning a second thread before dispatch
        // made nested writes notify observers on that thread while the outer commit was pending.
        if (driver is SuspendingTransacter.TransactionDispatcher) return begin(block)

        // Synchronous drivers (including JDBC) need a single thread across suspensions.
        val controlJob = Job()
        try {
            return withContext(acquireThread(controlJob)) { begin(block) }
        } finally {
            controlJob.cancel()
        }
    }

    private suspend fun <T> begin(block: suspend () -> T): T = db.transactionWithResult {
        val dispatcher = checkNotNull(currentCoroutineContext()[ContinuationInterceptor])
        val owner = Owner(ownerKey, dispatcher)
        withContext(owner + transactionId.asContextElement(System.identityHashCode(owner))) { block() }
    }

    private suspend fun acquireThread(controlJob: Job): ContinuationInterceptor =
        suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { controlJob.cancel() }
            try {
                fallbackWriter.dispatch(EmptyCoroutineContext) {
                    runBlocking {
                        continuation.resume(checkNotNull(coroutineContext[ContinuationInterceptor]))
                        controlJob.join()
                    }
                }
            } catch (error: RejectedExecutionException) {
                continuation.cancel(IllegalStateException("Unable to acquire the database writer", error))
            }
        }
}
