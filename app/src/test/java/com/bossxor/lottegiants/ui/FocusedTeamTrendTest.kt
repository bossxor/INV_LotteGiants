package com.bossxor.lottegiants.ui

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusedTeamTrendTest {
    @Test
    fun latestFocusWinsAcrossLotteHanwhaLotteAndIgnoresStaleSameTeamResponse() = runBlocking {
        val pending = mutableListOf<Pair<String, CompletableDeferred<Int>>>()
        val trend = FocusedTeamTrend(this) { team ->
            val hold = CompletableDeferred<Int>()
            pending += team to hold
            withContext(NonCancellable) { hold.await() }
        }
        trend.focusChanged("LT") // no network before standings or an explicit refresh
        assertTrue(pending.isEmpty())
        val oldLotte = trend.refresh("LT")
        try {
            yield()
            val hanwha = trend.focusChanged("HH")!!
            assertNull(trend.selection.value?.cardFor("LT"))
            yield()
            val latestLotte = trend.focusChanged("LT")!!
            assertNull(trend.selection.value?.cardFor("HH"))
            yield()
            assertEquals(listOf("LT", "HH", "LT"), pending.map { it.first })
            pending[2].second.complete(3)
            latestLotte.join()
            pending[1].second.complete(1)
            hanwha.join()
            pending[0].second.complete(9)
            oldLotte.join()
            assertEquals(3, trend.selection.value?.cardFor("LT"))
            assertNull(trend.selection.value?.cardFor("HH"))
            assertNull(trend.focusChanged("LT")) // no duplicate load for same preference
        } finally {
            pending.forEach { it.second.complete(0) }
        }
    }

    @Test
    fun sameTeamRefreshKeepsVisibleRankAndFailedOtherTeamNeverUsesIt() = runBlocking {
        var calls = 0
        val hold = CompletableDeferred<Int>()
        val trend = FocusedTeamTrend(this) { team ->
            if (team == "HH") error("synthetic offline")
            if (++calls == 1) 4 else hold.await()
        }
        trend.refresh("LT").join()
        val refresh = trend.refresh("LT")
        assertEquals(4, trend.selection.value?.cardFor("LT"))
        hold.complete(5)
        refresh.join()
        assertEquals(5, trend.selection.value?.cardFor("LT"))
        trend.focusChanged("HH")!!.join()
        assertNull(trend.selection.value?.cardFor("HH"))
        assertNull(trend.selection.value?.cardFor("LT"))
    }
}
