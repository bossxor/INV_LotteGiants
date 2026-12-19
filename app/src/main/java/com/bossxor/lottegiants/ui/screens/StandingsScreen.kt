package com.bossxor.lottegiants.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bossxor.lottegiants.domain.LOTTE_TEAM_CODE
import com.bossxor.lottegiants.ui.GameLoadPhase
import com.bossxor.lottegiants.ui.resolveStandingsBase
import com.bossxor.lottegiants.domain.LeaderPlayer
import com.bossxor.lottegiants.domain.LotteTeamCard
import com.bossxor.lottegiants.domain.MiniGame
import com.bossxor.lottegiants.domain.RaceSummary
import com.bossxor.lottegiants.domain.RemainingOpponent
import com.bossxor.lottegiants.domain.TeamStanding
import com.bossxor.lottegiants.domain.formatMdDate
import com.bossxor.lottegiants.domain.formatStandingStreak
import com.bossxor.lottegiants.domain.isTeamHome
import com.bossxor.lottegiants.domain.kboToday
import com.bossxor.lottegiants.domain.lotteRaceSummary
import com.bossxor.lottegiants.domain.remainingOpponentsFrom
import com.bossxor.lottegiants.domain.shareRaceText
import com.bossxor.lottegiants.domain.teamCodeToName
import com.bossxor.lottegiants.domain.teamHomeStadiumName
import com.bossxor.lottegiants.domain.teamLogoUrl
import com.bossxor.lottegiants.ui.LotteGold
import com.bossxor.lottegiants.ui.LotteRed
import com.bossxor.lottegiants.ui.LoseRed
import com.bossxor.lottegiants.ui.WinGreen
import com.bossxor.lottegiants.ui.ScoreShare
import com.bossxor.lottegiants.ui.components.ScreenTitle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import com.bossxor.lottegiants.ui.components.SectionCard
import com.bossxor.lottegiants.ui.components.SparklineChart
import com.bossxor.lottegiants.ui.components.TeamLogo
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun StandingsScreen(
    standings: List<TeamStanding>,
    teamCard: LotteTeamCard? = null,
    batterLeaders: List<LeaderPlayer> = emptyList(),
    pitcherLeaders: List<LeaderPlayer> = emptyList(),
    onOpenLeaders: () -> Unit = {},
    onRefresh: () -> Unit = {},
    refreshing: Boolean = false,
    seasonGames: List<MiniGame> = emptyList(),
    onAppear: () -> Unit = {},
    favoriteCodes: Set<String> = emptySet(),
    onToggleFavorite: (LeaderPlayer) -> Unit = {},
    onLeaderClick: (LeaderPlayer) -> Unit = {},
    myTeamCode: String = LOTTE_TEAM_CODE,
    loadPhase: GameLoadPhase = if (refreshing) GameLoadPhase.LOADING else GameLoadPhase.READY,
) {
    val focusCode = myTeamCode.ifBlank { LOTTE_TEAM_CODE }
    val focusName = teamCodeToName(focusCode).ifBlank { "롯데" }
    val tableScroll = androidx.compose.foundation.rememberScrollState() // 큰 글자에서 표 전체가 함께 가로 스크롤
    var selectedBaseTeamId by rememberSaveable(focusCode) { mutableStateOf("") }
    val baseTeamId = remember(standings, selectedBaseTeamId, focusCode) {
        resolveStandingsBase(standings.map { it.teamId }, selectedBaseTeamId, focusCode)
    }
    val baseTeam = remember(standings, baseTeamId) {
        standings.firstOrNull { it.teamId == baseTeamId }
    }
    val lotteStanding = remember(standings, focusCode) {
        standings.firstOrNull { it.teamId.equals(focusCode, true) }
    }
    val remaining = remember(seasonGames, focusCode) {
        remainingOpponentsFrom(seasonGames, kboToday().toString(), focusCode)
    }
    val race = remember(standings, seasonGames, focusCode) {
        lotteRaceSummary(standings, remainingOpponents = remaining, seasonGames = seasonGames, todayIso = kboToday().toString(), lotteCode = focusCode)
    }
    val context = LocalContext.current

    LaunchedEffect(Unit) { onAppear() }

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Spacer(Modifier.height(8.dp))
                ScreenTitle("순위")
            }
            item {
                var query by rememberSaveable { mutableStateOf("") }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("선수 이름 검색") },
                    placeholder = { Text("즐겨찾기할 선수 이름") },
                )
                val q = query.trim()
                if (q.isNotBlank()) {
                    val hits = remember(q, batterLeaders, pitcherLeaders) {
                        (batterLeaders + pitcherLeaders)
                            .filter { it.name.contains(q, ignoreCase = true) }
                            .distinctBy { it.playerCode.ifBlank { it.name } }
                            .take(12)
                    }
                    Spacer(Modifier.height(8.dp))
                    if (hits.isEmpty()) {
                        Text("검색 결과가 없습니다.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        hits.forEach { p ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { onLeaderClick(p) }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    p.name,
                                    modifier = Modifier.weight(1f),
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    p.team.ifBlank { "—" },
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.width(8.dp))
                                val isFavorite = p.playerCode in favoriteCodes
                                IconButton(onClick = { onToggleFavorite(p) }, enabled = p.playerCode.isNotBlank()) {
                                    Icon(
                                        imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.Star,
                                        contentDescription = if (isFavorite) "${p.name} 즐겨찾기 해제" else "${p.name} 즐겨찾기 추가",
                                        tint = if (isFavorite) LotteGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            race?.let { summary ->
                item {
                    RaceStatusCard(
                        summary = summary,
                        onShare = {
                            ScoreShare.shareText(context, "집관 레이스", shareRaceText(summary))
                        },
                    )
                }
                val homeLeft = summary.remainingOpponents.sumOf { it.home }
                val awayLeft = summary.remainingOpponents.sumOf { it.away }
                if (homeLeft + awayLeft > 0 || summary.remainingOpponents.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = "잔여 상대",
                            subtitle = buildString {
                                if (homeLeft > 0) append("홈 $homeLeft")
                                if (homeLeft > 0 && awayLeft > 0) append(" · ")
                                if (awayLeft > 0) append("원정 $awayLeft")
                            },
                        )
                    }
                    item {
                        SectionCard {
                            RemainingOpponentsGrid(summary.remainingOpponents)
                        }
                    }
                }
                if (summary.upcomingGames.isNotEmpty()) {
                    item {
                        val first = summary.upcomingGames.first()
                        val last = summary.upcomingGames.last()
                        SectionHeader(
                            title = "다음 ${summary.upcomingGames.size}경기",
                            subtitle = if (first.gameDate == last.gameDate) {
                                formatMdDate(first.gameDate)
                            } else {
                                "${formatMdDate(first.gameDate)} ~ ${formatMdDate(last.gameDate)}"
                            },
                        )
                    }
                    item {
                        SectionCard(padding = 8.dp) {
                            UpcomingGamesList(summary.upcomingGames, focusCode)
                        }
                    }
                }
            }

            // ── 섹션 1: 롯데 시즌 트렌드 ──
            if (teamCard != null && (teamCard.currentRank > 0 || teamCard.rankHistory.isNotEmpty() || teamCard.streak.isNotBlank())) {
                item {
                    SectionHeader(
                        title = "$focusName 시즌 트렌드",
                        subtitle = "순위 변동 · 주간 타율 · 주간 방어율",
                    )
                }
                item {
                    KeuboStyleCharts(teamCard)
                }
            }

            // ── 섹션 2: 선수 타이틀 ──
            item {
                SectionHeader(
                    title = "선수 타이틀",
                    subtitle = "리그 타자 · 투수 순위",
                )
            }
            item {
                SectionCard(modifier = Modifier.clickable(onClick = onOpenLeaders)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("타이틀 순위", fontWeight = FontWeight.Bold)
                            Text(
                                "타자 · 투수",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            "전체 보기 ›",
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            // ── 섹션 3: KBO 순위표 ──
            if (standings.isNotEmpty()) stickyHeader {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.background,
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp,
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp, bottom = 6.dp),
                    ) {
                        SectionHeader(
                            title = "KBO 순위표",
                            subtitle = "게임차 = ${baseTeam?.teamName ?: focusName} 기준 · 탭으로 기준팀 변경",
                        )
                        if (lotteStanding != null) {
                            Spacer(Modifier.height(6.dp))
                            StandingRow(
                                t = lotteStanding,
                                base = baseTeam,
                                isBase = lotteStanding.teamId == baseTeamId,
                                isLotte = true,
                                compact = true,
                                scroll = tableScroll,
                                onClick = { selectedBaseTeamId = lotteStanding.teamId },
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        ScrollableTable(tableScroll) { Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp)) {
                            Text(
                                "순위",
                                Modifier.weight(StandingCol.rank),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "팀",
                                Modifier.weight(StandingCol.team),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "경기",
                                Modifier.weight(StandingCol.games),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "승-무-패",
                                Modifier.weight(StandingCol.record),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "연속",
                                Modifier.weight(StandingCol.streak),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "승률",
                                Modifier.weight(StandingCol.wra),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "게임차",
                                Modifier.weight(StandingCol.gb),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold,
                            )
                        } }
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                    }
                }
            }

            if (standings.isEmpty()) {
                item {
                    SectionHeader(title = "KBO 순위표", subtitle = "")
                    when (loadPhase) {
                        GameLoadPhase.IDLE, GameLoadPhase.LOADING -> {
                            Box(Modifier.fillMaxWidth().padding(vertical = 20.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        GameLoadPhase.FAILED -> EmptyRetry(message = "순위 데이터를 불러오지 못했습니다.", onRetry = onRefresh)
                        GameLoadPhase.READY -> EmptyRetry(message = "표시할 순위 데이터가 없습니다.", onRetry = onRefresh)
                    }
                }
            } else {
                if (loadPhase == GameLoadPhase.FAILED) {
                    item(key = "standings-update-failed") {
                        EmptyRetry(message = "최신 순위를 불러오지 못해 이전 순위를 표시합니다.", onRetry = onRefresh)
                    }
                }
                itemsIndexed(standings, key = { _, t -> t.teamId }) { index, t ->
                    Column {
                        // 5–6위 사이 포스트시즌 컷
                        if (index == 5) {
                            PostseasonCutLine()
                            Spacer(Modifier.height(6.dp))
                        }
                        StandingRow(
                            t = t,
                            base = baseTeam,
                            isBase = t.teamId == baseTeamId,
                            isLotte = t.teamId.equals(focusCode, true),
                            scroll = tableScroll,
                            onClick = { selectedBaseTeamId = t.teamId },
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun SectionHeader(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            title.uppercase(),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (subtitle.isNotBlank()) {
            Text(
                subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun PostseasonCutLine() {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
        )
        Text(
            "포스트시즌 컷",
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
        )
    }
}

@Composable
private fun KeuboStyleCharts(teamCard: LotteTeamCard) {
    val primary = MaterialTheme.colorScheme.primary
    val rankValues = teamCard.rankHistory.map { it.rank.toDouble() }
    val battingValues = teamCard.weeklyBatting.map { it.value }
    val pitchingValues = teamCard.weeklyPitching.map { it.value }
    val lastAvg = teamCard.weeklyBatting.lastOrNull()?.value
    val lastEra = teamCard.weeklyPitching.lastOrNull()?.value
    val avgText = lastAvg?.let { String.format(Locale.US, ".%03d", ((it % 1) * 1000).toInt()) }
    val eraText = lastEra?.let { String.format(Locale.US, "%.2f", it) }

    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SectionCard(modifier = Modifier.weight(1.15f), padding = 8.dp) {
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "시즌 순위 변동",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                    )
                    if (teamCard.currentRank > 0) {
                        Text(
                            "${teamCard.currentRank}위",
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = primary,
                        )
                    }
                }
                if (teamCard.streak.isNotBlank()) {
                    Text(
                        teamCard.streak,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(4.dp))
                if (rankValues.size >= 2) {
                    SparklineChart(
                        values = rankValues,
                        invertY = true,
                        yMin = 1.0,
                        yMax = 10.0,
                        lineColor = primary,
                        height = 104.dp,
                        strokeWidth = 2f,
                    )
                } else {
                    Text("데이터 준비 중", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                }
            }
        }
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CompactSparkCard(
                title = "주간 팀 타율",
                value = avgText,
                rank = teamCard.weeklyBattingRank?.let { "${it}위" },
                values = battingValues,
                lineColor = LotteGold,
            )
            CompactSparkCard(
                title = "주간 팀 방어율",
                value = eraText,
                rank = teamCard.weeklyPitchingRank?.let { "${it}위" },
                values = pitchingValues,
                lineColor = primary,
            )
        }
    }
}

@Composable
private fun CompactSparkCard(
    title: String,
    value: String?,
    rank: String?,
    values: List<Double>,
    lineColor: Color,
) {
    SectionCard(padding = 8.dp) {
        Column {
            Text(
                buildString {
                    append(title)
                    if (!value.isNullOrBlank()) append(" $value")
                    if (!rank.isNullOrBlank()) append(" ($rank)")
                },
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                maxLines = 1,
            )
            Spacer(Modifier.height(4.dp))
            if (values.size >= 2) {
                SparklineChart(
                    values = values,
                    lineColor = lineColor,
                    height = 40.dp,
                    strokeWidth = 1.8f,
                    fillAlpha = 0.06f,
                )
            } else {
                Text("데이터 준비 중", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
            }
        }
    }
}

private val HomeBlue = Color(0xFF2F6FED)
private val AwayRed = Color(0xFFE23B3B)

@Composable
private fun RaceStatusCard(summary: RaceSummary, onShare: () -> Unit) {
    val formLine = summary.lines.firstOrNull { it.startsWith("최근") }.orEmpty()
    val raceLines = summary.lines.filterNot {
        it.startsWith("최근") || it.startsWith("잔여 홈")
    }
    SectionCard {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    summary.headline,
                    modifier = Modifier.weight(1f),
                    fontWeight = FontWeight.Bold,
                    color = LotteRed,
                )
                Text(
                    "공유",
                    modifier = Modifier.clickable(onClick = onShare),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (formLine.isNotBlank()) {
                RecentFormLine(formLine)
            }
            raceLines.forEach { line ->
                Text(
                    line,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun RecentFormLine(line: String) {
    val marks = line.substringAfter("경기 ").trim()
    val label = line.substringBefore("경기 ").trim() + "경기"
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            marks.forEach { ch ->
                val color = when (ch) {
                    '승' -> WinGreen
                    '패' -> LoseRed
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Text("$ch", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = color)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RemainingOpponentsGrid(opponents: List<RemainingOpponent>) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        opponents.forEach { opp ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
            ) {
                Row(
                    Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TeamLogo(teamLogoUrl(opp.code), size = 22)
                    Text(opp.name.ifBlank { opp.code }, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text(
                        "${opp.games}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun UpcomingGamesList(games: List<MiniGame>, myTeamCode: String = LOTTE_TEAM_CODE) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        games.forEachIndexed { index, g ->
            UpcomingGameRow(g, myTeamCode)
            if (index < games.lastIndex) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                )
            }
        }
    }
}

@Composable
private fun UpcomingGameRow(g: MiniGame, myTeamCode: String = LOTTE_TEAM_CODE) {
    val home = g.isTeamHome(myTeamCode) == true
    val oppCode = (if (home) g.awayTeamCode else g.homeTeamCode).ifBlank {
        if (home) g.awayName else g.homeName
    }
    val oppName = teamCodeToName(oppCode).ifBlank { if (home) g.awayName else g.homeName }
    val time = g.startTime.trim()
    val stadium = g.stadium.trim().ifBlank { if (home) teamHomeStadiumName(myTeamCode) else "" }
    val haColor = if (home) HomeBlue else AwayRed
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TeamLogo(teamLogoUrl(oppCode), size = 32)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    buildString {
                        append(formatMdDate(g.gameDate))
                        if (time.isNotBlank()) {
                            append("  ")
                            append(time)
                        }
                        if (g.doubleHeaderNo > 0) append("  DH${g.doubleHeaderNo}")
                    },
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                )
                Text(oppName, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
            if (stadium.isNotBlank()) {
                Text(stadium, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = haColor.copy(alpha = 0.12f),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Text(
                if (home) "홈" else "원정",
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = haColor,
            )
        }
    }
}

private object StandingCol {
    const val rank = 0.09f
    const val team = 0.22f
    const val games = 0.10f
    const val record = 0.17f
    const val streak = 0.11f
    const val wra = 0.14f
    const val gb = 0.17f
}

private fun gamesBehindVsBase(team: TeamStanding, base: TeamStanding?): Double? {
    if (base == null) return null
    if (team.teamId == base.teamId) return 0.0
    return ((team.win - team.lose) - (base.win - base.lose)) / 2.0
}

private fun formatGb(gb: Double?): String {
    if (gb == null) return "-"
    if (abs(gb) < 0.05) return "-"
    val absStr = if (gb % 1.0 == 0.0) {
        abs(gb).toInt().toString()
    } else {
        String.format(Locale.US, "%.1f", abs(gb))
    }
    return if (gb > 0) "+$absStr" else "-$absStr"
}

/** 열 비율 표라 큰 글자에서는 폭을 글자 배율만큼 넓히고 가로 스크롤한다(보통 크기에서는 화면 폭 그대로). */
@Composable
private fun ScrollableTable(scroll: androidx.compose.foundation.ScrollState, content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.BoxWithConstraints {
        val need = (340 * LocalDensity.current.fontScale).dp // 실기: 1.15배는 화면 폭에 들어가고 2.0배는 이 폭이어야 안 쪼개진다
        val w = if (need > maxWidth) need else maxWidth
        Box(Modifier.horizontalScroll(scroll)) { Box(Modifier.width(w)) { content() } }
    }
}

@Composable
private fun StandingRow(
    t: TeamStanding,
    base: TeamStanding?,
    isBase: Boolean,
    onClick: () -> Unit,
    isLotte: Boolean = false,
    compact: Boolean = false,
    scroll: androidx.compose.foundation.ScrollState,
) = ScrollableTable(scroll) { StandingRowBody(t, base, isBase, onClick, isLotte, compact) }

@Composable
private fun StandingRowBody(
    t: TeamStanding,
    base: TeamStanding?,
    isBase: Boolean,
    onClick: () -> Unit,
    isLotte: Boolean = false,
    compact: Boolean = false,
) {
    val gb = gamesBehindVsBase(t, base)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (compact) Modifier.clickable(role = Role.Button, onClick = onClick)
                else Modifier.selectable(selected = isBase, role = Role.RadioButton, onClick = onClick),
            ),
        shape = RoundedCornerShape(if (compact) 12.dp else 14.dp),
        color = if (isBase) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = if (compact) 8.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val textColor = if (isLotte) LotteRed else MaterialTheme.colorScheme.onSurface
            val weight = when {
                isBase || isLotte -> FontWeight.Bold
                else -> FontWeight.Medium
            }
            Text(
                "${t.ranking}",
                Modifier.weight(StandingCol.rank),
                color = textColor,
                fontWeight = FontWeight.Black,
                fontSize = 14.sp,
            )
            Row(Modifier.weight(StandingCol.team), verticalAlignment = Alignment.CenterVertically) {
                TeamLogo(teamLogoUrl(t.teamId), size = if (compact) 22 else 26)
                Spacer(Modifier.width(6.dp))
                Text(
                    t.teamName,
                    modifier = Modifier.weight(1f),
                    color = textColor,
                    fontWeight = weight,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                "${t.gameCount}",
                Modifier.weight(StandingCol.games),
                color = textColor,
                fontWeight = weight,
                fontSize = 12.sp,
            )
            Text(
                "${t.win}-${t.draw}-${t.lose}",
                Modifier.weight(StandingCol.record),
                color = textColor,
                fontWeight = weight,
                fontSize = 12.sp,
            )
            val streak = formatStandingStreak(t.streak)
            Text(
                streak,
                Modifier.weight(StandingCol.streak),
                color = when {
                    streak.endsWith("승") -> WinGreen
                    streak.endsWith("패") -> LoseRed
                    else -> textColor
                },
                fontWeight = weight,
                fontSize = 12.sp,
            )
            Text(
                String.format(Locale.US, "%.3f", t.wra),
                Modifier.weight(StandingCol.wra),
                color = textColor,
                fontWeight = weight,
                fontSize = 12.sp,
            )
            Text(
                formatGb(gb),
                Modifier.weight(StandingCol.gb),
                color = textColor,
                fontWeight = weight,
                fontSize = 12.sp,
            )
        }
    }
}
