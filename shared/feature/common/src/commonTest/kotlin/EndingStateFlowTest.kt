package io.github.kemurixd.lurk.feature.common

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class EndingStateFlowTest {
    private val owner = CoroutineScope(Job())
    private val source = MutableStateFlow(1)
    private val state = source.endingWith(owner)

    @Test
    fun followsTheSource() =
        runTest {
            val seen = mutableListOf<Int>()
            backgroundScope.launch { state.map { it * 10 }.collect { seen += it } }
            runCurrent()
            source.value = 2
            runCurrent()

            assertEquals(listOf(10, 20), seen)
            assertEquals(2, state.value)
        }

    @Test
    fun collectorsEndWithTheOwner() =
        runTest {
            val collector = backgroundScope.launch { state.collect {} }
            val mapped = backgroundScope.launch { state.map { it * 10 }.collect {} }
            runCurrent()
            assertTrue(collector.isActive && mapped.isActive)

            owner.cancel()
            runCurrent()

            assertTrue(collector.isCompleted && mapped.isCompleted)
            assertEquals(0, source.subscriptionCount.value)
            assertEquals(1, state.value)
        }

    @Test
    fun collectingAfterTheEndReturnsAtOnce() =
        runTest {
            owner.cancel()

            val collector = backgroundScope.launch { state.collect {} }
            runCurrent()

            assertTrue(collector.isCompleted)
        }

    @Test
    fun aCollectorThatStopsLeavesTheOwnerAlone() =
        runTest {
            assertEquals(1, state.first())
            val collector = backgroundScope.launch { state.collect {} }
            runCurrent()
            collector.cancel()
            runCurrent()

            assertEquals(0, source.subscriptionCount.value)
            assertFalse(owner.coroutineContext[Job]!!.isCancelled)
        }
}
