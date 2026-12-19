package com.bossxor.lottegiants.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class ScheduleResponseTest {
    @Test fun responseFailureDoesNotBecomeARealEmptySchedule() {
        listOf(
            ScheduleResponse(code = 503),
            ScheduleResponse(code = 503, result = ScheduleResult()),
            ScheduleResponse(code = 200, success = true),
        ).forEach { response ->
            assertThrows(IOException::class.java) { response.requireScheduleGames() }
        }
    }

    @Test fun successfulEmptyAndScheduledGamesArePreserved() {
        val game = GameDto(gameId = "synthetic-kbo-id")
        assertEquals(emptyList<GameDto>(), ScheduleResponse(success = true, result = ScheduleResult()).requireScheduleGames())
        assertEquals(listOf(game), ScheduleResponse(success = true, result = ScheduleResult(listOf(game))).requireScheduleGames())
    }
}
