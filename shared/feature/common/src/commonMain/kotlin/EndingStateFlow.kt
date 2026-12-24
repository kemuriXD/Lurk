package io.github.kemurixd.lurk.feature.common

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalForInheritanceCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.job

/**
 * This state, but whoever collects it is stopped with a [CancellationException] once [owner] has ended. A plain
 * `StateFlow` never completes, so a collector outside [owner] would wait on it for good. On Android the screen's own
 * scope takes care of that; Swift has no such scope.
 */
fun <T> StateFlow<T>.endingWith(owner: CoroutineScope): StateFlow<T> = EndingStateFlow(this, owner.coroutineContext.job)

@OptIn(ExperimentalForInheritanceCoroutinesApi::class)
private class EndingStateFlow<T>(
    private val source: StateFlow<T>,
    private val owner: Job,
) : StateFlow<T> by source {
    override suspend fun collect(collector: FlowCollector<T>): Nothing =
        coroutineScope {
            val watch = owner.invokeOnCompletion { cancel(CancellationException("The owner of this state has ended")) }
            try {
                source.collect(collector)
            } finally {
                watch.dispose()
            }
        }
}
