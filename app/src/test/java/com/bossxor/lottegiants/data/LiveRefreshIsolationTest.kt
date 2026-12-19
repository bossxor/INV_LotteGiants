package com.bossxor.lottegiants.data

import com.bossxor.lottegiants.domain.GameStatus
import com.bossxor.lottegiants.domain.LineupSlot
import com.bossxor.lottegiants.domain.LiveSnapshot
import com.bossxor.lottegiants.domain.LotteGameInfo
import com.bossxor.lottegiants.domain.PitcherLine
import com.bossxor.lottegiants.domain.RelayText
import com.bossxor.lottegiants.domain.WinProbPoint
import org.junit.Assert.*
import org.junit.Test

class LiveRefreshIsolationTest {
    private val official = LotteGameInfo(
        gameId = "DH2", gameDate = "2026-06-01", startTime = "18:30", stadium = "사직",
        isHome = true, opponentCode = "LG", opponentName = "LG", status = GameStatus.LIVE,
        inning = 7, isTopInning = false, lotteScore = 2, opponentScore = 5,
    )
    private val previous = LiveSnapshot(
        lotteGame = official.copy(
            lotteScore = 1, lotteHits = 7,
            lotteLineup = listOf(LineupSlot(1, "선발", "포수", todayHits = 2)),
            lottePitchers = listOf(PitcherLine(name = "선발투수", pitchCount = 77)),
            recentTexts = listOf(RelayText(11, "안타", 0, 1, true)),
        ),
        winProbSeries = listOf(WinProbPoint(0, "이전", 0.98)),
    )

    @Test fun neverReuseAnotherMatchsSeriesOrPlayers() {
        val other = previous.copy(lotteGame = previous.lotteGame!!.copy(gameId = "DH1"))
        val result = assembleLiveRefresh(other, official, null)
        assertTrue(result.winProbSeries.isEmpty())
        assertTrue(result.game.recentTexts.isEmpty())
        assertTrue(result.game.lotteLineup.isEmpty())
        assertEquals(2, result.game.lotteScore)
    }

    @Test fun retainsSameMatchDataWhenRelayIsTemporarilyMissing() {
        val result = assembleLiveRefresh(previous, official, null)
        assertEquals(2, result.game.lotteScore)
        assertEquals(5, result.game.opponentScore)
        assertEquals(7, result.game.lotteHits)
        assertEquals(previous.lotteGame!!.recentTexts, result.game.recentTexts)
        assertEquals(previous.lotteGame.lotteLineup, result.game.lotteLineup)
        assertEquals(previous.winProbSeries, result.winProbSeries)
    }

    @Test fun fastRefreshShowsTheActualPitchersCountInSummary() {
        val relay = TextRelayData(
            inn = 7, homeOrAway = "1",
            awayLineup = LineupDto(pitcher = listOf(LineupPitcherDto(name = "원정", pcode = "LG45", pitchCount = 85))),
            currentGameState = GameStateDto(homeScore = "2", awayScore = "5", pitcher = "LG45"),
        )
        val result = assembleLiveRefresh(previous, official, relay)
        assertEquals(85, result.game.opponentPitchers.single().pitchCount)
        assertEquals(85, result.game.currentPitcherPitchCount)
    }
}
