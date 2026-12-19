package com.bossxor.lottegiants.ui

import com.bossxor.lottegiants.data.GiantsRepository
import com.bossxor.lottegiants.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow

import java.time.LocalDate
import java.time.YearMonth

internal class CalendarController(private val scope: CoroutineScope, private val repo: GiantsRepository,
    private val team: () -> String, private val onError: (String) -> Unit) {
    val dayGames = MutableStateFlow<List<MiniGame>>(emptyList())
    val loading = MutableStateFlow(false)
    val monthGames = MutableStateFlow<List<MiniGame>>(emptyList())
    val month = MutableStateFlow(YearMonth.from(kboToday()))
    private val days = LatestRequest(scope)
    private val months = LatestRequest(scope)
    private var gamesDate: LocalDate? = null
    fun loadDay(date: LocalDate, fresh: Boolean = false) = days.launch {
        if (gamesDate != date) dayGames.value = emptyList()
        gamesDate = date
        loading.value = true
        try {
            result { repo.fetchGamesForDate(date, fresh) }
                .onSuccess { dayGames.value = MainViewModel.sortMyTeamFirst(it, team()) }
                .onFailure { if (fresh || dayGames.value.isEmpty()) onError(it.message ?: "경기 일정을 불러오지 못했습니다.") }
        } finally { if (isCurrent) loading.value = false }
    }
    fun loadMonth(value: YearMonth) = months.launch {
        if (month.value != value) monthGames.value = emptyList()
        month.value = value
        result { repo.fetchGamesForMonth(value) }.onSuccess { monthGames.value = it }
    }
}
