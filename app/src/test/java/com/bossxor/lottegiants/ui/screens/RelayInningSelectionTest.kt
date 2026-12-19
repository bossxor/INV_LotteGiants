package com.bossxor.lottegiants.ui.screens

import com.bossxor.lottegiants.domain.GameStatus
import com.bossxor.lottegiants.domain.LotteGameInfo
import com.bossxor.lottegiants.domain.RelayText
import org.junit.Assert.assertEquals
import org.junit.Test

class RelayInningSelectionTest {
    @Test
    fun `completed game opens last recorded half instead of an unplayed bottom`() {
        val game = game(GameStatus.ENDED, texts = listOf(play(100, 9, true), play(95, 8, false)))
        assertEquals("9회초", preferredRelayInning(game, buildRelayInningKeys(game)))
    }

    @Test
    fun `live game still follows current half even while play descriptions lag`() {
        val game = game(GameStatus.LIVE, inning = 9, isTop = false, texts = listOf(play(100, 9, true)))
        assertEquals("9회말", preferredRelayInning(game, buildRelayInningKeys(game)))
    }

    @Test
    fun `completed game opens the current relay half after a same length correction`() {
        val initial = game(GameStatus.ENDED, texts = listOf(play(100, 9, null)))
        val corrected = initial.copy(recentTexts = listOf(play(100, 9, false)))
        assertEquals("9회", preferredRelayInning(initial, buildRelayInningKeys(initial)))
        assertEquals("9회말", preferredRelayInning(corrected, buildRelayInningKeys(corrected)))
    }

    @Test
    fun `when there is no relay or current inning there is still a selectable chip`() {
        val game = game(GameStatus.ENDED)
        assertEquals("1회말", preferredRelayInning(game, buildRelayInningKeys(game)))
    }

    private fun play(seq: Int, inning: Int, isTop: Boolean?) =
        RelayText(seq, "플레이", 0, inning, isTopInning = isTop)

    private fun game(
        status: GameStatus,
        inning: Int = 0,
        isTop: Boolean = true,
        texts: List<RelayText> = emptyList(),
    ) = LotteGameInfo(
        gameId = "fixture", gameDate = "2026-06-01", startTime = "18:30",
        stadium = "사직", isHome = true, opponentCode = "LG", opponentName = "LG",
        status = status, inning = inning, isTopInning = isTop,
        lotteInningScores = if (texts.isEmpty()) emptyList() else List(9) { "0" },
        recentTexts = texts,
    )
}
