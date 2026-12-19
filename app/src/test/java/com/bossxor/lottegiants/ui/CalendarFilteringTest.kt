package com.bossxor.lottegiants.ui

import com.bossxor.lottegiants.domain.GameStatus
import com.bossxor.lottegiants.domain.MiniGame
import com.bossxor.lottegiants.domain.KBO_ZONE
import com.bossxor.lottegiants.domain.kboToday
import java.time.ZonedDateTime
import org.junit.Assert.*
import org.junit.Test

class CalendarFilteringTest {
    private val otherGame = MiniGame("other", "롯데", "삼성", 2, 7, GameStatus.ENDED, "종료",
        homeTeamCode = "LT", awayTeamCode = "SS")

    private val teamGame = otherGame.copy(gameId = "team", homeName = "KT", homeTeamCode = "KT")

    @Test fun otherTeamsPartialSeasonDoesNotHideKnownMonthlyGame() {
        val fallback = teamSeasonSelection(listOf(otherGame), listOf(otherGame, teamGame), "KT", true)
        assertEquals(listOf(teamGame), fallback.games)
        assertFalse(fallback.usesSeasonData)
        val complete = teamSeasonSelection(listOf(otherGame), listOf(teamGame), "KT", false)
        assertTrue(complete.games.isEmpty())
        assertTrue(complete.usesSeasonData)
    }

    @Test fun filterExcludesOtherTeamsFromMarkersAndAgenda() {
        assertTrue(filterResultGames(listOf(otherGame), "KT").isEmpty())
        assertEquals(listOf(otherGame, teamGame), filterResultGames(listOf(otherGame, teamGame), ""))
        assertTrue(calendarNoGamesMessage("KT").startsWith("KT "))
        assertEquals("경기가 없습니다.", calendarNoGamesMessage(""))
    }

    @Test fun kboTodayCrossesAtFive() {
        val before = ZonedDateTime.of(2027, 3, 1, 4, 59, 59, 0, KBO_ZONE)
        assertEquals("2027-02-28", kboToday(before).toString())
        assertEquals("2027-03-01", kboToday(before.plusSeconds(1)).toString())
    }
}
