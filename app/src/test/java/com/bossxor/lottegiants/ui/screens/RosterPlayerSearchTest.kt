package com.bossxor.lottegiants.ui.screens

import com.bossxor.lottegiants.domain.EntryPlayer
import org.junit.Assert.assertEquals
import org.junit.Test

class RosterPlayerSearchTest {
    private val players = listOf(
        EntryPlayer("김선수", position = "내야수", backNumber = "0"),
        EntryPlayer("박선수", position = "외야수", backNumber = "00"),
        EntryPlayer("이선수", position = "포수", backNumber = "10"),
        EntryPlayer("최선수", position = "투수"),
    )

    @Test fun bareNumbersAreExactAndPreserveLeadingZeros() {
        assertEquals(listOf(players[0]), filterRosterPlayers(players, "0"))
        assertEquals(listOf(players[1]), filterRosterPlayers(players, "00"))
        assertEquals(listOf(players[2]), filterRosterPlayers(players, "10"))
    }

    @Test fun prefixedNumbersAreExactAndMissingNumbersDoNotMatch() {
        assertEquals(listOf(players[1]), filterRosterPlayers(players, "  #00 "))
        assertEquals(listOf(players[0]), filterRosterPlayers(players, "# 0"))
        assertEquals(emptyList<EntryPlayer>(), filterRosterPlayers(players, "#"))
        assertEquals(emptyList<EntryPlayer>(), filterRosterPlayers(players, "#9"))
    }

    @Test fun namesAndPositionsStillSupportPartialSearch() {
        assertEquals(players, filterRosterPlayers(players, "  "))
        assertEquals(listOf(players[0]), filterRosterPlayers(players, "김"))
        assertEquals(players.take(2), filterRosterPlayers(players, "야수"))
    }
    @Test fun searchMissDoesNotSuggestReloadingAnAlreadyLoadedRoster() {
        org.junit.Assert.assertTrue(rosterEmptyDescription(hasRoster = true).contains("검색 결과"))
        org.junit.Assert.assertFalse(rosterEmptyDescription(hasRoster = true).contains("새로고침"))
        org.junit.Assert.assertTrue(rosterEmptyDescription(hasRoster = false).contains("새로고침"))
    }
}
