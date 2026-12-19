package com.bossxor.lottegiants.data

import com.bossxor.lottegiants.domain.EntryPlayer
import org.junit.Assert.*
import org.junit.Test

class RosterCachePolicyTest {
    private val firstTeam = EntryPlayer("1군", playerCode = "A", backNumber = "0")
    private val futures = EntryPlayer("퓨처스", playerCode = "B", backNumber = "00")

    @Test fun interimRegistrationNeverDisplacesExistingFullRoster() {
        val cached = listOf(firstTeam, futures)
        val registration = listOf(firstTeam.copy(playerCode = ""))
        val result = chooseRosterSource(cached, emptyList(), registration)
        assertEquals(cached, result.players)
        assertFalse(result.persist)
    }

    @Test fun registrationAloneIsUsableButMustNotPersistAsFullRoster() {
        val result = chooseRosterSource(emptyList(), emptyList(), listOf(firstTeam))
        assertEquals(listOf(firstTeam), result.players)
        assertFalse(result.persist)
    }

    @Test fun officialFullRosterCanUpdatePersistedRows() {
        val result = chooseRosterSource(listOf(firstTeam), listOf(firstTeam, futures), emptyList())
        assertEquals(listOf(firstTeam, futures), result.players)
        assertTrue(result.persist)
    }
}
