package com.bossxor.lottegiants.data

import com.bossxor.lottegiants.domain.kboToday
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/** KBO 장애 때 같은 날짜를 폴링마다 다시 조회하지 않는다. */
class ScheduleSourceTest {
    private class FakeApi(var fail: Boolean) : KboOfficialApi {
        var calls = 0
        var games = emptyList<KboOfficialGame>()
        override suspend fun getGameList(leId: Int, srId: String, date: String): KboGameListResponse {
            calls++
            if (fail) throw java.io.IOException("down")
            return KboGameListResponse(code = "100", game = games)
        }
        override suspend fun getTeamRank(leId: Int, srId: Int) = throw NotImplementedError()
        override suspend fun getScoreBoardScroll(leId: Int, srId: Int, seasonId: Int, gameId: String) = throw NotImplementedError()
        override suspend fun getBoxScoreScroll(leId: Int, srId: Int, seasonId: Int, gameId: String) = throw NotImplementedError()
    }

    @Test fun failureIsNotRetriedWithinBackoff() = runBlocking {
        var now = 0L
        val api = FakeApi(fail = true)
        val src = ScheduleSource(api) { now }
        val d = kboToday().plusDays(20)
        assertEquals(emptyList<KboOfficialGame>(), src.day(d))
        src.day(d); src.day(d)
        assertEquals(1, api.calls)
        now = 61_000L
        api.fail = false
        src.day(d)
        assertEquals(2, api.calls)
    }

    @Test fun failureKeepsLastGoodDataEvenWhenExpired() = runBlocking {
        var now = 0L
        val api = FakeApi(fail = false)
        val d = kboToday().plusDays(20)
        api.games = listOf(KboOfficialGame(gameId = "G1", gameDate = d.format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE)))
        val src = ScheduleSource(api) { now }
        assertEquals(1, src.day(d).size)
        now = 700_000L // TTL(10분) 지남
        api.fail = true
        assertEquals(1, src.day(d).size)
        assertEquals(1, src.day(d).size) // 백오프 중에도 직전 정상 데이터
    }

    @Test fun backoffBoundaryAndSuccessClearsIt() = runBlocking {
        var now = 0L
        val api = FakeApi(fail = true)
        val src = ScheduleSource(api) { now }
        val d = kboToday().plusDays(20) // 날짜 정리 범위(±400일) 안이라 상대 날짜가 오히려 안정적
        src.day(d)
        now = 59_999L; src.day(d)
        assertEquals(1, api.calls)
        now = 60_000L; api.fail = false; src.day(d)
        assertEquals(2, api.calls)
        now = 60_001L; src.day(d) // 성공 캐시 히트, 호출 없음
        assertEquals(2, api.calls)
    }

    @Test fun freshIgnoresBackoff() = runBlocking {
        val api = FakeApi(fail = true)
        val src = ScheduleSource(api) { 0L }
        val d = kboToday().plusDays(20)
        src.day(d)
        api.fail = false
        src.day(d, fresh = true)
        assertEquals(2, api.calls)
    }
    @Test fun manualRefreshReplacesCachedScoreForTheSelectedDay() = runBlocking {
        val api = FakeApi(fail = false)
        val src = ScheduleSource(api) { 1L }
        val day = kboToday()
        val date = day.format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE)
        api.games = listOf(KboOfficialGame(gameId = "old", gameDate = date))
        assertEquals("old", src.day(day).single().gameId)
        api.games = listOf(KboOfficialGame(gameId = "new", gameDate = date))
        assertEquals("old", src.day(day).single().gameId)
        assertEquals("new", src.day(day, fresh = true).single().gameId)
        assertEquals("new", src.day(day).single().gameId)
        assertEquals(2, api.calls)
    }
    @Test fun rangeCoverageDistinguishesConfirmedEmptyFromStaleBackoff() = runBlocking {
        var now = 0L
        val api = FakeApi(fail = false)
        val src = ScheduleSource(api) { now }
        val d = kboToday().plusDays(20)
        val date = KboOfficialApi.dateParam(d)
        api.games = listOf(KboOfficialGame(gameId = "old", gameDate = date))
        assertEquals(true, src.rangeWithCoverage(d, d).single().verified)
        now = 700_000L
        api.fail = true
        repeat(2) {
            val stale = src.rangeWithCoverage(d, d).single()
            assertEquals(false, stale.verified)
            assertEquals("old", stale.games.single().gameId)
        }
        assertEquals(2, api.calls)
        now += 60_001L
        api.fail = false
        api.games = emptyList()
        val verifiedEmpty = src.rangeWithCoverage(d, d).single()
        assertEquals(true, verifiedEmpty.verified)
        assertEquals(emptyList<KboOfficialGame>(), verifiedEmpty.games)
    }
}
