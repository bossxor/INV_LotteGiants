package com.bossxor.lottegiants.domain

/** Snapshot pitches belong only to the game highlighted in that snapshot. */
internal fun relayPitchLocations(game: LotteGameInfo, snapshot: LiveSnapshot?): List<PitchLocation> {
    if (game.pitchLocations.isNotEmpty()) return game.pitchLocations
    if (game.gameId.isBlank() || snapshot?.lotteGame?.gameId != game.gameId) return emptyList()
    return snapshot.pitchLocations
}
