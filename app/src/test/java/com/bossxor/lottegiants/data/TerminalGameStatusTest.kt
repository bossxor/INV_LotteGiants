package com.bossxor.lottegiants.data

import com.bossxor.lottegiants.domain.*
import org.junit.Assert.*
import org.junit.Test

class TerminalGameStatusTest {
    private val oldDelay = "우천중단 · 19:50 재개 예정"
    private val naver = GameDto(gameId = "fixture", homeTeamCode = "LT", awayTeamCode = "SS")
    private val kbo = KboOfficialGame(gameId = "fixture", homeId = "LT", awayId = "SS")

    @Test fun finalNaverResultOverridesEarlierDelayForScoreboardAndDetail() {
        val dto = naver.copy(statusCode = "RESULT", statusInfo = oldDelay, suspended = true,
            homeTeamScore = 4, awayTeamScore = 1)
        val mini = dto.toMiniGame()
        val detail = dto.toLotteBase().withSuspendFilled(oldDelay)
        assertEquals(GameStatus.ENDED, mini.status)
        assertFalse(mini.isSuspended)
        assertEquals("종료", mini.statusText)
        assertEquals("", mini.resumeTime)
        assertEquals(GameStatus.ENDED, detail.status)
        assertEquals("종료", detail.inningLabel)
        assertFalse(detail.isSuspended)
        assertEquals(4 to 1, detail.lotteScore to detail.opponentScore)
    }

    @Test fun naverExplicitCancelOverridesStaleSecondaryDelayAndRelay() {
        val dto = naver.copy(cancel = true, statusInfo = "우천취소", specialMatchInfo = oldDelay)
        val mini = dto.toMiniGame()
        val detail = dto.toLotteBase().withSuspendFilled(oldDelay)
        assertEquals(GameStatus.CANCELED, mini.status)
        assertEquals("취소(우천)", mini.statusText)
        assertFalse(mini.isSuspended)
        assertEquals("", mini.resumeTime)
        assertEquals(GameStatus.CANCELED, detail.status)
        assertTrue(detail.isCanceledGame())
        assertEquals("", detail.resumeTime)
    }

    @Test fun kboTerminalCodesBeatStaleDelayInTheMatchDescription() {
        listOf(3 to GameStatus.ENDED, 4 to GameStatus.CANCELED).forEach { (code, expected) ->
            val dto = kbo.copy(gameState = code, gameScNm = oldDelay,
                cancelScNm = if (code == 4) "우천취소" else "", homeScore = 4, awayScore = 1)
            val mini = dto.toMiniGame()
            val detail = dto.toLotteBase().withSuspendFilled(oldDelay)
            assertEquals(expected, mini.status)
            assertFalse(mini.isSuspended)
            assertEquals("", mini.resumeTime)
            assertEquals(expected, detail.status)
            assertFalse(detail.isSuspended)
            assertEquals("", detail.resumeTime)
        }
    }

    @Test fun oldRelayAloneCannotReopenAnEndedOrCancelledScoreboard() {
        val base = naver.copy(statusCode = "RESULT").toLotteBase()
        for (status in listOf(GameStatus.ENDED, GameStatus.CANCELED)) {
            val g = base.copy(status = status, statusText = if (status == GameStatus.ENDED) "종료" else "취소(우천)")
            val after = g.withSuspendFilled(oldDelay)
            assertEquals(g, after)
        }
    }

    @Test fun activeSuspensionAndOrdinaryScheduledAndLiveGamesRemainDistinct() {
        for (dto in listOf(naver.copy(statusCode = "STARTED", suspended = true),
            naver.copy(statusCode = "STARTED", statusInfo = oldDelay))) {
            assertEquals(GameStatus.LIVE, dto.status())
            assertTrue(dto.toMiniGame().isSuspended)
        }
        assertEquals(GameStatus.BEFORE, naver.copy(statusCode = "BEFORE").status())
        assertFalse(naver.copy(statusCode = "STARTED").toMiniGame().isSuspended)
        assertTrue(kbo.copy(gameState = 2, cancelScNm = "우천중단").toMiniGame().isSuspended)
    }
}
