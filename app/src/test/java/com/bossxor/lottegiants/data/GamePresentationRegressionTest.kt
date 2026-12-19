package com.bossxor.lottegiants.data

import com.bossxor.lottegiants.domain.*
import org.junit.Assert.*
import org.junit.Test
import java.time.ZonedDateTime

class GamePresentationRegressionTest {
    private val game = LotteGameInfo(
        gameId = "fixture", gameDate = "2026-06-01", startTime = "18:30", stadium = "사직",
        isHome = true, opponentCode = "LG", opponentName = "LG", status = GameStatus.LIVE,
    )

    @Test fun unclassifiedFirstPitchDoesNotShiftLaterPitchTypes() {
        val plate = TextRelayDto(
            inn = 8,
            textOptions = listOf(
                TextOptionDto(seqno = 1, text = "1구 볼"),
                TextOptionDto(seqno = 2, text = "2구 스트라이크", stuff = "직구"),
                TextOptionDto(seqno = 3, text = "3구 헛스윙", stuff = "슬라이더"),
            ),
            ptsOptions = (1..3).map { PtsOptionDto(ballcount = it, crossPlateX = 0.2, crossPlateY = 2.0) },
        )
        val result = mergeRelayUnsafe(game, TextRelayData(inn = 8, homeOrAway = "1", textRelays = listOf(plate)))
        assertEquals(listOf("", "직구", "슬라이더"), result.pitchLocations.map { it.pitchType })
    }

    @Test fun scoringFilterUsesResultsNotFailedAttempts() {
        val all = listOf(
            RelayText(1, "땅볼 아웃", 0, 9, false, homeScore = 0, awayScore = 0),
            RelayText(2, "2루 주자 득점 실패", 0, 9, false, homeScore = 0, awayScore = 0),
            RelayText(3, "3루주자 홈인", 0, 9, false, homeScore = 1, awayScore = 0),
            RelayText(4, "폭투", 0, 9, false, homeScore = 2, awayScore = 0),
            RelayText(5, "홈런성 파울", 0, 9, false, homeScore = 2, awayScore = 0),
        )
        assertEquals(listOf(3, 4), scoringRelayPlays(all).map { it.seqno })
    }

    @Test fun mountedCountdownSchedulesAClockTickEvenWhenFixtureDoesNotChange() {
        val first = ZonedDateTime.parse("2026-06-01T18:00:59+09:00[Asia/Seoul]").toInstant().toEpochMilli()
        val tick = millisecondsToNextCountdownTick(first)
        assertEquals(1000L, tick)
        assertEquals("30분 후", gameCountdownLabel(game.gameDate, game.startTime, first - 59_000))
        assertEquals("29분 후", gameCountdownLabel(game.gameDate, game.startTime, first + tick))
    }

    @Test fun explicitTwoOutsOnTheFirstVisiblePitchAreNotLabeledZero() {
        val foul = RelayText(10, "5구 파울", 0, 9, false, out = 2)
        val single = RelayText(11, "안타", 0, 9, false, out = 2)
        assertEquals(listOf(2), groupRelayByOut(listOf(foul, single)).map { it.outCount })
    }

    @Test fun probabilityHistoryUsesTheTeamInItsHeading() {
        val home = listOf(0.40, 0.30)
        val awayDisplay = home.map { displayTeamWinProbability(it, false) }
        assertEquals(0.60, awayDisplay[0], 0.0001)
        assertEquals(0.70, awayDisplay[1], 0.0001)
    }

    @Test fun blankInningScoresUseTheSameDisplayAsMissingCells() {
        assertEquals("-", scoreBoardInningValue(""))
        assertEquals("-", scoreBoardInningValue(null))
        assertEquals("0", scoreBoardInningValue("0"))
    }

    @Test fun fullInningRecordsShowTopBeforeBottomDespiteOutCountsResetting() {
        val plays = listOf(
            RelayText(10, "땅볼 아웃", 0, 9, true, out = 1),
            RelayText(11, "삼진", 0, 9, true, out = 2),
            RelayText(12, "안타", 0, 9, true, out = 2),
            RelayText(13, "플라이 아웃", 0, 9, true, out = 3),
            RelayText(14, "안타", 0, 9, false, out = 0),
        )
        val halves = relayRecordHalves(plays)
        val ordered = halves.flatMap { half -> groupRelayByOut(half.plays).flatMap { it.batters }.flatMap { it.items } }
        assertEquals(listOf(true, false), halves.map { it.isTop })
        assertEquals(listOf(10, 11, 12, 13, 14), ordered.map { it.seqno })
    }
}
