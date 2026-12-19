package com.bossxor.lottegiants.ui.screens
import com.bossxor.lottegiants.domain.LeaderPlayer
import com.bossxor.lottegiants.domain.TitleRankEntry
import com.bossxor.lottegiants.domain.matchesTeam
import java.util.Locale
import kotlin.math.abs
internal data class TitleCategory(
    val key: String,
    val title: String,
    val requireQualified: Boolean,
    val ascending: Boolean,
    val valueOf: (LeaderPlayer) -> Double?,
    val format: (Double) -> String,
)

internal val BATTER_TITLES = listOf(
    TitleCategory("avg", "타율", true, false, { it.avg.toDoubleOrNull() }) { formatRate(it) },
    TitleCategory("hr", "홈런", false, false, { it.hr.toDouble() }) { "${it.toInt()}" },
    TitleCategory("rbi", "타점", false, false, { it.rbi.toDouble() }) { "${it.toInt()}" },
    TitleCategory("hits", "안타", false, false, { it.hits.toDouble() }) { "${it.toInt()}" },
    TitleCategory("sb", "도루", false, false, { it.sb.toDouble() }) { "${it.toInt()}" },
    TitleCategory("ops", "OPS", true, false, { it.ops.toDoubleOrNull() }) { formatOps(it) },
    TitleCategory("obp", "출루율", true, false, { it.obp.toDoubleOrNull() }) { formatRate(it) },
    TitleCategory("slg", "장타율", true, false, { it.slg.toDoubleOrNull() }) { formatRate(it) },
)

internal val PITCHER_TITLES = listOf(
    TitleCategory("era", "평균자책", true, true, { it.era.toDoubleOrNull() }) { formatEra(it) },
    TitleCategory("wins", "승리", false, false, { it.wins.toDouble() }) { "${it.toInt()}" },
    TitleCategory("so", "탈삼진", false, false, { it.so.toDouble() }) { "${it.toInt()}" },
    TitleCategory("saves", "세이브", false, false, { it.saves.toDouble() }) { "${it.toInt()}" },
    TitleCategory("holds", "홀드", false, false, { it.holds.toDouble() }) { "${it.toInt()}" },
    TitleCategory("whip", "WHIP", true, true, { it.whip.toDoubleOrNull() }) { formatEra(it) },
)

internal fun buildTitleRanks(pool: List<LeaderPlayer>, cat: TitleCategory): List<TitleRankEntry> {
    val filtered = pool
        .asSequence()
        .filter { !cat.requireQualified || it.qualified }
        .mapNotNull { p ->
            val v = cat.valueOf(p)?.takeIf { it.isFinite() } ?: return@mapNotNull null
            p to v
        }
        .toList()
        .let { list ->
            if (cat.ascending) list.sortedBy { it.second } else list.sortedByDescending { it.second }
        }

    if (filtered.isEmpty()) return emptyList()

    val out = ArrayList<TitleRankEntry>(filtered.size)
    var prev: Double? = null
    var rank = 0
    filtered.forEachIndexed { index, (player, value) ->
        val same = prev != null && abs(prev!! - value) < 1e-9
        if (!same) rank = index + 1
        prev = value
        out += TitleRankEntry(rank = rank, player = player, valueLabel = cat.format(value))
    }
    return out
}

private fun formatRate(v: Double): String =
    String.format(Locale.US, "%.3f", v)

private fun formatOps(v: Double): String =
    String.format(Locale.US, "%.3f", v)

private fun formatEra(v: Double): String =
    String.format(Locale.US, "%.2f", v)

/** Search and team selection change visibility, never a player's league rank. */
internal fun filterTitleRanks(
    ranked: List<TitleRankEntry>, query: String, team: String?,
): List<TitleRankEntry> {
    val term = query.trim()
    return ranked.asSequence()
        .filter { term.isEmpty() || it.player.name.contains(term, ignoreCase = true) }
        .filter { team == null || it.player.matchesTeam(team) }
        .take(20)
        .toList()
}
