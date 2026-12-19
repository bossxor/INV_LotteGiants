package com.bossxor.lottegiants.ui

import com.bossxor.lottegiants.domain.EntryPlayer
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class RosterTeamSwitchTest {
    @Test fun failedSwitchClearsPreviousTeamsPlayersAndLateResponseCannotRestoreThem() = runBlocking {
        val oldStarted = CompletableDeferred<Unit>()
        val finishOld = CompletableDeferred<Unit>()
        val controller = PlayerRosterController(
            this,
            readCache = { if (it == "LT") listOf(EntryPlayer("cached LT")) else emptyList() },
            fetch = { code, _ -> when (code) {
                "LG" -> withContext(NonCancellable) {
                    oldStarted.complete(Unit)
                    finishOld.await()
                    listOf(EntryPlayer("late LG"))
                }
                "KT" -> listOf(EntryPlayer("fresh KT"))
                else -> error("offline")
            } },
        )
        controller.load("LT", false, false).join()
        assertEquals("cached LT", controller.players.value.single().name)
        val old = controller.load("LG", false, false)
        oldStarted.await()
        controller.load("KT", false, false).join()
        assertEquals("fresh KT", controller.players.value.single().name)
        controller.load("SS", false, false).join()
        finishOld.complete(Unit)
        old.join()
        assertEquals("SS", controller.team.value)
        assertTrue(controller.players.value.isEmpty())
        assertFalse(controller.loading.value)
    }

    @Test fun refreshingSameTeamOfflineKeepsThatTeamsOwnData() = runBlocking {
        val controller = PlayerRosterController(this, { emptyList() }, { _, force ->
            if (force) error("offline") else listOf(EntryPlayer("current"))
        })
        controller.load("LT", false, false).join()
        controller.load("LT", true, false).join()
        assertEquals("current", controller.players.value.single().name)
    }
}
