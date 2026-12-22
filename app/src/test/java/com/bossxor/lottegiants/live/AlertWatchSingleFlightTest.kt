package com.bossxor.lottegiants.live

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class AlertWatchSingleFlightTest {
    @Test
    fun simultaneousServiceStartsCheckEligibilityAndPollOnce() = runBlocking<Unit> {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val flight = AlertWatchSingleFlight(scope)
            val ready = CompletableDeferred<Unit>()
            val entered = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val polls = AtomicInteger(0)
            val accepted = (1..32).map {
                async(Dispatchers.Default) {
                    ready.await()
                    flight.start {
                        polls.incrementAndGet()
                        entered.complete(Unit)
                        release.await()
                    }
                }
            }
            ready.complete(Unit)
            assertEquals(1, accepted.awaitAll().count { it })
            withTimeout(5000) { entered.await() }
            assertEquals(1, polls.get())
            release.complete(Unit)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun completedCheckDoesNotBlockLaterServiceStart() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val flight = AlertWatchSingleFlight(scope)
            var polls = 0
            assertTrue(flight.start { polls++ })
            assertTrue(flight.start { polls++ })
            assertEquals(2, polls)
        } finally {
            scope.cancel()
        }
    }
}
