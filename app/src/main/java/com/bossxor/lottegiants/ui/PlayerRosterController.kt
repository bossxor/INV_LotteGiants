package com.bossxor.lottegiants.ui

import com.bossxor.lottegiants.data.GiantsRepository
import com.bossxor.lottegiants.domain.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow

internal class PlayerRosterController(
    scope: CoroutineScope,
    private val readCache: suspend (String) -> List<EntryPlayer>,
    private val fetch: suspend (String, Boolean) -> List<EntryPlayer>,
) {
    constructor(scope: CoroutineScope, repo: GiantsRepository) : this(
        scope,
        { code -> repo.store.jerseyRoster(code, kboToday().year) },
        { code, force -> repo.fetchTeamJerseyRoster(code, force) },
    )
    val players = MutableStateFlow<List<EntryPlayer>>(emptyList())
    val loading = MutableStateFlow(false)
    val team = MutableStateFlow("")
    private val requests = LatestRequest(scope)
    fun load(code: String, force: Boolean, backgroundOnly: Boolean): kotlinx.coroutines.Job {
        val changed = team.value != code
        if (changed) {
            players.value = emptyList()
            team.value = code
        }
        return requests.launch {
            try {
                if (!backgroundOnly || changed) {
                    loading.value = true
                    val cached = result { readCache(code) }.getOrDefault(emptyList())
                    if (cached.isNotEmpty() && players.value.isEmpty()) players.value = cached
                }
                val list = result { fetch(code, force) }.getOrDefault(emptyList())
                if (list.isNotEmpty()) players.value = list
            } finally {
                if (isCurrent) loading.value = false
            }
        }
    }
}
