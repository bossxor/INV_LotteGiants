package com.bossxor.lottegiants.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class GameBattingLineTest {
    private val roster = LineupSlot(batOrder = 0, name = "가상선수", position = "외야수")

    @Test fun noGameDoesNotDisplayAnInventedTodayLine() {
        assertEquals("", gameBattingLine(roster, null))
        assertEquals("", gameBattingLine(roster, " "))
        assertEquals("", gameBattingLine(null, "game"))
    }

    @Test fun realGameKeepsActualStatsIncludingRecordedZero() {
        val lineup = roster.copy(batOrder = 1)
        assertEquals("0/0", gameBattingLine(lineup, "game"))
        assertEquals("1/3", gameBattingLine(lineup.copy(todayHits = 1, todayAtBats = 3), "game"))
    }
}
