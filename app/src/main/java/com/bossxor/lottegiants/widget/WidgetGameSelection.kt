package com.bossxor.lottegiants.widget

import com.bossxor.lottegiants.domain.GameStatus
import com.bossxor.lottegiants.domain.KBO_ZONE
import com.bossxor.lottegiants.domain.LiveSnapshot
import com.bossxor.lottegiants.domain.LotteGameInfo
import com.bossxor.lottegiants.domain.kboDayStart
import com.bossxor.lottegiants.domain.kboToday
import com.bossxor.lottegiants.domain.normalizeKboIsoDate
import java.time.Instant
import java.time.LocalDate

private const val ENDED_HOLD_MS = 4L * 60L * 60L * 1000L

/** A cached slot name is a hint, not the current date or match status. */
internal fun pickWidgetGame(
    snap: LiveSnapshot?,
    endedHoldId: String = "",
    endedHoldAt: Long = 0L,
    now: Long = System.currentTimeMillis(),
): LotteGameInfo? {
    snap ?: return null
    val seoul = Instant.ofEpochMilli(now).atZone(KBO_ZONE)
    val today = kboToday(seoul)
    fun eligible(game: LotteGameInfo, allowUpcoming: Boolean): Boolean {
        val day = runCatching { LocalDate.parse(normalizeKboIsoDate(game.gameDate)) }.getOrNull() ?: return false
        return when (game.status) {
            GameStatus.LIVE -> day == today || (day == today.minusDays(1) &&
                snap.updatedAtMillis in kboDayStart(seoul).toInstant().toEpochMilli()..now)
            GameStatus.BEFORE, GameStatus.CANCELED -> day == today || (allowUpcoming && day > today)
            GameStatus.ENDED -> day == today && (endedHoldAt <= 0L ||
                (endedHoldId.isNotBlank() && endedHoldId != game.gameId) ||
                now - endedHoldAt < ENDED_HOLD_MS)
        }
    }
    val primary = snap.lotteGame?.takeIf { eligible(it, allowUpcoming = false) }
    val next = snap.nextLotteGame?.takeIf { eligible(it, allowUpcoming = true) }
    // If the second game of a double-header has already started, don't hold the first game's result over it.
    if (primary?.status == GameStatus.LIVE) return primary
    if (next?.status == GameStatus.LIVE) return next
    return primary ?: next ?: sequenceOf(snap.lastLotteGame)
        .plus(snap.recentLotteGames.asSequence())
        .filterNotNull()
        .firstOrNull { it.status == GameStatus.ENDED && eligible(it, allowUpcoming = false) }
}
