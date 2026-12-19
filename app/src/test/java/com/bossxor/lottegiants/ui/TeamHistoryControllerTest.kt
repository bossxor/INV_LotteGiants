package com.bossxor.lottegiants.ui

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TeamHistoryControllerTest {
    @Test
    fun switchingTeamImmediatelyHidesOldRankAndIgnoresItsLateFetch() = runBlocking {
        val slowSamsung = CompletableDeferred<Int>()
        val kiwoom = CompletableDeferred<Int>()
        val history = TeamHistoryController(this) { team ->
            when (team) {
                "LT" -> 3
                "SS" -> withContext(NonCancellable) { slowSamsung.await() }
                "WO" -> kiwoom.await()
                else -> error("unknown synthetic team")
            }
        }

        history.open("LT").join()
        assertEquals(3, history.selection.value?.cardFor("LT"))
        val oldRequest = history.open("SS")
        try {
            assertNull(history.selection.value?.cardFor("SS"))
            assertNull(history.selection.value?.cardFor("LT"))
            yield()

            val current = history.open("WO")
            assertNull(history.selection.value?.cardFor("WO"))
            kiwoom.complete(5)
            current.join()
            assertEquals(5, history.selection.value?.cardFor("WO"))
            slowSamsung.complete(2)
            oldRequest.join()
            assertEquals(5, history.selection.value?.cardFor("WO"))
            assertNull(history.selection.value?.cardFor("SS"))
        } finally {
            slowSamsung.complete(2)
            kiwoom.complete(5)
            oldRequest.join()
        }
    }

    @Test
    fun exactTeamIsLoadedAndOfflineFailureNeverUsesAnotherTeamsRank() = runBlocking {
        val requested = mutableListOf<String>()
        val history = TeamHistoryController(this) { team ->
            requested += team
            if (team == "LT") error("synthetic offline load")
            1
        }
        history.open("SS").join()
        history.open("LT").join()

        assertEquals(listOf("SS", "LT"), requested)
        assertNull(history.selection.value?.cardFor("LT"))
        assertNull(history.selection.value?.cardFor("SS"))
    }
    @Test fun offlineFailureIsACompletedStateAndRetryRecovers() = runBlocking {
        var offline = true
        val history = TeamHistoryController(this) { _: String ->
            if (offline) error("offline")
            5
        }
        val first = history.open("SS")
        val pending = history.selection.value
        first.join()
        val failed = history.selection.value
        org.junit.Assert.assertNotEquals(pending, failed)
        offline = false
        history.open("SS").join()
        assertEquals(5, history.selection.value?.cardFor("SS"))
    }
}
