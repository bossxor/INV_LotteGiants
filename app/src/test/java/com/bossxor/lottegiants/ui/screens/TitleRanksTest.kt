package com.bossxor.lottegiants.ui.screens

import com.bossxor.lottegiants.domain.LeaderPlayer
import org.junit.Assert.assertEquals
import org.junit.Test

class TitleRanksTest {
    private fun visibleTitleRanks(pool: List<LeaderPlayer>, category: TitleCategory, query: String, team: String?) =
        filterTitleRanks(buildTitleRanks(pool, category), query, team)

    private val hits = BATTER_TITLES.single { it.key == "hits" }
    private val players = (1..27).map { i ->
        LeaderPlayer(name = "선수-$i", team = if (i <= 20) "LG" else "롯데", hits = 50 - i)
    }

    @Test fun searchPreservesLeagueRankBelowFirstPage() {
        val result = visibleTitleRanks(players, hits, "  선수-23  ", null)
        assertEquals(listOf(23), result.map { it.rank })
    }

    @Test fun teamFilterListsPlayersEvenOutsideUnfilteredPage() {
        assertEquals((21..27).toList(), visibleTitleRanks(players, hits, "", "LT").map { it.rank })
        assertEquals((1..20).toList(), visibleTitleRanks(players, hits, "", null).map { it.rank })
    }

    @Test fun crossTeamTiesKeepTheirCompetitionRankWhenSearching() {
        val pool = listOf(LeaderPlayer(name="선두", team="LG", hits=99), LeaderPlayer(name="공동1", team="LG", hits=80),
            LeaderPlayer(name="공동2", team="롯데", hits=80), LeaderPlayer(name="다음", team="롯데", hits=55))
        assertEquals(listOf(2), visibleTitleRanks(pool, hits, "공동", "LT").map { it.rank })
        assertEquals(listOf(2, 4), visibleTitleRanks(pool, hits, "", "LT").map { it.rank })
    }

    @Test fun malformedRatesCannotOutrankRealStatsAndZeroRemainsValid() {
        val era = PITCHER_TITLES.single { it.key == "era" }
        val pool = listOf("NaN","Infinity","-Infinity","-","0.00","2.55").map {
            LeaderPlayer(name=it, team="롯데", era=it, qualified=true)
        } + LeaderPlayer(name="미달", team="LG", era="0.00", qualified=false)
        assertEquals(listOf("0.00", "2.55"), visibleTitleRanks(pool, era, "", null).map { it.valueLabel })
    }
}
