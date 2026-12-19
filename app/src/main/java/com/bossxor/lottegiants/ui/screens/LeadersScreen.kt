package com.bossxor.lottegiants.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bossxor.lottegiants.domain.LeaderPlayer
import com.bossxor.lottegiants.domain.LOTTE_TEAM_CODE
import com.bossxor.lottegiants.domain.TitleRankEntry
import com.bossxor.lottegiants.domain.matchesTeam
import com.bossxor.lottegiants.domain.teamCodeToName
import com.bossxor.lottegiants.domain.teamLogoUrl
import com.bossxor.lottegiants.domain.teamNameToCode
import com.bossxor.lottegiants.ui.LotteGold
import com.bossxor.lottegiants.ui.LotteRed
import com.bossxor.lottegiants.ui.components.PlayerAvatar
import com.bossxor.lottegiants.ui.components.ScreenTitle
import com.bossxor.lottegiants.ui.components.SectionCard
import com.bossxor.lottegiants.ui.components.TeamLogo
import java.time.LocalDate

@Composable
@OptIn(ExperimentalLayoutApi::class)
fun LeadersScreen(
    batters: List<LeaderPlayer>,
    pitchers: List<LeaderPlayer>,
    favoriteCodes: Set<String> = emptySet(),
    onBack: (() -> Unit)? = null,
    onPlayerClick: (LeaderPlayer) -> Unit = {},
    onToggleFavorite: (LeaderPlayer) -> Unit = {},
    filterTeamCode: String = LOTTE_TEAM_CODE,
    onRetry: (() -> Unit)? = null,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var teamOnly by key(filterTeamCode) {
        rememberSaveable { mutableStateOf(filterTeamCode.isNotBlank() && filterTeamCode != LOTTE_TEAM_CODE) }
    }
    var query by rememberSaveable { mutableStateOf("") }
    val season = remember { LocalDate.now().let { if (it.monthValue < 3) it.year - 1 else it.year } }
    val expanded = remember { mutableStateMapOf<String, Boolean>() }
    val teamLabel = teamCodeToName(filterTeamCode).ifBlank { "롯데" }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        ScreenTitle(
            title = "타이틀 순위",
            subtitle = if (teamOnly) "${teamLabel} 선수 · 리그 순위" else "리그 전체",
            leading = if (onBack != null) {
                {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로")
                    }
                }
            } else {
                null
            },
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("선수 이름 검색 · ☆로 즐겨찾기") },
        )
        Spacer(Modifier.height(12.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TitleTabChip("타자 타이틀", selected = tab == 0) { tab = 0 }
            TitleTabChip("투수 타이틀", selected = tab == 1) { tab = 1 }
            TitleTabChip("${teamLabel}만", selected = teamOnly, isFilter = true) { teamOnly = !teamOnly }
        }
        Spacer(Modifier.height(14.dp))

        val categories = if (tab == 0) BATTER_TITLES else PITCHER_TITLES
        val raw = if (tab == 0) batters else pitchers
        val teamFilter = filterTeamCode.takeIf { teamOnly }
        val hasMatch = remember(raw, query, teamFilter) {
            raw.any { it.name.contains(query.trim(), ignoreCase = true) && (teamFilter == null || it.matchesTeam(teamFilter)) }
        }
        if (raw.isEmpty()) {
            EmptyRetry(message = "순위 데이터를 불러오지 못했습니다.", onRetry = onRetry)
        } else if (!hasMatch) {
            Text(if (query.isNotBlank()) "검색 결과가 없습니다." else "${teamLabel} 선수가 없습니다.")
        } else {
            categories.forEach { cat ->
                val key = "${tab}_${cat.key}"
                val showAll = expanded[key] == true
                val ranked = remember(raw, cat) { buildTitleRanks(raw, cat) }
                val entries = remember(ranked, query, teamFilter) { filterTitleRanks(ranked, query, teamFilter) }
                TitleSectionCard(
                    title = "${cat.title} ($season)",
                    entries = if (showAll) entries else entries.take(5),
                    expanded = showAll,
                    canExpand = entries.size > 5,
                    emptyMessage = if (entries.isEmpty()) "표시할 순위 기록이 없습니다." else null,
                    favoriteCodes = favoriteCodes,
                    onToggle = { expanded[key] = !showAll },
                    onPlayerClick = onPlayerClick,
                    onToggleFavorite = onToggleFavorite,
                    highlightTeamCode = filterTeamCode,
                )
                Spacer(Modifier.height(10.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun TitleTabChip(label: String, selected: Boolean, isFilter: Boolean = false, onClick: () -> Unit) {
    val bg = if (selected) LotteRed else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        label,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .then(
                if (isFilter) Modifier.toggleable(value = selected, role = Role.Checkbox, onValueChange = { onClick() })
                else Modifier.selectable(selected = selected, role = Role.Tab, onClick = onClick),
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
        color = fg,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
    )
}

@Composable
private fun TitleSectionCard(
    title: String,
    entries: List<TitleRankEntry>,
    expanded: Boolean,
    canExpand: Boolean,
    emptyMessage: String? = null,
    favoriteCodes: Set<String> = emptySet(),
    onToggle: () -> Unit,
    onPlayerClick: (LeaderPlayer) -> Unit,
    onToggleFavorite: (LeaderPlayer) -> Unit = {},
    highlightTeamCode: String = LOTTE_TEAM_CODE,
) {
    SectionCard(padding = 0.dp) {
        Column {
            Text(
                title,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
            )
            if (entries.isEmpty() && emptyMessage != null) {
                Text(
                    emptyMessage,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
            entries.forEachIndexed { i, e ->
                TitlePlayerRow(
                    e,
                    isFavorite = e.player.playerCode in favoriteCodes,
                    highlight = e.player.matchesTeam(highlightTeamCode),
                    onClick = { onPlayerClick(e.player) },
                    onToggleFavorite = { onToggleFavorite(e.player) },
                )
                if (i < entries.lastIndex) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
                    )
                }
            }
            if (canExpand) {
                Text(
                    if (expanded) "접기 ▲" else "더보기 (최대 20명) ▼",
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onToggle)
                        .padding(vertical = 12.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                )
            } else {
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun TitlePlayerRow(
    e: TitleRankEntry,
    isFavorite: Boolean = false,
    highlight: Boolean = false,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit = {},
) {
    val p = e.player
    val bg = if (highlight) LotteGold.copy(alpha = 0.10f) else Color.Transparent
    Row(
        Modifier
            .fillMaxWidth()
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(LotteGold.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "${e.rank}",
                fontWeight = FontWeight.Black,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.width(10.dp))
        Box(Modifier.size(40.dp)) {
            PlayerAvatar(
                playerCode = p.playerCode,
                name = p.name,
                size = 40.dp,
            )
            val code = teamNameToCode(p.team)
            if (code.isNotBlank()) {
                TeamLogo(
                    url = teamLogoUrl(code),
                    size = 16,
                    modifier = Modifier.align(Alignment.BottomEnd),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(p.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(p.team, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (p.playerCode.isNotBlank()) {
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.Star,
                    contentDescription = if (isFavorite) "${p.name} 즐겨찾기 해제" else "${p.name} 즐겨찾기 추가",
                    tint = if (isFavorite) LotteGold else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Text(
            e.valueLabel,
            fontWeight = FontWeight.Black,
            fontSize = 18.sp,
            color = if (highlight) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface,
        )
    }
}
