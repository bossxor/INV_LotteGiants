package com.bossxor.lottegiants.data

import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleCoverageTest {
    private val first = LocalDate.of(2026, 8, 1)
    private fun day(offset: Long, title: String?, verified: Boolean = true) =
        DaySchedule(first.plusDays(offset), listOfNotNull(title), verified)

    @Test fun healthyOfficialRowsAndEmptyDaysAreProtected() = runBlocking {
        val calls = mutableListOf<Pair<LocalDate, LocalDate>>()
        val official = listOf(day(0, "official"), day(1, null, false), day(2, "stale", false),
            day(3, null), day(4, "stale", false))
        val result = reconcileSchedule(official) { from, to ->
            calls += from to to
            if (from == first.plusDays(4)) throw IOException("offline")
            mapOf(first to listOf("wrong source"), from to listOf("recovered"), first.plusDays(3) to listOf("phantom"))
        }
        assertEquals(listOf(first.plusDays(1) to first.plusDays(2), first.plusDays(4) to first.plusDays(4)), calls)
        assertEquals(listOf("official", "recovered", null, null, "stale"), result.map { it.games.singleOrNull() })
        assertTrue(result[2].verified)
        assertFalse(result[4].verified)
    }

    @Test fun cancellationIsNotTreatedAsAnUnavailableBackup() = runBlocking {
        val canceled = CancellationException("switched month")
        val thrown = runCatching { reconcileSchedule(listOf(day(0, null, false))) { _, _ -> throw canceled } }
        assertSame(canceled, thrown.exceptionOrNull())
    }
}
