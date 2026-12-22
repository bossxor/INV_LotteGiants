package com.bossxor.lottegiants.data

import com.bossxor.lottegiants.domain.EntryPlayer

internal data class RosterSourceChoice(val players: List<EntryPlayer>, val persist: Boolean)

internal fun chooseRosterSource(
    cached: List<EntryPlayer>,
    officialSearch: List<EntryPlayer>,
    registration: List<EntryPlayer>,
): RosterSourceChoice = if (officialSearch.isNotEmpty()) {
    RosterSourceChoice(KboPlayerSearchParser.mergeWithRegister(officialSearch, registration), persist = true)
} else {
    RosterSourceChoice(cached.ifEmpty { registration }, persist = false)
}
