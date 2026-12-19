package com.bossxor.lottegiants.domain

internal data class RelayRecordHalf(val inning: Int, val isTop: Boolean?, val plays: List<RelayText>)

internal fun relayRecordHalves(plays: List<RelayText>): List<RelayRecordHalf> =
    plays.groupBy { it.inning to it.isTopInning }
        .map { (half, events) -> RelayRecordHalf(half.first, half.second, events) }
        .sortedWith(compareBy<RelayRecordHalf> { it.inning }.thenBy {
            when (it.isTop) {
                true -> 0
                false -> 1
                null -> 2
            }
        })

private val scoringWords = listOf("홈런", "득점", "홈인", "홈 인", "타점", "역전", "동점", "끝내기")
private val nonScoringWords = listOf("실패", "무산", "취소", "무효", "홈런성 파울", "홈런성 타구")

/** Use chronological score changes when available, with explicit scoring text for sparse history. */
internal fun scoringRelayPlays(plays: List<RelayText>): List<RelayText> {
    var lastHome: Int? = null
    var lastAway: Int? = null
    return plays.sortedBy { it.seqno }.filter { play ->
        val home = play.homeScore
        val away = play.awayScore
        val increased = (home != null && lastHome?.let { home > it } == true) ||
            (away != null && lastAway?.let { away > it } == true)
        if (home != null) lastHome = home
        if (away != null) lastAway = away
        increased || (scoringWords.any(play.text::contains) && nonScoringWords.none(play.text::contains))
    }
}

internal fun millisecondsToNextCountdownTick(now: Long): Long = 60_000L - Math.floorMod(now, 60_000L)

internal fun displayTeamWinProbability(focusProb: Double, displayFocus: Boolean): Double =
    if (displayFocus) focusProb else 1.0 - focusProb

internal fun scoreBoardInningValue(score: String?): String = score?.takeIf(String::isNotBlank) ?: "-"
