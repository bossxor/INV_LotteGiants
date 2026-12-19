package com.bossxor.lottegiants.data

import com.bossxor.lottegiants.domain.LiveSnapshot
import com.bossxor.lottegiants.domain.LotteGameInfo
import com.bossxor.lottegiants.domain.WinProbPoint

internal data class LiveRefresh(val game: LotteGameInfo, val winProbSeries: List<WinProbPoint>)

/** Fast polling gets current scores from KBO; missing supplemental data belongs to this game only. */
internal fun assembleLiveRefresh(previous: LiveSnapshot, official: LotteGameInfo, relay: TextRelayData?): LiveRefresh {
    val sameGame = previous.lotteGame?.takeIf { official.gameId.isNotBlank() && it.gameId == official.gameId }
    val seed = sameGame?.let { known ->
        official.copy(
            lotteLineup = official.lotteLineup.ifEmpty { known.lotteLineup },
            opponentLineup = official.opponentLineup.ifEmpty { known.opponentLineup },
            lotteBenchBatters = official.lotteBenchBatters.ifEmpty { known.lotteBenchBatters },
            opponentBenchBatters = official.opponentBenchBatters.ifEmpty { known.opponentBenchBatters },
            lottePitchers = official.lottePitchers.ifEmpty { known.lottePitchers },
            opponentPitchers = official.opponentPitchers.ifEmpty { known.opponentPitchers },
            lotteInningScores = official.lotteInningScores.ifEmpty { known.lotteInningScores },
            opponentInningScores = official.opponentInningScores.ifEmpty { known.opponentInningScores },
            // Official day-level rows don't contain H/E/BB. Explicit relay totals still take priority.
            lotteHits = known.lotteHits,
            opponentHits = known.opponentHits,
            lotteErrors = known.lotteErrors,
            opponentErrors = known.opponentErrors,
            lotteBb = known.lotteBb,
            opponentBb = known.opponentBb,
        )
    } ?: official
    val merged = relay?.let { mergeRelay(seed, it) } ?: seed
    val game = merged.copy(
        recentTexts = merged.recentTexts.ifEmpty { sameGame?.recentTexts.orEmpty() },
        pitchLocations = merged.pitchLocations.ifEmpty { sameGame?.pitchLocations.orEmpty() },
        currentPitcherPitchCount = currentPitcherCount(merged),
    )
    val series = relay?.let { buildWinProbFromRelay(it, game.isHome) }?.takeIf { it.isNotEmpty() }
        ?: if (sameGame != null) previous.winProbSeries else emptyList()
    return LiveRefresh(game, series)
}

internal fun currentPitcherCount(game: LotteGameInfo): Int {
    val pitches = if (game.isLotteBatting) game.opponentPitchers else game.lottePitchers
    if (game.currentPitcherCode.isNotBlank()) {
        (game.lottePitchers + game.opponentPitchers).firstOrNull { it.playerCode == game.currentPitcherCode }
            ?.let { return it.pitchCount }
    }
    if (game.currentPitcherName.isBlank()) return 0
    return pitches.singleOrNull { it.name == game.currentPitcherName }?.pitchCount ?: 0
}
