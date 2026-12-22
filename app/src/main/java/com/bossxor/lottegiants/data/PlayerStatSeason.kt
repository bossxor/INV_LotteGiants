package com.bossxor.lottegiants.data

import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Explicit game context owns the season. An unknown game key is safer than mixing seasons. */
internal fun playerStatSeason(gameId: String?, today: LocalDate = com.bossxor.lottegiants.domain.kboToday()): Int? {
    if (gameId.isNullOrBlank()) return if (today.monthValue < 3) today.year - 1 else today.year
    val date = runCatching { LocalDate.parse(gameId.take(8), DateTimeFormatter.BASIC_ISO_DATE) }.getOrNull()
    return date?.year
}
