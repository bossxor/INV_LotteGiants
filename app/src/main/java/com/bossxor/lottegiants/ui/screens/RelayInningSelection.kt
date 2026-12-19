package com.bossxor.lottegiants.ui.screens

import com.bossxor.lottegiants.domain.GameStatus
import com.bossxor.lottegiants.domain.LotteGameInfo
import com.bossxor.lottegiants.domain.RelayText

internal data class RelayInningKey(val inning: Int, val isTop: Boolean, val label: String)

/** 1회초부터 현재(또는 종료) 이닝까지 초·말 칩 목록 */
internal fun buildRelayInningKeys(g: LotteGameInfo): List<RelayInningKey> {
    val maxFromScores = maxOf(g.lotteInningScores.size, g.opponentInningScores.size)
    val maxFromTexts = g.recentTexts.maxOfOrNull { it.inning } ?: 0
    val maxInn = maxOf(g.inning, maxFromScores, maxFromTexts, 1)
    val keys = mutableListOf<RelayInningKey>()
    for (inn in 1..maxInn) {
        keys.add(RelayInningKey(inn, true, "${inn}회초"))
        val includeBottom = when {
            inn < g.inning -> true
            inn > g.inning -> true
            g.inning <= 0 -> true
            g.status == GameStatus.ENDED || g.status == GameStatus.CANCELED -> true
            !g.isTopInning -> true
            inn < maxInn -> true
            else -> false
        }
        if (includeBottom) keys.add(RelayInningKey(inn, false, "${inn}회말"))
    }
    // 텍스트에만 있는 half(초/말 미상 → N회)도 칩에 반영
    g.recentTexts
        .filter { it.isTopInning == null }
        .map { "${it.inning}회" }
        .distinct()
        .forEach { label ->
            if (keys.none { it.label == label }) {
                val inn = label.removeSuffix("회").toIntOrNull() ?: return@forEach
                keys.add(RelayInningKey(inn, true, label))
            }
        }
    return keys.sortedWith(compareBy({ it.inning }, { if (it.isTop) 0 else 1 }))
}

internal fun matchesRelayInning(t: RelayText, selected: RelayInningKey?): Boolean {
    if (selected == null || t.inning != selected.inning) return false
    // 「N회」칩(초·말 통합)이거나, 초/말 미상이면 해당 이닝 칩에 모두 표시
    if (selected.label.endsWith("회") && !selected.label.endsWith("회초") && !selected.label.endsWith("회말")) {
        return true
    }
    return when (t.isTopInning) {
        null -> true
        else -> t.isTopInning == selected.isTop
    }
}

internal fun inningHalfLabel(inning: Int, isTop: Boolean?): String = when (isTop) {
    true -> "${inning}회초"
    false -> "${inning}회말"
    null -> "${inning}회"
}

/** Follow the official current half live; after play ends, open the newest recorded half. */
internal fun preferredRelayInning(g: LotteGameInfo, innings: List<RelayInningKey>): String {
    val current = inningHalfLabel(g.inning, g.isTopInning)
    val currentKey = innings.firstOrNull { it.label == current }
    if (g.status == GameStatus.LIVE && currentKey != null) return currentKey.label

    val latest = g.recentTexts
        .asSequence()
        .filter { it.inning > 0 }
        .maxByOrNull { it.seqno }
        ?.let { inningHalfLabel(it.inning, it.isTopInning) }
    return innings.firstOrNull { it.label == latest }?.label
        ?: currentKey?.label
        ?: innings.lastOrNull()?.label.orEmpty()
}
