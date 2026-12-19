package com.bossxor.lottegiants.live

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Claims the startup slot before checking eligibility or starting either scan. */
internal class AlertWatchSingleFlight(private val scope: CoroutineScope) {
    private var job: Job? = null

    @Synchronized
    fun start(block: suspend () -> Unit): Boolean {
        if (job?.isCompleted == false) return false
        val next = scope.launch(start = CoroutineStart.LAZY) { block() }
        job = next
        return next.start()
    }
}
