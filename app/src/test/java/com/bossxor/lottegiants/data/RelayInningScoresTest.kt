package com.bossxor.lottegiants.data

import org.junit.Assert.assertEquals
import org.junit.Test

class RelayInningScoresTest {
    private val home = GameDto(gameId = "fixture", homeTeamCode = "LT", awayTeamCode = "SS",
        statusCode = "STARTED").toLotteBase()

    @Test fun sparseKeysNeverMoveAThirdInningScoreIntoTheSecond() {
        val feed = TextRelayData(inningScore = InningScoreDto(
            home = mapOf("3" to "2", "1" to "0"),
            away = mapOf("1" to "1", "2" to "0", "4" to "X")))
        val g = mergeRelayUnsafe(home, feed)
        assertEquals(listOf("0", "-", "2"), g.lotteInningScores)
        assertEquals(listOf("1", "0", "-", "X"), g.opponentInningScores)
    }

    @Test fun sparseUpdatesRetainKnownOfficialCellsWhileApplyingCorrections() {
        val g = mergeRelayUnsafe(home.copy(lotteInningScores = listOf("1", "2", "0", "X")),
            TextRelayData(inningScore = InningScoreDto(home = mapOf("1" to "0", "3" to "4"))))
        assertEquals(listOf("0", "2", "4", "X"), g.lotteInningScores)
    }

    @Test fun zeroBasedFeedSharesItsOriginAcrossBothRowsIncludingAwayFocus() {
        val g = mergeRelayUnsafe(home.copy(isHome = false), TextRelayData(inningScore = InningScoreDto(
            home = mapOf("0" to "1", "2" to "2"), away = mapOf("1" to "3"))))
        assertEquals(listOf("-", "3"), g.lotteInningScores)
        assertEquals(listOf("1", "-", "2"), g.opponentInningScores)
    }

    @Test fun extraneousMetadataDoesNotAddColumnsOrDisplaceExtraInnings() {
        val base = home.copy(opponentInningScores = listOf("2"))
        val g = mergeRelayUnsafe(base, TextRelayData(inningScore = InningScoreDto(
            home = mapOf("1" to "0", "12" to "2", "million" to "9", "2147483647" to "7", "-1" to "6"),
            away = mapOf("date" to "fixture"))))
        assertEquals(12, g.lotteInningScores.size)
        assertEquals("2", g.lotteInningScores[11])
        assertEquals("-", g.lotteInningScores[10])
        assertEquals(listOf("2"), g.opponentInningScores)
    }
}
