package com.bossxor.lottegiants.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class FocusedTeamTrendSelection<T>(val teamCode: String, val card: T? = null) {
    fun cardFor(focusTeam: String): T? = card.takeIf { focusTeam == teamCode }
}

/** Keeps the current team's trend independent of league standings and historical overlays. */
internal class FocusedTeamTrend<T>(scope: CoroutineScope, private val fetch: suspend (String) -> T) {
    private val requests = LatestRequest(scope)
    private val _selection = MutableStateFlow<FocusedTeamTrendSelection<T>?>(null)
    val selection = _selection.asStateFlow()

    fun focusChanged(teamCode: String): Job? {
        val previous = _selection.value ?: return null
        return if (previous.teamCode == teamCode) null else refresh(teamCode)
    }

    fun refresh(teamCode: String): Job {
        val previous = _selection.value
        if (previous?.teamCode != teamCode) _selection.value = FocusedTeamTrendSelection(teamCode)
        return requests.launch {
            result { fetch(teamCode) }.onSuccess { card ->
                _selection.value = FocusedTeamTrendSelection(teamCode, card)
            }
        }
    }
}
