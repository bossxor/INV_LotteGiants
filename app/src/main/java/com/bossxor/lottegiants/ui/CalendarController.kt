package com.bossxor.lottegiants.ui

import com.bossxor.lottegiants.data.GiantsRepository
import com.bossxor.lottegiants.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow

import java.time.LocalDate
import java.time.YearMonth

internal class CalendarController(private val scope: CoroutineScope, private val repo: GiantsRepository,
    private val team: () -> String) {
    val dayGames = MutableStateFlow<List<MiniGame>>(emptyList())
    val loading = MutableStateFlow(false)
    val daySchedule = MutableStateFlow(DayScheduleStatus())
    val monthGames = MutableStateFlow<List<MiniGame>>(emptyList())
    val month = MutableStateFlow(YearMonth.from(kboToday()))
    private val days = LatestRequest(scope)
    private val months = LatestRequest(scope)
    private var gamesDate: LocalDate? = null
    fun loadDay(date: LocalDate, fresh: Boolean = false) = days.launch {
        if (gamesDate != date) dayGames.value = emptyList()
        gamesDate = date
        daySchedule.value = DayScheduleStatus(date, GameLoadPhase.LOADING)
        loading.value = true
        try {
            result { repo.fetchGamesForDate(date, fresh) }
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
        if (month.value != value) monthGames.value = emptyList()
        month.value = value
        result { repo.fetchGamesForMonth(value) }.onSuccess { monthGames.value = it }
    }
}
