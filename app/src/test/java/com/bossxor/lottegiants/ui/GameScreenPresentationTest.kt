package com.bossxor.lottegiants.ui

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class GameScreenPresentationTest {
    private val day = LocalDate.of(2027, 4, 11)

    @Test fun completedEmptyDayDoesNotResurrectAnOldMonthEntry() {
        val result = daySchedulePresentation(day, DayScheduleStatus(day, GameLoadPhase.READY), emptyList(), listOf("old schedule"))
        assertEquals(GameLoadPhase.READY, result.phase)
        assertTrue(result.games.isEmpty())
    }

    @Test fun otherDayRowsNeverLeakWhileNewDayIsLoading() {
        val result = daySchedulePresentation(day, DayScheduleStatus(day.minusDays(1), GameLoadPhase.READY), listOf("yesterday"))
        assertEquals(GameLoadPhase.LOADING, result.phase)
        assertTrue(result.games.isEmpty())
    }

    @Test fun currentFailureKeepsUsefulCalendarOrPreviouslyLoadedData() {
        val failed = DayScheduleStatus(day, GameLoadPhase.FAILED)
        assertEquals(DaySchedulePresentation(GameLoadPhase.FAILED, listOf("month copy")),
            daySchedulePresentation(day, failed, emptyList(), listOf("month copy")))
        assertEquals(DaySchedulePresentation(GameLoadPhase.FAILED, listOf("last day response")),
            daySchedulePresentation(day, failed, listOf("last day response"), listOf("month copy")))
    }

    @Test fun completedDayCanCorrectTheScoreDownward() {
        val corrected = daySchedulePresentation(day, DayScheduleStatus(day, GameLoadPhase.READY), listOf(3), listOf(4))
        assertEquals(listOf(3), corrected.games)
    }

    @Test fun seasonRetryOnlyOwnsTeamListMode() {
        assertTrue(isSeasonResults(false, "LG"))
        assertFalse(isSeasonResults(true, "LG"))
        assertFalse(isSeasonResults(false, ""))
    }

    @Test fun standingsRefreshKeepsComparisonTeamUntilItGoesMissing() {
        assertEquals("LG", resolveStandingsBase(listOf("KT", "LT", "LG"), "lg", "LT"))
        assertEquals("LT", resolveStandingsBase(listOf("KT", "LT"), "LG", "LT"))
        assertEquals("KT", resolveStandingsBase(listOf("KT"), "", "LT"))
        assertNull(resolveStandingsBase(emptyList(), "", "LT"))
    }

    @Test fun unrelatedGameOrLoadingDoesNotConsumeRequestedDetailTab() {
        assertFalse(pendingDetailFocusMatches("relay", "A", "B", null, true))
        assertFalse(pendingDetailFocusMatches("relay", "A", "A", null, false))
        assertFalse(pendingDetailFocusMatches(null, "A", "A", null, true))
        assertTrue(pendingDetailFocusMatches("relay", "A", "A", null, true))
        assertTrue(pendingDetailFocusMatches("lineup", null, "A", null, true))
    }

    @Test fun officialKboIdCanMatchTheSameRelayGameNotItsDoubleHeaderNeighbor() {
        assertTrue(pendingDetailFocusMatches("relay", "20270411LTLG0", "20270411LTLG02027", "2027-04-11", true))
        assertFalse(pendingDetailFocusMatches("relay", "20270411LTLG1", "20270411LTLG02027", "2027-04-11", true))
        assertTrue(pendingDetailFocusMatches("relay", "20270411LTLG0", "77770411LTLG02027", "2027-04-11", true))
    }
}
