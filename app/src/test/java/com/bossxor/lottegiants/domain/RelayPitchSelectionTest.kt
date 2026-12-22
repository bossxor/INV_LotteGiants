package com.bossxor.lottegiants.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RelayPitchSelectionTest {
    private val livePitch = PitchLocation(x = 0.3f, speed = 145)
    private val historyPitch = PitchLocation(x = -0.4f, speed = 131)
    private fun game(id: String, pitches: List<PitchLocation> = emptyList()) = LotteGameInfo(
        gameId = id, gameDate = "20270411", startTime = "18:30", stadium = "테스트 구장",
        isHome = true, opponentCode = "LG", opponentName = "테스트 팀", pitchLocations = pitches,
    )
    @Test fun anotherGameWithoutPitchesDoesNotShowTheLiveChart() {
        val snapshot = LiveSnapshot(lotteGame = game("20270411LIVE"), pitchLocations = listOf(livePitch))
        assertTrue(relayPitchLocations(game("20270410PAST"), snapshot).isEmpty())
        assertTrue(relayPitchLocations(game(""), snapshot).isEmpty())
    }
    @Test fun matchingGameCanUseSnapshotButMissingOwnerCannot() {
        val current = game("20270411LIVE")
        assertEquals(listOf(livePitch), relayPitchLocations(current, LiveSnapshot(lotteGame = current, pitchLocations = listOf(livePitch))))
        assertTrue(relayPitchLocations(current, LiveSnapshot(pitchLocations = listOf(livePitch))).isEmpty())
        assertTrue(relayPitchLocations(current, null).isEmpty())
    }
    @Test fun selectedGameDetailsTakePriority() {
        val current = game("20270411LIVE")
        val snapshot = LiveSnapshot(lotteGame = current, pitchLocations = listOf(livePitch))
        assertEquals(listOf(historyPitch), relayPitchLocations(game("20270410PAST", listOf(historyPitch)), snapshot))
        assertEquals(listOf(historyPitch), relayPitchLocations(current.copy(pitchLocations = listOf(historyPitch)), snapshot))
    }
}
