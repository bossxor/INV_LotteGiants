package com.bossxor.lottegiants.ui

import com.bossxor.lottegiants.data.ScheduleCoverage
import com.bossxor.lottegiants.domain.GameStatus
import com.bossxor.lottegiants.domain.MiniGame
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.YearMonth

class CalendarCoverageTest {
    private val july = YearMonth.of(2026, 7)
    private val august = july.plusMonths(1)

    private fun game(month: YearMonth) = MiniGame(
        gameId = month.toString(), gameDate = month.atDay(1).toString(), startTime = "",
        awayTeamCode = "LT", homeTeamCode = "SS", awayName = "롯데", homeName = "삼성",
        awayScore = 0, homeScore = 0, status = GameStatus.BEFORE, statusText = "",
    )

    @Test fun otherMonthsCannotShowErroneouslyLabeledOldRowsAndPartialDatesStayVisible() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val controller = CalendarController(this, { _, _ -> emptyList() }, { month ->
            if (month == august) {
                gate.complete(Unit)
                release.await()
                ScheduleCoverage(listOf(game(august)), setOf(august.atDay(2)))
            } else ScheduleCoverage(listOf(game(july)), emptySet())
        }) { "LT" }
        controller.loadMonth(july).join()
        assertEquals(listOf(game(july)), controller.monthSchedule.value.games)
        // Some callers update the selected month before launching its request.
        controller.month.value = august
        val job = controller.loadMonth(august)
        gate.await()
        try {
            assertEquals(august, controller.monthSchedule.value.month)
            assertEquals(GameLoadPhase.LOADING, controller.monthSchedule.value.phase)
            assertTrue(controller.monthSchedule.value.games.isEmpty())
        } finally { release.complete(Unit) }
        job.join()
        assertEquals(1, controller.monthSchedule.value.unverifiedDays)
        assertEquals(listOf(game(august)), controller.monthSchedule.value.games)
    }

    @Test fun failedRefreshRetainsOnlySameMonthsLastKnownGames() = runBlocking {
        var fail = false
        val controller = CalendarController(this, { _, _ -> emptyList() }, {
            if (fail) throw IOException("fake offline") else ScheduleCoverage(listOf(game(july)), emptySet())
        }) { "LT" }
        controller.loadMonth(july).join()
        fail = true
        controller.loadMonth(july).join()
        assertEquals(GameLoadPhase.FAILED, controller.monthSchedule.value.phase)
        assertEquals(listOf(game(july)), controller.monthSchedule.value.games)
        controller.loadMonth(august).join()
        assertEquals(GameLoadPhase.FAILED, controller.monthSchedule.value.phase)
        assertTrue(controller.monthSchedule.value.games.isEmpty())
    }
}
