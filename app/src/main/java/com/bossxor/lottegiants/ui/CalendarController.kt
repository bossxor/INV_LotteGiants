package com.bossxor.lottegiants.ui

import com.bossxor.lottegiants.data.GiantsRepository
import com.bossxor.lottegiants.data.ScheduleCoverage
import com.bossxor.lottegiants.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow

import java.time.LocalDate
import java.time.YearMonth

internal data class MonthScheduleState(
    val month: YearMonth,
    val games: List<MiniGame> = emptyList(),
    val phase: GameLoadPhase = GameLoadPhase.LOADING,
    val unverifiedDays: Int = 0,
)

internal class CalendarController(
    scope: CoroutineScope,
    private val fetchDay: suspend (LocalDate, Boolean) -> List<MiniGame>,
    private val fetchMonth: suspend (YearMonth) -> ScheduleCoverage,
    private val team: () -> String,
) {
    constructor(scope: CoroutineScope, repo: GiantsRepository, team: () -> String) :
        this(scope, repo::fetchGamesForDate, repo::fetchGamesForMonth, team)
    val dayGames = MutableStateFlow<List<MiniGame>>(emptyList())
    val loading = MutableStateFlow(false)
    val daySchedule = MutableStateFlow(DayScheduleStatus())
    val month = MutableStateFlow(YearMonth.from(kboToday()))
    val monthSchedule = MutableStateFlow(MonthScheduleState(month.value))
    private val days = LatestRequest(scope)
    private val months = LatestRequest(scope)
    private var gamesDate: LocalDate? = null
    fun loadDay(date: LocalDate, fresh: Boolean = false) = days.launch {
        if (gamesDate != date) dayGames.value = emptyList()
        gamesDate = date
        daySchedule.value = DayScheduleStatus(date, GameLoadPhase.LOADING)
        loading.value = true
        try {
            result { fetchDay(date, fresh) }
                .onSuccess {
                    dayGames.value = MainViewModel.sortMyTeamFirst(it, team())
                    daySchedule.value = DayScheduleStatus(date, GameLoadPhase.READY)
                }
                .onFailure {
                    daySchedule.value = DayScheduleStatus(date, GameLoadPhase.FAILED)
                }
        } finally { if (isCurrent) loading.value = false }
    }
    fun loadMonth(value: YearMonth) = months.launch {
        val previous = monthSchedule.value.takeIf { it.month == value } ?: MonthScheduleState(value)
        monthSchedule.value = previous.copy(phase = GameLoadPhase.LOADING)
        month.value = value
        result { fetchMonth(value) }
            .onSuccess { coverage ->
                val unverifiedKeys = coverage.unverifiedDates.mapTo(hashSetOf()) { it.toString() }
                val retainedGames = previous.games.filter { it.gameDate in unverifiedKeys }
                val games = (coverage.games + retainedGames).distinctBy { it.gameId }
                monthSchedule.value = MonthScheduleState(value, games, GameLoadPhase.READY,
                    coverage.unverifiedDates.size)
            }
            .onFailure { monthSchedule.value = previous.copy(phase = GameLoadPhase.FAILED) }
    }
}
