package com.bossxor.lottegiants.data

import com.bossxor.lottegiants.domain.*
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class DataCoverageFollowupTest {
    @Test fun unavailableWeatherIsNeitherDisplayedNorCachedAndRealZeroIsValid() = runBlocking {
        var calls = 0
        val source = WeatherSource { _, _ ->
            if (++calls == 1) OpenMeteoResponse()
            else OpenMeteoResponse(OpenMeteoCurrent(temperature_2m = 0.0, weather_code = 0))
        }
        assertTrue(runCatching { source.get("사직", "LT") }.isFailure)
        assertEquals(0.0, source.get("사직", "LT").temperatureC, 0.0)
        assertEquals(2, calls)
        assertTrue(runCatching { source.get("제주 오라", "LT") }.isFailure)
        assertEquals(2, calls)
    }

    @Test fun unsuccessfulStandingsNeverBecomesAValidEmptyTable() {
        assertTrue(runCatching { StandingsResponse(result = StandingsResult()).requireStandingRows() }.isFailure)
        assertTrue(runCatching { StandingsResponse(success = true).requireStandingRows() }.isFailure)
        assertEquals(emptyList<TeamStatDto>(), StandingsResponse(success = true, result = StandingsResult()).requireStandingRows())
    }

    @Test fun explicitHistoryChoosesItsSeasonAndUnknownGameCannotMixCurrentStats() {
        val today = LocalDate.of(2026, 8, 2)
        assertEquals(2025, playerStatSeason("20250502LTLG0", today))
        assertEquals(null, playerStatSeason("unknown-context", today))
        assertEquals(2026, playerStatSeason(null, today))
        assertEquals(2025, playerStatSeason(null, LocalDate.of(2026, 2, 1)))
    }

    @Test fun partialSeasonTrendRemainsVisibleAndUnavailableCountsStayUnknown() {
        assertFalse(LotteTeamCard().hasSeasonTrend())
        assertTrue(LotteTeamCard(weeklyBatting = listOf(WeeklyPoint("08/01", .275))).hasSeasonTrend())
        assertTrue(LotteTeamCard(weeklyPitching = listOf(WeeklyPoint("08/01", 2.5))).hasSeasonTrend())
        assertTrue(LotteTeamCard(weeklyPitchingRank = 3).hasSeasonTrend())
        val defaultDetail = PlayerDetail("sample", "합성")
        assertNull(defaultDetail.seasonHr)
        assertEquals(0, defaultDetail.copy(seasonHr = 0).seasonHr)
    }

    private fun row(inn: Int, text: String) = TextRelayDto(inn = inn, textOptions = listOf(TextOptionDto(text = text)))

    private fun response(inn: Int, rows: List<TextRelayDto>) = RelayResponse(success = true,
        result = RelayResult(TextRelayData(gameId = "sample", inn = inn, textRelays = rows)))

    @Test fun absentPastInningKeepsLiveDataAndCanBeRetriedOrCorrected() = runBlocking {
        var recovered = false
        val source = RelaySource { _, inning ->
            when (inning) {
                1 -> if (!recovered) throw IOException("partial outage") else response(1, listOf(row(1, "정정")))
                null -> response(2, listOf(row(2, "현재")))
                else -> error("unexpected inning")
            }
        }
        assertEquals(listOf(2), source.live("sample")!!.textRelays.map { it.inn })
        val incomplete = source.fullWithCoverage("sample")!!
        assertFalse(incomplete.complete)
        assertEquals(listOf(2), incomplete.data.textRelays.map { it.inn })
        recovered = true
        val retry = source.fullWithCoverage("sample")!!
        assertTrue(retry.complete)
        assertEquals(setOf(1), retry.verifiedInnings)
        assertEquals(listOf(1, 2), retry.data.textRelays.map { it.inn })
    }

    @Test fun cacheRevisitRefreshesOfficialCorrectionAndRegressedInningHidesFutureRows() = runBlocking {
        var current = 3
        var text = "이전"
        val source = RelaySource { _, inning ->
            if (inning == null) response(current, listOf(row(current, "중계")))
            else response(inning, listOf(row(inning, text)))
        }
        assertEquals("이전", source.full("sample")!!.textRelays.first().textOptions.single().text)
        text = "정정"
        assertEquals("정정", source.full("sample")!!.textRelays.first().textOptions.single().text)
        current = 2
        assertEquals(listOf(1, 2), source.live("sample")!!.textRelays.map { it.inn })
    }

    @Test fun currentEnvelopeWithPriorInningDoesNotDuplicateAndCancellationStillPropagates() = runBlocking {
        val source = RelaySource { _, inning -> response(2, listOf(row(1, "이전"))) }
        assertEquals(listOf(1), source.live("sample")!!.textRelays.map { it.inn })
        val cancelled = CancellationException("switched")
        val interrupted = RelaySource { _, inning -> if (inning == null) response(2, listOf(row(2, "현재"))) else throw cancelled }
        val failure = runCatching { interrupted.live("sample") }.exceptionOrNull()
        // Coroutine debug/stacktrace recovery may copy the exception instance;
        // its cancellation type and reason must cross the archive boundary.
        assertTrue(failure is CancellationException)
        assertEquals(cancelled.message, failure?.message)
    }
}
