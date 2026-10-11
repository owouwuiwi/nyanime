package eu.kanade.tachiyomi.data.imported

import kotlinx.coroutines.CancellationException
import java.lang.reflect.InvocationTargetException

/** Package failures are recoverable. Cancellation and fatal VM failures retain their normal semantics. */
internal object ImportedExtensionLoading {
    fun <T> guard(block: () -> T): T = try {
        block()
    } catch (failure: Throwable) {
        var cause = failure
        while (cause is InvocationTargetException && cause.targetException != null) {
            cause = cause.targetException
        }
        when (cause) {
            is CancellationException -> throw cause
            is VirtualMachineError -> throw cause
            is ThreadDeath -> throw cause
            is Exception -> throw cause
            else -> throw ImportedExtensionLoadException(cause)
        }
    }
}

internal class ImportedExtensionLoadException(cause: Throwable) : Exception("Incompatible imported extension implementation", cause)
