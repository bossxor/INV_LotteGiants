package com.bossxor.lottegiants.ui.screens

import com.bossxor.lottegiants.domain.EntryPlayer

private val jerseyQuery = Regex("[0-9]{1,3}")

internal fun filterRosterPlayers(players: List<EntryPlayer>, query: String): List<EntryPlayer> {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return players

    val number = trimmed.removePrefix("#").trimStart()
    if (jerseyQuery.matches(number)) return players.filter { it.backNumber == number }
    if (trimmed.startsWith("#")) return emptyList()

    return players.filter {
        it.name.contains(trimmed, ignoreCase = true) ||
            it.position.contains(trimmed, ignoreCase = true)
    }
}

internal fun rosterEmptyDescription(hasRoster: Boolean): String =
    if (hasRoster) "검색 결과가 없습니다. 이름이나 등번호를 다시 확인해 주세요."
    else "선수 목록이 없습니다. 당겨서 새로고침해 보세요."
