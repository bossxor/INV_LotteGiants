package com.bossxor.lottegiants.data

import com.bossxor.lottegiants.domain.GameStatus
import com.bossxor.lottegiants.domain.LotteGameInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class FinalScoreAuthorityTest {
    @Test fun anOlderRelayCannotTurnAConfirmedFinalWinIntoADraw() {
        val official = LotteGameInfo(
            gameId = "fixture", gameDate = "2026-06-01", startTime = "18:30", stadium = "사직",
            isHome = true, opponentCode = "LG", opponentName = "LG", status = GameStatus.ENDED,
            lotteScore = 5, opponentScore = 4,
        )
        val stale = TextRelayData(inn = 10, homeOrAway = "1", currentGameState = GameStateDto(homeScore = "4", awayScore = "4"))
        val result = mergeRelayUnsafe(official, stale)
        assertEquals(5, result.lotteScore)
        assertEquals(4, result.opponentScore)
        assertEquals(4, mergeRelayUnsafe(official.copy(status = GameStatus.LIVE), stale).lotteScore)
    }
}
