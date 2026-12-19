package com.bossxor.lottegiants.data

import com.bossxor.lottegiants.domain.EntryPlayer
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import com.bossxor.lottegiants.domain.teamNameToCode

/** Official printed number is an identifier, not an integer: 0 and 00 are different. */
internal fun printedJersey(value: String?): String = value?.trim()?.takeIf {
    it.length in 1..3 && it.all { c -> c in '0'..'9' }
}.orEmpty()

internal fun rosterTeamCode(raw: String): String = teamNameToCode(raw.trim().uppercase())

/** Only IDs printed on the authoritative row may join a supplemental profile.
 * A seemingly unique leader's name is not identity proof: unlisted Futures namesakes exist. */
internal suspend fun fillMissingJerseys(
    rows: List<EntryPlayer>, team: String, lookup: suspend (String) -> NaverPlayer?,
): List<EntryPlayer> = coroutineScope {
    val limit = Semaphore(4)
    rows.map { row -> async {
        if (row.backNumber.isNotBlank() || row.playerCode.isBlank()) row else {
            val profile = limit.withPermit { lookup(row.playerCode) }
            val number = confirmedProfileJersey(row, team, profile)
            if (number.isEmpty()) row else row.copy(backNumber = number)
        }
    } }.awaitAll()
}

/** Integer zero is also Naver's missing-value sentinel; only printed official text can establish #0. */
internal fun confirmedProfileJersey(row: EntryPlayer, team: String, profile: NaverPlayer?): String {
    val p = profile ?: return ""
    if (row.playerCode.isBlank() || p.playerId != row.playerCode || p.backNo !in 1..999) return ""
    val wanted = rosterTeamCode(team)
    if (wanted.isBlank() || rosterTeamCode(p.teamId) != wanted) return ""
    if (p.playerName.isNotBlank() && row.name.isNotBlank() && p.playerName.trim() != row.name.trim()) return ""
    return p.backNo.toString()
}

private data class SideNumber(val side: Int, val number: String)

/** An explicit game context may fill a gap. Implicit recent-game previews must not rename a current jersey. */
internal fun detailJersey(existing: String, gameHint: String?, playerId: String, relay: TextRelayData?, preview: PreviewData?): String {
    printedJersey(existing).takeIf { it.isNotEmpty() }?.let { return it }
    if (gameHint.isNullOrBlank() || playerId.isBlank()) return ""
    val rows = mutableListOf<SideNumber>()
    if (relay?.gameId == gameHint) {
        listOf(relay.homeLineup, relay.awayLineup).forEachIndexed { side, lineup ->
            for (p in lineup?.batter.orEmpty()) if (p.pcode == playerId) rows += SideNumber(side, printedJersey(p.backnum))
            for (p in lineup?.pitcher.orEmpty()) if (p.pcode == playerId) rows += SideNumber(side, printedJersey(p.backnum))
        }
    }
    val previewRows = mutableListOf<SideNumber>()
    if (preview != null) {
        listOf(preview.homeStarter to 0, preview.homeTopPlayer to 0, preview.awayStarter to 1, preview.awayTopPlayer to 1)
            .forEach { (block, side) ->
                if (block == null) return@forEach
                val ids = listOfNotNull(block.playerCode, block.playerInfo?.pCode, block.currentSeasonStats?.playerCode)
                    .filter { it.isNotBlank() }.distinct()
                if (ids.singleOrNull() == playerId) previewRows += SideNumber(side, printedJersey(block.playerInfo?.backnum))
            }
        listOf(preview.homeTeamLineUp, preview.awayTeamLineUp).forEachIndexed { side, team ->
            for (p in team?.fullLineUp.orEmpty()) if (p.playerCode == playerId) previewRows += SideNumber(side, printedJersey(p.backnum))
        }
    }
    if ((rows + previewRows).map { it.side }.distinct().size > 1) return ""
    val actual = rows.map { it.number }.filter { it.isNotEmpty() }.distinct()
    return if (actual.isNotEmpty()) actual.singleOrNull().orEmpty()
    else previewRows.map { it.number }.filter { it.isNotEmpty() }.distinct().singleOrNull().orEmpty()
}
