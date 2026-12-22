package com.bossxor.lottegiants.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class TeamHistorySelection<T>(
    val teamCode: String, val card: T? = null, val loading: Boolean = true, val failed: Boolean = false,
) {
    fun cardFor(requestedTeam: String): T? = card.takeIf { requestedTeam == teamCode }
}

/** Publishes a season card only for the currently requested team's history. */
internal class TeamHistoryController<T>(
    scope: CoroutineScope,
    private val fetch: suspend (String) -> T,
) {
    private val requests = LatestRequest(scope)
    private val _selection = MutableStateFlow<TeamHistorySelection<T>?>(null)
    val selection = _selection.asStateFlow()

    fun open(teamCode: String): Job {
        _selection.value = TeamHistorySelection(teamCode)
        return requests.launch {
            result { fetch(teamCode) }.onSuccess { card ->
                _selection.value = TeamHistorySelection(teamCode, card, loading = false)
            }.onFailure {
                _selection.value = TeamHistorySelection(teamCode, loading = false, failed = true)
            }
        }
    }
}
