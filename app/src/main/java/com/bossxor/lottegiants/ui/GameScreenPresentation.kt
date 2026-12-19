package com.bossxor.lottegiants.ui

import com.bossxor.lottegiants.domain.POSTSEASON_SR_IDS
import com.bossxor.lottegiants.domain.MiniGame
import com.bossxor.lottegiants.domain.involvesTeam
import com.bossxor.lottegiants.domain.teamCodeToName
import com.bossxor.lottegiants.domain.naverGameIdFor
import java.time.LocalDate

enum class GameLoadPhase { IDLE, LOADING, READY, FAILED }

/** A day outcome only describes the date that was actually requested. */
data class DayScheduleStatus(val date: LocalDate? = null, val phase: GameLoadPhase = GameLoadPhase.IDLE)

internal data class DaySchedulePresentation<T>(
    val phase: GameLoadPhase,
    val games: List<T>,
)

internal fun <T> daySchedulePresentation(
    selectedDate: LocalDate,
    status: DayScheduleStatus,
    queriedGames: List<T>,
    calendarFallback: List<T> = emptyList(),
): DaySchedulePresentation<T> {
    val matches = status.date == selectedDate
    val phase = if (matches && status.phase != GameLoadPhase.IDLE) status.phase else GameLoadPhase.LOADING
    val games = if (matches && (queriedGames.isNotEmpty() || phase == GameLoadPhase.READY)) {
        queriedGames
    } else {
        calendarFallback
    }
    return DaySchedulePresentation(phase, games)
}

internal fun filterResultGames(games: List<MiniGame>, teamCode: String): List<MiniGame> =
    if (teamCode.isBlank()) games else games.filter { it.involvesTeam(teamCode) }

internal data class TeamSeasonSelection(val games: List<MiniGame>, val usesSeasonData: Boolean)

internal fun teamSeasonSelection(
    seasonGames: List<MiniGame>,
    monthGames: List<MiniGame>,
    teamCode: String,
    seasonIncomplete: Boolean,
): TeamSeasonSelection {
    val season = filterResultGames(seasonGames, teamCode)
    return if (season.isEmpty() && (seasonGames.isEmpty() || seasonIncomplete)) {
        TeamSeasonSelection(filterResultGames(monthGames, teamCode), usesSeasonData = false)
    } else {
        TeamSeasonSelection(season, usesSeasonData = true)
    }
}

internal fun calendarNoGamesMessage(teamCode: String): String =
    teamCodeToName(teamCode).takeIf { teamCode.isNotBlank() && it.isNotBlank() }
        ?.let { "${it} 경기가 없습니다." } ?: "경기가 없습니다."

internal fun isSeasonResults(calendarMode: Boolean, teamCode: String): Boolean =
    !calendarMode && teamCode.isNotBlank()

internal fun resolveStandingsBase(available: List<String>, manuallySelected: String, focusTeam: String): String? =
    available.firstOrNull { manuallySelected.isNotBlank() && it.equals(manuallySelected, ignoreCase = true) }
        ?: available.firstOrNull { it.equals(focusTeam, ignoreCase = true) }
        ?: available.firstOrNull()

internal fun pendingDetailFocusMatches(
    detailTab: String?,
    requestedGameId: String?,
    currentGameId: String?,
    currentGameDate: String?,
    ready: Boolean,
): Boolean {
    if (detailTab.isNullOrBlank() || currentGameId.isNullOrBlank() || !ready) return false
    val requested = requestedGameId?.trim().orEmpty()
    if (requested.isEmpty() || requested == currentGameId) return true
    // The same game may be opened using the original KBO ID instead of the Naver relay ID.
    val date = currentGameDate.orEmpty().filter(Char::isDigit)
    if (date.length != 8 || requested.length < 9 || !requested.startsWith(date)) return false
    val season = date.take(4).toIntOrNull() ?: return false
    return (POSTSEASON_SR_IDS + 0).any { series -> naverGameIdFor(requested, season, series) == currentGameId }
}
