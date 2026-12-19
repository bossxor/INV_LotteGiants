package com.bossxor.lottegiants.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bossxor.lottegiants.domain.PlayerDetail
import com.bossxor.lottegiants.data.playerAge
import com.bossxor.lottegiants.data.playerBirthDate
import androidx.compose.ui.platform.LocalUriHandler
import com.bossxor.lottegiants.domain.playerPhotoCandidates
import com.bossxor.lottegiants.ui.LotteGold
import com.bossxor.lottegiants.ui.components.HotColdZoneChart

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerDetailSheet(
    detail: PlayerDetail?,
    loading: Boolean,
    isFavorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        when {
            loading && detail == null -> {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
            detail == null -> {
                Text(
                    "선수 정보를 불러오지 못했습니다.",
                    modifier = Modifier.padding(24.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> PlayerDetailContent(detail, isFavorite, onToggleFavorite)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun PlayerDetailContent(
    d: PlayerDetail,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PlayerFace(d)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                if (d.backNumber.isNotBlank()) {
                    Text("No.${d.backNumber}", color = LotteGold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                Text(d.name, fontWeight = FontWeight.Black, fontSize = 22.sp)
                val meta = listOfNotNull(
                    d.position.takeIf { it.isNotBlank() },
                    d.hitType.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(meta, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                }
            }
            if (d.playerCode.isNotBlank()) {
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.Star,
                        contentDescription = "즐겨찾기",
                        tint = if (isFavorite) LotteGold else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        val phys = buildList {
            if (d.heightCm.isNotBlank()) add("${formatMeasurement(d.heightCm)}cm")
            if (d.weightKg.isNotBlank()) add("${formatMeasurement(d.weightKg)}kg")
        }
        if (phys.isNotEmpty()) {
            Text(phys.joinToString("  ·  "), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
        }

        if (d.birth.isNotBlank()) {
            Text("생년월일 ${formatBirth(d.birth)}" +
                (playerAge(d.birth)?.let { " · 만 ${it}세" } ?: ""), fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
        }
        if (d.education.isNotEmpty()) {
            Text("학력사항", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            Text(d.education.joinToString(" → "), fontSize = 13.sp)
            Spacer(Modifier.height(14.dp))
        }
        if (d.careers.isNotEmpty()) {
            Text("경력사항", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            d.careers.forEach { career ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (career.period.isNotBlank()) Text(career.period, fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    Text(career.team, fontSize = 13.sp, modifier = Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        if (d.profileUrl.isNotBlank()) {
            val uriHandler = LocalUriHandler.current
            Text("프로필 출처 보기", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { uriHandler.openUri(d.profileUrl) })
            Spacer(Modifier.height(16.dp))
        }

        if (d.todayLine.isNotBlank()) {
            StatBox("오늘", d.todayLine)
            Spacer(Modifier.height(8.dp))
        }

        Text("시즌 성적", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        if (d.isPitcher) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatBox("ERA", d.pitcherEra.ifBlank { "-" }, Modifier.weight(1f))
                StatBox("승-패", "${d.pitcherWins.seasonCount()}-${d.pitcherLosses.seasonCount()}", Modifier.weight(1f))
                StatBox("이닝", d.pitcherInn.ifBlank { "-" }, Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatBox("탈삼진", d.pitcherSo.seasonCount(), Modifier.weight(1f))
                StatBox("세이브", d.pitcherSaves.seasonCount(), Modifier.weight(1f))
                StatBox("홀드", d.pitcherHolds.seasonCount(), Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatBox("WHIP", d.pitcherWhip.ifBlank { "-" }, Modifier.weight(1f))
                StatBox("경기", d.seasonGames.seasonCount(), Modifier.weight(1f))
                Spacer(Modifier.weight(1f))
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatBox("타율", d.seasonAvg.ifBlank { "-" }, Modifier.weight(1f))
                StatBox("안타", d.seasonHits.seasonCount(), Modifier.weight(1f))
                StatBox("홈런", d.seasonHr.seasonCount(), Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatBox("타점", d.seasonRbi.seasonCount(), Modifier.weight(1f))
                StatBox("출루", d.seasonObp.ifBlank { "-" }, Modifier.weight(1f))
                StatBox("장타", d.seasonSlg.ifBlank { "-" }, Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatBox("OPS", d.seasonOps.ifBlank { "-" }, Modifier.weight(1f))
                StatBox("도루", d.seasonSb.seasonCount(), Modifier.weight(1f))
                StatBox("경기", d.seasonGames.seasonCount(), Modifier.weight(1f))
            }
            if ((d.seasonAb ?: 0) > 0) {
                Spacer(Modifier.height(8.dp))
                Text("타수 ${d.seasonAb}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (d.hotCold.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Text("핫/콜드 존", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                HotColdZoneChart(d.hotCold)
            }
        }
    }
}

@Composable
private fun PlayerFace(d: PlayerDetail) {
    val urls = remember(d.playerCode, d.photoUrl) {
        buildList {
            if (d.photoUrl.isNotBlank()) add(d.photoUrl)
            addAll(playerPhotoCandidates(d.playerCode).filter { it != d.photoUrl })
        }.distinct()
    }
    var idx by remember(d.playerCode, d.photoUrl) { mutableIntStateOf(0) }
    Box(
        Modifier
            .size(72.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        val url = urls.getOrNull(idx)
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = d.name,
                modifier = Modifier.size(72.dp),
                onError = { idx++ },
            )
        } else {
            Text(
                d.name.take(1).ifBlank { "?" },
                fontWeight = FontWeight.Black,
                fontSize = 22.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StatBox(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(2.dp))
        Text(value, fontWeight = FontWeight.Black, fontSize = 16.sp)
    }
}

private fun formatBirth(raw: String): String {
    return playerBirthDate(raw)?.format(java.time.format.DateTimeFormatter.ofPattern("yyyy.MM.dd")) ?: raw
}

private fun formatMeasurement(raw: String): String = raw.toBigDecimalOrNull()?.stripTrailingZeros()?.toPlainString() ?: raw

private fun Int?.seasonCount(): String = this?.toString() ?: "—"
