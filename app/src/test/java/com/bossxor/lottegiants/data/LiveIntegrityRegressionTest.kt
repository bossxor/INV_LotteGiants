package com.bossxor.lottegiants.data

import com.bossxor.lottegiants.domain.GameStatus
import com.bossxor.lottegiants.domain.LineupSlot
import com.bossxor.lottegiants.domain.LotteGameInfo
import com.bossxor.lottegiants.domain.PitcherLine
import com.bossxor.lottegiants.domain.WinProb
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class LiveIntegrityRegressionTest {
    private val base = LotteGameInfo(
        gameId = "20260601LGLT02026", gameDate = "2026-06-01", startTime = "18:30",
        stadium = "사직", isHome = true, opponentCode = "LG", opponentName = "LG",
        status = GameStatus.LIVE, inning = 9, isTopInning = false, isLotteBatting = true,
        lotteScore = 4, opponentScore = 4, lotteHits = 8, lotteErrors = 2, lotteBb = 3,
    )

    @Test fun onlyOpposingProbabilityIsComplemented() {
        assertEquals(0.20, WinProb.focusWinProb(null, 80.0, true)!!, 0.0001)
        assertEquals(0.25, WinProb.focusWinProb(75.0, null, false)!!, 0.0001)
        assertEquals(0.20, WinProb.focusWinProb(20.0, 80.0, true)!!, 0.0001)
    }

    @Test fun explicitKboFinalWinsOverStaleRainReason() {
        val row = KboOfficialGame(gameState = 3, cancelScId = 1, cancelScNm = "우천중단", homeScore = 5, awayScore = 4)
        assertEquals(GameStatus.ENDED, row.status())
        assertEquals(GameStatus.CANCELED, row.copy(gameState = 4).status())
    }

    @Test fun missingTeamTotalsRemainKnownButExplicitZeroMayCorrect() {
        val relay = Json.decodeFromString<TextRelayData>(
            """{"inn":9,"homeOrAway":"1","currentGameState":{"homeScore":"4","awayScore":"4","out":"2"}}""",
        )
        val retained = mergeRelayUnsafe(base, relay)
        assertEquals(listOf(8, 2, 3), listOf(retained.lotteHits, retained.lotteErrors, retained.lotteBb))
        val corrected = mergeRelayUnsafe(base, relay.copy(currentGameState = relay.currentGameState!!.copy(homeError = "0")))
        assertEquals(0, corrected.lotteErrors)
    }

    @Test fun missingHalfDoesNotInventTopInning() {
        val withoutHalf = mergeRelayUnsafe(base, TextRelayData(inn = 9))
        assertFalse(withoutHalf.isTopInning)
        assertTrue(withoutHalf.isLotteBatting)
        val explicitTop = mergeRelayUnsafe(base, TextRelayData(inn = 10, homeOrAway = "2"))
        assertTrue(explicitTop.isTopInning)
        assertFalse(explicitTop.isLotteBatting)
    }

    @Test fun missingSeasonAverageDoesNotBorrowFromAnotherPlayerInSameSlot() {
        val roster = LineupDto(batter = listOf(
            LineupBatterDto(name = "선발", pcode = "p1", batOrder = 5, seqno = 1, seasonHra = 0.321),
            LineupBatterDto(name = "대타", pcode = "p2", batOrder = 5, seqno = 2),
        ))
        val result = mergeRelayUnsafe(base, TextRelayData(inn = 9, homeOrAway = "1", homeLineup = roster))
        assertEquals(0.321, result.lotteLineup.single().seasonAvg!!, 0.0001)
        assertNull(result.lotteBenchBatters.single().seasonAvg)
    }

    @Test fun missingRosterPreservesKnownPlayerRecords() {
        val populated = base.copy(
            lotteLineup = listOf(LineupSlot(batOrder = 1, name = "선발", position = "", todayAtBats = 3, todayHits = 2)),
            lotteBenchBatters = listOf(LineupSlot(batOrder = 1, name = "대타", position = "")),
            lottePitchers = listOf(PitcherLine(name = "투수", pitchCount = 85, strikeouts = 9)),
        )
        val relay = TextRelayData(inn = 9, homeOrAway = "1", currentGameState = GameStateDto(homeScore = "5", awayScore = "4"))
        val merged = mergeRelayUnsafe(populated, relay)
        assertEquals(5, merged.lotteScore)
        assertEquals(2, merged.lotteLineup.single().todayHits)
        assertEquals("대타", merged.lotteBenchBatters.single().name)
        assertEquals(9, merged.lottePitchers.single().strikeouts)
    }
}
