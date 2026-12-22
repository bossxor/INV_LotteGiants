package com.bossxor.lottegiants.ui

import org.junit.Assert.*
import org.junit.Test

class RelayRequestGateTest {
    @Test fun oldAAndBAreRejectedAfterReopeningA() {
        val gate = RelayRequestGate<String>()
        val oldA = requireNotNull(gate.begin("overlay:A"))
        gate.reset()
        val b = requireNotNull(gate.begin("overlay:B"))
        gate.reset()
        val reopenedA = requireNotNull(gate.begin("overlay:A"))

        assertFalse(gate.isCurrent(oldA))
        assertFalse(gate.isCurrent(b))
        gate.finish(oldA, applied = true)
        gate.finish(b, applied = false)
        assertTrue(gate.isCurrent(reopenedA))
        assertNull(gate.begin("overlay:A"))
    }

    @Test fun finishRejectsDuplicateAndFailureAllowsRetry() {
        val gate = RelayRequestGate<String>()
        val failed = requireNotNull(gate.begin("live:A"))
        assertNull(gate.begin("live:A"))
        gate.finish(failed, applied = false)
        val retry = requireNotNull(gate.begin("live:A"))
        gate.finish(retry, applied = true)
        assertNull(gate.begin("live:A"))
        assertNotNull(gate.begin("next:A"))
    }

    @Test fun leavingSameIdForDifferentSlotDoesNotApplyOldResult() {
        val gate = RelayRequestGate<String>()
        val old = requireNotNull(gate.begin("overlay:A"))
        val live = requireNotNull(gate.begin("live:A"))
        assertFalse(gate.isCurrent(old))
        assertTrue(gate.isCurrent(live))
        gate.reset()
        assertFalse(gate.isCurrent(live))
    }
    @Test fun publishesIntoLatestScoreCardAndSkipsMissingSlot() {
        data class Card(val score: Int, val history: List<String>)
        val gate = RelayRequestGate<String>()
        val ticket = requireNotNull(gate.begin("live:A"))
        val beforeRequest = Card(score = 1, history = emptyList())
        var shown = beforeRequest.copy(score = 4, history = listOf("current play"))
        assertFalse(gate.publishIfCurrent<Card>(ticket, current = { null }) { error("slot no longer exists") })
        assertTrue(gate.publishIfCurrent(ticket, current = { shown }) {
            shown = it.copy(history = it.history + "historical play")
        })
        assertEquals(Card(4, listOf("current play", "historical play")), shown)
    }
}
