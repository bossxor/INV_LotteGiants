package com.bossxor.lottegiants.ui

import com.bossxor.lottegiants.domain.GameStatus
import com.bossxor.lottegiants.domain.LiveSnapshot
import com.bossxor.lottegiants.domain.LotteGameInfo
import com.bossxor.lottegiants.domain.MiniGame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameDetailRoutePolicyTest {
    private val todayWithBoth = LiveSnapshot(todayLotteGames = listOf(
        MiniGame("first", "롯데", "삼성", 0, 0, GameStatus.LIVE, "진행"),
        MiniGame("second", "롯데", "삼성", 0, 0, GameStatus.BEFORE, "예정"),
    ))

    @Test fun coldExplicitSecondGameKeepsOwningDetailWhenFirstSnapshotListsIt() {
        assertFalse(useHomeGameSelection("second", null, restoringDetail = false))
        assertFalse(useHomeGameSelection("second", todayWithBoth, restoringDetail = false))
        // A previously pending or restored detail route must not swap modes just because a list arrives.
        val firstIsPrimary = todayWithBoth.copy(lotteGame =
            LotteGameInfo("first", "2026-12-19", "14:00", "사직", true, "SS", "삼성"))
        assertFalse(useHomeGameSelection("second", firstIsPrimary, restoringDetail = false))
        assertTrue(useHomeGameSelection("first", firstIsPrimary, restoringDetail = false))
        assertFalse(useHomeGameSelection("first", firstIsPrimary, restoringDetail = true))
    }

    @Test fun savedDetailOnlyRestoresWhenNoInterveningNavigation() {
        assertEquals("second", restoredDetailGame("second", navigationUnchanged = true))
        assertNull(restoredDetailGame("second", navigationUnchanged = false))
        assertNull(restoredDetailGame(null, navigationUnchanged = true))
        assertNull(restoredDetailGame("  ", navigationUnchanged = true))
    }
}
