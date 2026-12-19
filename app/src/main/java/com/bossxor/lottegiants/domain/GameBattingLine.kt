package com.bossxor.lottegiants.domain

/** A roster, favorite or registration row is not evidence of a batting line. */
internal fun gameBattingLine(slot: LineupSlot?, explicitGameId: String?): String =
    if (slot == null || explicitGameId.isNullOrBlank()) ""
    else "${slot.todayHits}/${slot.todayAtBats}"
