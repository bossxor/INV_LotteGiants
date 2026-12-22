package com.bossxor.lottegiants.ui

import com.bossxor.lottegiants.domain.LiveSnapshot

internal data class HomeOpenRequest(
    val generation: Int,
    val tab: Int,
    val openEntry: Boolean,
    val gameId: String?,
)

/** Ordinary recreation restores selection; only a new app/widget link should override it. */
internal fun resolveHomeOpenRequest(
    generation: Int,
    handledGeneration: Int,
    requestedTab: Int,
    openEntry: Boolean,
    openGameId: String?,
): HomeOpenRequest? {
    if (generation <= handledGeneration) return null
    return HomeOpenRequest(
        generation = generation,
        tab = requestedTab,
        openEntry = openEntry,
        gameId = if (openEntry) null else openGameId?.trim()?.takeIf(String::isNotEmpty),
    )
}

/** The list of games for today is not the game currently being displayed. */
internal fun useHomeGameSelection(gameId: String, snapshot: LiveSnapshot?, restoringDetail: Boolean): Boolean =
    !restoringDetail && snapshot?.lotteGame?.gameId == gameId

internal fun restoredDetailGame(gameId: String?, navigationUnchanged: Boolean): String? =
    gameId?.trim()?.takeIf { navigationUnchanged && it.isNotEmpty() }
