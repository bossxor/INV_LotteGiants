package com.bossxor.lottegiants.data

import com.bossxor.lottegiants.domain.*
import org.junit.Assert.*
import org.junit.Test

class RelayDelayTimelineTest {
    private val base = GameDto(gameId = "fixture", homeTeamCode = "LT", statusCode = "STARTED",
        statusInfo = "5회말").toLotteBase()
    private fun line(seq: Int, text: String) = RelayText(seq, text, 0, 5)
    private val stopped = line(10, "우천으로 경기가 중단되었습니다")
    private val estimate = line(11, "19:50 재개 예정")

    @Test fun explicitRestartSupersedesEarlierDelayAndClockEvenForUnsortedFeed() {
        val resumed = line(12, "우천으로 중단되었던 경기가 재개되었습니다")
        for (rows in listOf(listOf(stopped, resumed, estimate), listOf(estimate, resumed, stopped))) {
            val g = base.copy(recentTexts = rows).fillSuspendFromRelay()
            assertFalse(g.isSuspended)
            assertEquals("", g.resumeTime)
            assertEquals("5회말", g.inningLabel)
        }
    }

    @Test fun recordedPitchSupersedesOldDelayWithoutExplicitRestartAnnouncement() {
        val g = base.copy(recentTexts = listOf(stopped, estimate, line(15, "1구 스트라이크"))).fillSuspendFromRelay()
        assertFalse(g.isSuspended)
    }

    @Test fun secondDelayDoesNotBorrowPreviousExpectedResumeTime() {
        val g = base.copy(recentTexts = listOf(stopped, estimate, line(12, "경기가 재개되었습니다"),
            line(24, "정전으로 경기 중단"))).fillSuspendFromRelay()
        assertTrue(g.isSuspended)
        assertEquals("", g.resumeTime)
        assertFalse(g.suspendLabel.startsWith("우천"))
    }

    @Test fun futureEstimateDoesNotResumePlayAndCurrentSourceFlagOutranksOldPitch() {
        val paused = base.copy(recentTexts = listOf(estimate, line(3, "1구 볼"), stopped)).fillSuspendFromRelay()
        assertTrue(paused.isSuspended)
        assertEquals("19:50", paused.resumeTime)
        val current = base.copy(isSuspended = true, statusText = "우천중단",
            recentTexts = listOf(line(3, "1구 볼"))).fillSuspendFromRelay()
        assertTrue(current.isSuspended)
    }
}
