package com.bossxor.lottegiants.widget

import com.bossxor.lottegiants.domain.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class WidgetGameSelectionTest {
    private val today = LocalDate.of(2026, 9, 3)
    private val noon = millis(today, "12:00")
    private fun millis(day: LocalDate, time: String) =
        day.atTime(LocalTime.parse(time)).atZone(KBO_ZONE).toInstant().toEpochMilli()
    private fun game(day: LocalDate, status: GameStatus, id: String = "fixture") =
        LotteGameInfo(id, day.toString(), "18:30", "사직", true, "SS", "상대", status = status)

    @Test fun yesterdaysCachedScheduleIsNotAnUpcomingGameAfterKboRollover() {
        val stale = LiveSnapshot(nextLotteGame = game(today.minusDays(1), GameStatus.BEFORE))
        assertNull(pickWidgetGame(stale, now = millis(today, "05:00")))
        assertSame(stale.nextLotteGame, pickWidgetGame(stale, now = millis(today, "04:59")))
    }

    @Test fun malformedAndEmptyUpcomingDatesAreNotSchedules() {
        val base = game(today, GameStatus.BEFORE)
        for (date in listOf("", "not a date", "2026-02-31")) {
            assertNull(date, pickWidgetGame(LiveSnapshot(nextLotteGame = base.copy(gameDate = date)), now = noon))
        }
    }

    @Test fun nextGameUsesActualStatusRatherThanPregamePresentation() {
        for (status in listOf(GameStatus.LIVE, GameStatus.CANCELED, GameStatus.ENDED)) {
            val updated = game(today, status)
            assertSame(status.name, updated, pickWidgetGame(LiveSnapshot(nextLotteGame = updated), now = noon))
        }
    }

    @Test fun liveGameTwoDaysOldCannotMaskAFutureGame() {
        val stale = game(today.minusDays(2), GameStatus.LIVE, "stale")
        val next = game(today.plusDays(1), GameStatus.BEFORE, "next")
        assertSame(next, pickWidgetGame(LiveSnapshot(lotteGame = stale, nextLotteGame = next), now = noon))
    }

    @Test fun overnightLiveOnlyContinuesAcrossRolloverIfRefreshedThatKboDay() {
        val live = game(today.minusDays(1), GameStatus.LIVE)
        val old = LiveSnapshot(lotteGame = live, updatedAtMillis = millis(today, "04:58"))
        assertSame(live, pickWidgetGame(old, now = millis(today, "04:59")))
        assertNull(pickWidgetGame(old, now = millis(today, "05:00")))
        assertSame(live, pickWidgetGame(old.copy(updatedAtMillis = millis(today, "05:01")), now = millis(today, "05:02")))
    }

    @Test fun expiredHoldInNextSlotCannotBecomeUpcomingAgain() {
        val ended = game(today, GameStatus.ENDED)
        val snap = LiveSnapshot(nextLotteGame = ended)
        assertSame(ended, pickWidgetGame(snap, ended.gameId, noon - 14_399_999, noon))
        assertNull(pickWidgetGame(snap, ended.gameId, noon - 14_400_000, noon))
    }

    @Test fun compactIsoScheduleAndFutureCancelRemainVisibleWithAccurateStatus() {
        val next = game(today.plusDays(1), GameStatus.BEFORE).copy(gameDate = "20260904")
        assertSame(next, pickWidgetGame(LiveSnapshot(nextLotteGame = next), now = noon))
        val cancelled = next.copy(status = GameStatus.CANCELED)
        assertSame(cancelled, pickWidgetGame(LiveSnapshot(nextLotteGame = cancelled), now = noon))
    }

    @Test fun laterDoubleheaderAndFinishedResultRetainExistingPriority() {
        val first = game(today, GameStatus.ENDED, "first")
        val second = game(today, GameStatus.BEFORE, "second")
        val snap = LiveSnapshot(lotteGame = first, nextLotteGame = second)
        val liveSecond = second.copy(status = GameStatus.LIVE)
        assertSame(liveSecond, pickWidgetGame(snap.copy(nextLotteGame = liveSecond), "first", noon - 1_000, noon))
        assertSame(first, pickWidgetGame(snap, "first", noon - 1_000, noon))
        assertSame(second, pickWidgetGame(snap, "first", noon - 14_400_000, noon))
    }
    @Test fun expiredSecondGameDoesNotResurrectFirstGame() {
        val first = game(today, GameStatus.ENDED, "first").copy(doubleHeaderNo = 1)
        val second = game(today, GameStatus.ENDED, "second").copy(doubleHeaderNo = 2)
        val snap = LiveSnapshot(lotteGame = second, lastLotteGame = first, recentLotteGames = listOf(first, second))
        assertNull(pickWidgetGame(snap, "second", noon - 14_400_000, noon))
        assertSame(second, pickWidgetGame(snap, "first", noon - 14_400_000, noon))
    }

    @Test fun batterPhotoUsesExplicitCodeThenUnambiguousBattingSide() {
        val focus = LineupSlot(1, "동명이인", "외야수", playerCode = "111")
        val opp = focus.copy(playerCode = "222")
        val g = game(today, GameStatus.LIVE).copy(
            lotteLineup = listOf(focus), opponentLineup = listOf(opp),
            currentBatterName = focus.name, currentBatterCode = "333", isLotteBatting = false,
        )
        assertEquals("333", widgetBatterCode(g))
        assertEquals("222", widgetBatterCode(g.copy(currentBatterCode = "")))
        assertEquals("", widgetBatterCode(g.copy(currentBatterCode = "",
            opponentBenchBatters = listOf(opp.copy(playerCode = "444")))))
    }
}
