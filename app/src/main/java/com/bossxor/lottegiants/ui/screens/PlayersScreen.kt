package com.bossxor.lottegiants.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import com.bossxor.lottegiants.domain.EntryPlayer
import com.bossxor.lottegiants.domain.FavoritePlayer
import com.bossxor.lottegiants.domain.KBO_TEAMS
import com.bossxor.lottegiants.domain.LOTTE_TEAM_CODE
import com.bossxor.lottegiants.domain.PlayerDetail
import com.bossxor.lottegiants.ui.LoseRed
import com.bossxor.lottegiants.ui.LotteRed
import com.bossxor.lottegiants.ui.components.PlayerAvatar
import com.bossxor.lottegiants.ui.components.ScreenTitle
import com.bossxor.lottegiants.ui.components.SectionCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayersScreen(
    favoritePlayers: List<FavoritePlayer>,
    favoriteStats: Map<String, PlayerDetail> = emptyMap(),
    jerseyPlayers: List<EntryPlayer>,
    playersTeamCode: String,
    myTeamCode: String = LOTTE_TEAM_CODE,
    loading: Boolean,
    refreshing: Boolean = false,
    onSelectTeam: (String) -> Unit,
    onRefresh: () -> Unit,
    onAppear: () -> Unit = {},
    onRemoveFavorite: (String) -> Unit,
    onFavoriteClick: (FavoritePlayer) -> Unit = {},
    onJerseyClick: (EntryPlayer) -> Unit = {},
) {
    var query by rememberSaveable { mutableStateOf("") }
    var focusSearch by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val searchFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val focusTeam = playersTeamCode.ifBlank { myTeamCode }

    LaunchedEffect(Unit) { onAppear() }
    LaunchedEffect(myTeamCode) {
        if (playersTeamCode.isBlank()) onSelectTeam(myTeamCode)
    }

    val filtered = remember(jerseyPlayers, query) {
        filterRosterPlayers(jerseyPlayers, query)
    }

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            item {
                ScreenTitle(
                    title = "선수",
                    subtitle = "즐겨찾기 · 등번호 일람",
                )
                Spacer(Modifier.height(12.dp))
                Text("즐겨찾기", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "타이틀·라인업·상세에서 ☆로 추가할 수 있습니다.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        focusSearch = true
                        scope.launch { listState.scrollToItem(1) }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("선수 검색해서 즐겨찾기", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
                SectionCard {
                    if (favoritePlayers.isEmpty()) {
                        Text(
                            "등록된 즐겨찾기 선수가 없습니다.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    } else {
                        favoritePlayers.forEachIndexed { i, fav ->
                            val stats = favoriteStats[fav.code]
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { onFavoriteClick(fav) }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                PlayerAvatar(
                                    playerCode = fav.code,
                                    name = fav.name.ifBlank { fav.code },
                                    size = 44.dp,
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        fav.name.ifBlank { fav.code },
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.sp,
                                    )
                                    Text(
                                        // Saved favorite teams describe where the player was when added, not current affiliation.
                                        favoriteSeasonLine(stats, team = ""),
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    "삭제",
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onRemoveFavorite(fav.code) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    color = LoseRed,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                )
                            }
                            if (i < favoritePlayers.lastIndex) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                        .padding(vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
            item {
                Spacer(Modifier.height(22.dp))
                Text("등번호 일람", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "팀별 구단 전체 선수 · 등번호 오름차순",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
                Spacer(Modifier.height(8.dp))
                LazyRow(
                    modifier = Modifier.selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(KBO_TEAMS, key = { it.code }) { team ->
                        PlayersModeChip(team.shortName, focusTeam == team.code) {
                            onSelectTeam(team.code)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                LaunchedEffect(focusSearch) {
                    if (focusSearch) {
                        searchFocus.requestFocus()
                        focusSearch = false
                    }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().focusRequester(searchFocus),
                    singleLine = true,
                    placeholder = { Text("이름 · 등번호(예: #00) · 포지션") },
                    shape = RoundedCornerShape(12.dp),
                )
                Spacer(Modifier.height(10.dp))
            }

            if (loading && jerseyPlayers.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = LotteRed)
                    }
                }
            } else if (filtered.isEmpty()) {
                item {
                    Text(
                        rosterEmptyDescription(jerseyPlayers.isNotEmpty()),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
            } else {
                items(filtered.distinctBy { "${it.backNumber}-${it.name}-${it.playerCode}" }, key = { "${it.backNumber}-${it.name}-${it.playerCode}" }) { p ->
                    JerseyPlayerRow(p, onClick = { onJerseyClick(p) })
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun JerseyPlayerRow(player: EntryPlayer, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            player.backNumber.ifBlank { "-" },
            modifier = Modifier.width(36.dp),
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            color = LotteRed,
        )
        PlayerAvatar(
            playerCode = player.playerCode,
            name = player.name,
            size = 36.dp,
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(player.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            if (player.position.isNotBlank()) {
                Text(
                    player.position,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PlayersModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        modifier = Modifier
            .widthIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        textAlign = TextAlign.Center,
        color = if (selected) LotteRed else MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        fontSize = 13.sp,
    )
}

private fun favoriteSeasonLine(detail: PlayerDetail?, team: String): String {
    if (detail == null) {
        return if (team.isNotBlank()) "$team · 시즌 성적 불러오는 중" else "시즌 성적 불러오는 중"
    }
    val stats = if (detail.isPitcher) {
        buildString {
            append("ERA ${detail.pitcherEra.ifBlank { "-" }}")
            if (detail.pitcherWins != null && detail.pitcherLosses != null) append(" · ${detail.pitcherWins}승 ${detail.pitcherLosses}패")
            if (detail.pitcherSo != null) append(" · SO ${detail.pitcherSo}")
        }
    } else {
        buildString {
            append("타율 ${detail.seasonAvg.ifBlank { "-" }}")
            detail.seasonHr?.let { append(" · ${it}홈런") }
            detail.seasonRbi?.let { append(" · ${it}타점") }
        }
    }
    return if (team.isNotBlank()) "$team · $stats" else stats
}
