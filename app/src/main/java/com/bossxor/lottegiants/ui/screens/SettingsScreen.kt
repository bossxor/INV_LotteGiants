package com.bossxor.lottegiants.ui.screens

import android.app.AlarmManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.activity.compose.LocalActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bossxor.lottegiants.BuildConfig
import com.bossxor.lottegiants.data.GiantsRepository
import com.bossxor.lottegiants.data.NotificationType
import com.bossxor.lottegiants.data.TeamSwitcher
import com.bossxor.lottegiants.data.descriptionFor
import com.bossxor.lottegiants.domain.AlertPreset
import com.bossxor.lottegiants.domain.KBO_TEAMS
import com.bossxor.lottegiants.domain.LOTTE_TEAM_CODE
import com.bossxor.lottegiants.domain.teamCodeToName
import com.bossxor.lottegiants.domain.teamFullName
import com.bossxor.lottegiants.domain.teamHomeLabel
import com.bossxor.lottegiants.domain.teamLogoUrl
import com.bossxor.lottegiants.domain.LIVE_LEAD_MINUTE_OPTIONS
import com.bossxor.lottegiants.domain.LiveDisplayMode
import com.bossxor.lottegiants.domain.ThemeMode
import com.bossxor.lottegiants.domain.liveLeadChipLabel
import com.bossxor.lottegiants.domain.liveLeadLabel
import com.bossxor.lottegiants.live.AlertWatchService
import com.bossxor.lottegiants.live.CrashGuard
import com.bossxor.lottegiants.live.LiveScoreService
import com.bossxor.lottegiants.live.NotificationHelper
import com.bossxor.lottegiants.live.NowBarPreview
import com.bossxor.lottegiants.widget.WidgetUpdater
import com.bossxor.lottegiants.ui.LoseRed
import com.bossxor.lottegiants.ui.LotteRed
import com.bossxor.lottegiants.ui.components.ScreenTitle
import com.bossxor.lottegiants.ui.components.SectionCard
import com.bossxor.lottegiants.ui.components.TeamLogo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_SETTINGS_BACKUP_BYTES = 2 * 1024 * 1024
private class SettingsBackupTooLarge : java.io.IOException()

/** Keep the decoded backup out of the saved-state Bundle; backups may be up to 2 MiB. */
internal class SettingsRestorePreviewState : ViewModel() {
    var pendingRestore by mutableStateOf<com.bossxor.lottegiants.data.UserSettingsBackupPreview?>(null)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    onCheckUpdate: (() -> Unit)? = null,
    checkingUpdate: Boolean = false,
) {
    val context = LocalContext.current
    val store = GiantsRepository.get(context).store
    val scope = rememberCoroutineScope()
    val activity = LocalActivity.current
    val restorePreview = viewModel<SettingsRestorePreviewState>()
    DisposableEffect(activity, restorePreview) {
        onDispose {
            if (activity?.isChangingConfigurations != true) restorePreview.pendingRestore = null
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        ScreenTitle("설정", "테마 · 알림 · 업데이트")

        val myTeam by store.myTeamCodeFlow.collectAsStateWithLifecycle(initialValue = LOTTE_TEAM_CODE)
        var pickTeam by remember { mutableStateOf(false) }
        var confirmTeam by remember { mutableStateOf<String?>(null) }
        var switchingTeam by remember { mutableStateOf(false) }
        var teamChangeError by remember { mutableStateOf<String?>(null) }

        Spacer(Modifier.height(20.dp))
        Text("내 팀", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        SectionCard {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TeamLogo(teamLogoUrl(myTeam), size = 40)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(teamFullName(myTeam), fontWeight = FontWeight.Bold)
                    Text(
                        teamHomeLabel(myTeam),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Button(
                    onClick = { pickTeam = true },
                    shape = RoundedCornerShape(12.dp),
                ) { Text("변경") }
            }
        }
        if (pickTeam) {
            AlertDialog(
                onDismissRequest = { pickTeam = false },
                title = { Text("내 팀", fontWeight = FontWeight.Bold) },
                text = {
                    Column(
                        Modifier
                            .verticalScroll(rememberScrollState())
                            .selectableGroup(),
                    ) {
                        KBO_TEAMS.forEach { team ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .selectable(selected = team.code == myTeam, role = Role.RadioButton) {
                                        pickTeam = false
                                        if (team.code != myTeam) {
                                            teamChangeError = null
                                            confirmTeam = team.code
                                        }
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TeamLogo(teamLogoUrl(team.code), size = 32)
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    teamFullName(team.code),
                                    modifier = Modifier.weight(1f),
                                    fontWeight = if (team.code == myTeam) FontWeight.Bold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { pickTeam = false }) { Text("닫기") }
                },
            )
        }
        confirmTeam?.let { code ->
            AlertDialog(
                onDismissRequest = { if (!switchingTeam) confirmTeam = null },
                title = { Text("팀을 바꿀까요?", fontWeight = FontWeight.Bold) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Text(
                            "${teamFullName(code)}로 바꿉니다.\n" +
                                "스냅샷·알림·위젯·홈 아이콘이 이 팀을 따라갑니다.\n" +
                                "즐겨찾기 선수는 그대로 두므로, 다른 팀 선수가 남아 있을 수 있습니다.",
                        )
                        teamChangeError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = !switchingTeam,
                        onClick = {
                            switchingTeam = true
                            scope.launch {
                                try {
                                    teamChangeError = null
                                    TeamSwitcher.switchTeam(context, code)
                                    confirmTeam = null
                                } catch (e: kotlinx.coroutines.CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    teamChangeError = if (store.myTeamCode() == code) {
                                        "팀은 변경됐지만 갱신하지 못했습니다. 다시 시도해 주세요."
                                    } else {
                                        "팀 변경을 저장하지 못했습니다. 다시 시도해 주세요."
                                    }
                                } finally {
                                    switchingTeam = false
                                }
                            }
                        },
                    ) { Text(if (switchingTeam) "변경 중…" else "변경") }
                },
                dismissButton = {
                    TextButton(
                        enabled = !switchingTeam,
                        onClick = { confirmTeam = null },
                    ) { Text("취소") }
                },
            )
        }

        Spacer(Modifier.height(20.dp))
        Text("화면 테마", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        var pickedTheme by remember { mutableStateOf(themeMode) }
        LaunchedEffect(themeMode) { pickedTheme = themeMode }
        SectionCard {
            Column {
                Text(
                    "라이트 · 다크 · 시스템 중 선택",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ThemeOption(
                        selected = pickedTheme == ThemeMode.LIGHT,
                        label = "라이트",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            pickedTheme = ThemeMode.LIGHT
                            onThemeModeChange(ThemeMode.LIGHT)
                        },
                    )
                    ThemeOption(
                        selected = pickedTheme == ThemeMode.DARK,
                        label = "다크",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            pickedTheme = ThemeMode.DARK
                            onThemeModeChange(ThemeMode.DARK)
                        },
                    )
                    ThemeOption(
                        selected = pickedTheme == ThemeMode.SYSTEM,
                        label = "시스템",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            pickedTheme = ThemeMode.SYSTEM
                            onThemeModeChange(ThemeMode.SYSTEM)
                        },
                    )
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        Text("알림", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            "전체를 꺼도 아래 종류·프리셋은 그대로입니다. 다시 켜면 그 설정대로 갑니다.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
        )
        Spacer(Modifier.height(8.dp))
        val alertsMaster by store.alertsMasterEnabledFlow.collectAsStateWithLifecycle(initialValue = true)
        val liveOnly by store.alertsLiveOnlyFlow.collectAsStateWithLifecycle(initialValue = false)
        SectionCard {
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("알림", fontWeight = FontWeight.SemiBold)
                        Text(
                            if (alertsMaster) "이벤트·라이브 바·감시 알림을 보냅니다" else "종류 설정은 유지, 알림만 멈춤",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AppSwitch(
                        checked = alertsMaster,
                        onCheckedChange = { on ->
                            scope.launch {
                                store.setAlertsMasterEnabled(on)
                                if (on) {
                                    if (store.isLiveScoreEnabled()) {
                                        NotificationHelper.refreshLiveNotificationIfNeeded(context)
                                    }
                                    AlertWatchService.startIfNeeded(context)
                                } else {
                                    LiveScoreService.stop(context)
                                    NotificationHelper.cancelLive(context)
                                    AlertWatchService.stop(context)
                                }
                            }
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        SectionCard {
            Column {
                Text("프리셋", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AlertPreset.entries.forEach { preset ->
                        ModeChip(preset.label, null) {
                            scope.launch { store.applyAlertPreset(preset) }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("경기 중에만", fontWeight = FontWeight.SemiBold)
                        Text(
                            "라인업·등말소·취소·경기 30분 전은 예외",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AppSwitch(
                        checked = liveOnly,
                        onCheckedChange = { on -> scope.launch { store.setAlertsLiveOnly(on) } },
                    )
                }
                Spacer(Modifier.height(12.dp))
                val vibrateOn by store.alertVibrateFlow.collectAsStateWithLifecycle(initialValue = true)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("득점·역전 진동", fontWeight = FontWeight.SemiBold)
                        Text(
                            "꺼도 소리는 나고, 진동만 끕니다",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AppSwitch(
                        checked = vibrateOn,
                        onCheckedChange = { on -> scope.launch { store.setAlertVibrate(on) } },
                    )
                }
                Spacer(Modifier.height(12.dp))
                val chanceAtBat by store.chanceAtBatChangeFlow.collectAsStateWithLifecycle(initialValue = true)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("득점권 타석이 바뀌면 알림", fontWeight = FontWeight.SemiBold)
                        Text(
                            "주자 상황이 같아도 타자가 바뀌면 득점권 알림",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AppSwitch(
                        checked = chanceAtBat,
                        onCheckedChange = { on -> scope.launch { store.setChanceAtBatChange(on) } },
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))

        val alertHistory by store.alertHistoryFlow.collectAsStateWithLifecycle(initialValue = emptyList())
        val todayStart = remember {
            java.time.ZonedDateTime.now(com.bossxor.lottegiants.domain.KBO_ZONE)
                .toLocalDate().atStartOfDay(com.bossxor.lottegiants.domain.KBO_ZONE)
                .toInstant().toEpochMilli()
        }
        val todayAlerts = remember(alertHistory, todayStart) {
            alertHistory.filter { it.millis >= todayStart }
        }
        Text("오늘 알림", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        SectionCard {
            // SectionCard는 Box라 형제 Composable이 겹친다. Column으로 쌓는다.
            Column(Modifier.fillMaxWidth()) {
                if (todayAlerts.isEmpty()) {
                    Text(
                        "오늘 보낸 알림이 없습니다",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    todayAlerts.forEachIndexed { i, item ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            Text(
                                item.title,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (item.text.isNotBlank()) {
                                Text(
                                    item.text,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (i < todayAlerts.lastIndex) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(MaterialTheme.colorScheme.outlineVariant),
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))

        SectionCard {
            Column {
                NotificationType.entries.forEachIndexed { i, type ->
                    val enabled by store.notificationEnabledFlow(type).collectAsStateWithLifecycle(initialValue = true)
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(type.label, fontWeight = FontWeight.SemiBold)
                            Text(type.descriptionFor(teamCodeToName(myTeam)), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        AppSwitch(
                            checked = enabled,
                            onCheckedChange = { on ->
                                scope.launch { store.setNotificationEnabled(type, on) }
                            },
                        )
                    }
                    if (i < NotificationType.entries.lastIndex) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        Text("실시간 스코어 표시", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            "라이브 바는 Now Bar(잠금화면·상태바 칩)에 점수를 올리고, 끝나면 스코어카드로 바꿉니다. 상세·점수만은 알림 서랍 스코어카드입니다.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
        )
        Spacer(Modifier.height(8.dp))
        val liveEnabled by store.liveScoreEnabledFlow.collectAsStateWithLifecycle(initialValue = true)
        val liveMode by store.liveDisplayModeFlow.collectAsStateWithLifecycle(initialValue = LiveDisplayMode.FULL)
        var resharingLive by remember { mutableStateOf(false) }
        val notificationLifecycle = LocalLifecycleOwner.current.lifecycle
        var notifEnabled by remember(context) {
            mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled())
        }
        fun exactAlarmAllowed(): Boolean = Build.VERSION.SDK_INT < 31 ||
            context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true
        var exactOk by remember(context) { mutableStateOf(exactAlarmAllowed()) }
        val showNowBarStatus = liveMode == LiveDisplayMode.LOCK_NOW
        var nowBarStatus by remember(context, showNowBarStatus) {
            mutableStateOf(if (showNowBarStatus) NotificationHelper.nowBarStatus(context) else null)
        }
        DisposableEffect(notificationLifecycle, context, showNowBarStatus) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    notifEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
                    exactOk = exactAlarmAllowed()
                    if (showNowBarStatus) nowBarStatus = NotificationHelper.nowBarStatus(context)
                }
            }
            notificationLifecycle.addObserver(observer)
            onDispose { notificationLifecycle.removeObserver(observer) }
        }
        SectionCard {
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("실시간 스코어", fontWeight = FontWeight.SemiBold)
                        Text("끄면 실시간 스코어 알림을 숨깁니다", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    AppSwitch(
                        checked = liveEnabled,
                        onCheckedChange = { on ->
                            scope.launch {
                                store.setLiveScoreEnabled(on)
                                if (on) {
                                    NotificationHelper.refreshLiveNotificationIfNeeded(context)
                                } else {
                                    store.setLiveNotificationPinned(false)
                                    LiveScoreService.stop(context)
                                    NotificationHelper.cancelLive(context)
                                }
                            }
                        },
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text("표시 모드", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ModeChip("라이브 바", liveMode == LiveDisplayMode.LOCK_NOW) {
                        scope.launch {
                            store.setLiveDisplayMode(LiveDisplayMode.LOCK_NOW)
                            if (store.isLiveScoreEnabled()) {
                                NotificationHelper.refreshLiveNotificationIfNeeded(context)
                            }
                        }
                    }
                    ModeChip("상세 알림", liveMode == LiveDisplayMode.FULL) {
                        scope.launch {
                            store.setLiveDisplayMode(LiveDisplayMode.FULL)
                            if (store.isLiveScoreEnabled()) {
                                NotificationHelper.refreshLiveNotificationIfNeeded(context)
                            }
                        }
                    }
                    ModeChip("점수만", liveMode == LiveDisplayMode.STATUS_SCORE) {
                        scope.launch {
                            store.setLiveDisplayMode(LiveDisplayMode.STATUS_SCORE)
                            if (store.isLiveScoreEnabled()) {
                                NotificationHelper.refreshLiveNotificationIfNeeded(context)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    when (liveMode) {
                        LiveDisplayMode.LOCK_NOW ->
                            "Now Bar 라이브 알림. 로고·점수·이닝 한 줄 알약 + 카드(경기 전 선발·순위·승률, 경기 중 루상·아웃·투수·타자·이닝별 점수, 경기 후 결과·다음 경기)."
                        LiveDisplayMode.FULL ->
                            "팀 로고·점수 카드. 하단에 양 팀 승리 예측 게이지. 경기 전에는 시각·선발·구장, 중에는 루상·투수·타자, 끝나면 승·패."
                        LiveDisplayMode.STATUS_SCORE ->
                            "로고와 점수만 있는 카드."
                    },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                nowBarStatus?.let { nowBar ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        NotificationHelper.nowBarStatusLabel(nowBar),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("미리보기 (잠시 뒤 실제 알림으로 돌아갑니다)", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ModeChip("경기 전", null) { scope.launch { NowBarPreview.post(context, NowBarPreview.State.BEFORE) } }
                        ModeChip("경기 중", null) { scope.launch { NowBarPreview.post(context, NowBarPreview.State.LIVE) } }
                        ModeChip("경기 후", null) { scope.launch { NowBarPreview.post(context, NowBarPreview.State.ENDED) } }
                    }
                    if (nowBar.apiOk && !nowBar.canPost) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "개발자 옵션 열기",
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { NotificationHelper.openNowBarSettings(context) }
                                .padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                val liveLead by store.liveLeadMinutesFlow.collectAsStateWithLifecycle(initialValue = 120)
                Text("알림 표시 시작", fontWeight = FontWeight.SemiBold)
                Text(
                    "경기 시작 ${liveLeadLabel(liveLead)}부터 · 30분~4시간",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    modifier = Modifier.selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LIVE_LEAD_MINUTE_OPTIONS.forEach { mins ->
                        ModeChip(
                            label = liveLeadChipLabel(mins),
                            selected = liveLead == mins,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            scope.launch {
                                store.setLiveLeadMinutes(mins)
                                if (store.isLiveScoreEnabled()) {
                                    NotificationHelper.refreshLiveNotificationIfNeeded(context)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                val canReshow = alertsMaster && liveEnabled && notifEnabled
                Button(
                    enabled = canReshow && !resharingLive,
                    onClick = {
                        if (!canReshow || resharingLive) return@Button
                        resharingLive = true
                        scope.launch {
                            try {
                                val message = when (LiveScoreService.reshow(context)) {
                                    LiveScoreService.ReshowResult.DISPLAYED -> "실시간 스코어 알림을 표시했습니다"
                                    LiveScoreService.ReshowResult.DISABLED -> "알림 설정을 켠 뒤 다시 시도해 주세요."
                                    LiveScoreService.ReshowResult.NO_GAME -> "표시할 경기가 없습니다"
                                    LiveScoreService.ReshowResult.FAILED -> "알림을 표시하지 못했습니다. 다시 시도해 주세요."
                                }
                                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                            } finally {
                                resharingLive = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        if (resharingLive) "실시간 스코어 알림 확인 중…" else "실시간 스코어 알림 다시 표시",
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (!canReshow) {
                    Text("전체 알림, 실시간 스코어, 시스템 알림을 모두 켜야 사용할 수 있습니다.")
                }
                if (!notifEnabled) {
                    Spacer(Modifier.height(10.dp))
                    Text("시스템 알림이 꺼져 있습니다.", color = LoseRed, fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = {
                            val intent = Intent().apply {
                                if (Build.VERSION.SDK_INT >= 26) {
                                    action = Settings.ACTION_APP_NOTIFICATION_SETTINGS
                                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                } else {
                                    action = Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                                    data = Uri.parse("package:${context.packageName}")
                                }
                            }
                            try {
                                context.startActivity(intent)
                            } catch (_: android.content.ActivityNotFoundException) {
                                Toast.makeText(context, "설정을 열 수 없습니다. 기기 설정에서 집관 앱의 알림을 켜 주세요.", Toast.LENGTH_LONG).show()
                            } catch (_: SecurityException) {
                                Toast.makeText(context, "설정을 열 수 없습니다. 기기 설정에서 집관 앱의 알림을 켜 주세요.", Toast.LENGTH_LONG).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("알림 권한 설정 열기")
                    }
                }
                if (Build.VERSION.SDK_INT >= 31) {
                    if (!exactOk) {
                        Spacer(Modifier.height(10.dp))
                        Text("정확한 경기 시작 알람이 꺼져 있습니다.", color = LoseRed, fontSize = 12.sp)
                        Spacer(Modifier.height(6.dp))
                        Button(
                            onClick = {
                                context.startActivity(
                                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    },
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("정확한 알람 허용 열기", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        Text("홈 화면 위젯", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        val widgetOpacity by store.widgetOpacityFlow.collectAsStateWithLifecycle(initialValue = 100)
        val showOppLogo by store.widgetShowOppLogoFlow.collectAsStateWithLifecycle(initialValue = true)
        var opacitySlide by remember { mutableStateOf(widgetOpacity.toFloat()) }
        LaunchedEffect(widgetOpacity) { opacitySlide = widgetOpacity.toFloat() }
        SectionCard {
            Column {
                Text("배경 불투명도  ${opacitySlide.toInt()}%", fontWeight = FontWeight.SemiBold)
                Slider(
                    value = opacitySlide,
                    onValueChange = { opacitySlide = it },
                    onValueChangeFinished = {
                        scope.launch {
                            store.setWidgetOpacity(opacitySlide.toInt())
                            WidgetUpdater.updateAll(context)
                        }
                    },
                    valueRange = 20f..100f,
                    steps = 7,
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("상대 팀 로고", fontWeight = FontWeight.SemiBold)
                        Text("끄면 위젯에서 상대 엠블럼을 숨깁니다", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    AppSwitch(
                        checked = showOppLogo,
                        onCheckedChange = { on ->
                            scope.launch {
                                store.setWidgetShowOppLogo(on)
                                WidgetUpdater.updateAll(context)
                            }
                        },
                    )
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        Text("설정 백업", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        var backupBusy by remember { mutableStateOf(false) }
        val exportLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/json"),
        ) { uri ->
            if (uri == null || backupBusy) return@rememberLauncherForActivityResult
            backupBusy = true
            scope.launch {
                try {
                    val raw = store.encodeUserSettings(store.exportUserSettings())
                    val bytes = raw.toByteArray(Charsets.UTF_8)
                    if (bytes.size > MAX_SETTINGS_BACKUP_BYTES) throw SettingsBackupTooLarge()
                    withContext(Dispatchers.IO) {
                        val stream = context.contentResolver.openOutputStream(uri)
                            ?: throw java.io.IOException("Backup destination unavailable")
                        stream.use { it.write(bytes) }
                    }
                    Toast.makeText(context, "설정을 저장했습니다.", Toast.LENGTH_SHORT).show()
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: SettingsBackupTooLarge) {
                    Toast.makeText(context, "설정이 백업 한도인 2MB를 초과해 저장하지 않았습니다.", Toast.LENGTH_LONG).show()
                } catch (_: Exception) {
                    Toast.makeText(context, "백업 파일을 저장하지 못했습니다. 저장 위치와 남은 공간을 확인해 주세요.", Toast.LENGTH_LONG).show()
                } finally {
                    backupBusy = false
                }
            }
        }
        val importLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri == null || backupBusy) return@rememberLauncherForActivityResult
            backupBusy = true
            scope.launch {
                try {
                    val raw = try {
                        withContext(Dispatchers.IO) {
                            val stream = context.contentResolver.openInputStream(uri)
                                ?: throw java.io.IOException("Backup file unavailable")
                            stream.use { input ->
                                val out = java.io.ByteArrayOutputStream()
                                val chunk = ByteArray(8192)
                                while (true) {
                                    ensureActive()
                                    val count = input.read(chunk, 0, minOf(chunk.size, MAX_SETTINGS_BACKUP_BYTES - out.size() + 1))
                                    if (count < 0) break
                                    if (count > MAX_SETTINGS_BACKUP_BYTES - out.size()) throw SettingsBackupTooLarge()
                                    out.write(chunk, 0, count)
                                }
                                out.toString(Charsets.UTF_8.name())
                            }
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: SettingsBackupTooLarge) {
                        Toast.makeText(context, "설정 백업은 2MB까지 가져올 수 있습니다. 앱에서 내보낸 JSON 파일을 선택해 주세요.", Toast.LENGTH_LONG).show()
                        return@launch
                    } catch (_: Exception) {
                        Toast.makeText(context, "선택한 파일을 읽을 수 없습니다. 파일 위치와 접근 권한을 확인해 주세요.", Toast.LENGTH_LONG).show()
                        return@launch
                    }
                    restorePreview.pendingRestore = store.previewUserSettings(raw)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    Toast.makeText(context, "이 파일은 지원되는 설정 백업이 아닙니다. 앱에서 내보낸 JSON 파일을 선택해 주세요.", Toast.LENGTH_LONG).show()
                } finally {
                    backupBusy = false
                }
            }
        }
        restorePreview.pendingRestore?.let { preview ->
            AlertDialog(
                onDismissRequest = { restorePreview.pendingRestore = null },
                title = { Text("현재 설정을 백업 내용으로 바꿀까요?") },
                text = {
                    Text(
                        "내 팀: ${preview.myTeam} · 즐겨찾기 ${preview.favoriteCount}개\n알림, 테마, 위젯 설정도 선택한 백업의 내용으로 바뀝니다.",
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                    )
                },
                dismissButton = { TextButton(onClick = { restorePreview.pendingRestore = null }) { Text("취소") } },
                confirmButton = {
                    TextButton(onClick = {
                        restorePreview.pendingRestore = null
                        if (backupBusy) return@TextButton
                        backupBusy = true
                        scope.launch {
                            try {
                                store.importUserSettings(preview.backup)
                                try {
                                    TeamSwitcher.afterImport(context)
                                    Toast.makeText(context, "설정을 복원했습니다. 알림·즐겨찾기·내 팀을 확인하세요.", Toast.LENGTH_LONG).show()
                                } catch (e: kotlinx.coroutines.CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    Toast.makeText(context, "설정은 복원했지만 위젯·알림 갱신을 완료하지 못했습니다. 앱을 다시 열어 확인해 주세요.", Toast.LENGTH_LONG).show()
                                }
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                Toast.makeText(context, "백업 내용을 설정에 적용하지 못했습니다. 다시 시도해 주세요.", Toast.LENGTH_LONG).show()
                            } finally {
                                backupBusy = false
                            }
                        }
                    }) { Text("설정 복원") }
                },
            )
        }
        SectionCard {
            Column {
                Text(
                    "즐겨찾기·알림 종류·테마·위젯·내 팀을 JSON으로 빼 두었다가, 앱을 다시 깔 때 가져옵니다.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    enabled = !backupBusy,
                    onClick = { exportLauncher.launch("sajik-settings.json") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                ) { Text("설정 내보내기", fontWeight = FontWeight.Bold) }
                Spacer(Modifier.height(8.dp))
                Button(
                    enabled = !backupBusy,
                    onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                ) { Text("설정 가져오기", fontWeight = FontWeight.Bold) }
            }
        }

        Spacer(Modifier.height(24.dp))
        Text("위젯 / 배터리", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        SectionCard {
            Column {
                val ignoring = remember {
                    context.getSystemService(PowerManager::class.java)
                        ?.isIgnoringBatteryOptimizations(context.packageName) == true
                }
                Text(
                    if (ignoring) {
                        "배터리 최적화 예외는 켜져 있습니다. 삼성 잠자기 앱에 들어가면 알림이 또 끊깁니다."
                    } else {
                        "경기 중 빠른 갱신을 위해 배터리 최적화 예외가 필요합니다."
                    },
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        val pm = context.getSystemService(PowerManager::class.java)
                        if (pm != null && !pm.isIgnoringBatteryOptimizations(context.packageName)) {
                            context.startActivity(
                                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                },
                            )
                        } else {
                            context.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                },
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("배터리 최적화 예외 설정", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { openSamsungSleepSettings(context) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                ) {
                    Text("삼성 잠자기 앱에서 빼기", fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        Text("진단", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        SectionCard {
            Column {
                var lastCrash by remember { mutableStateOf(CrashGuard.lastCrashSummary(context)) }
                Text(
                    "최근 크래시",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    lastCrash ?: "없음",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (lastCrash != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "기록 지우기",
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                CrashGuard.clearCrash(context)
                                lastCrash = null
                            }
                            .padding(vertical = 4.dp),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    if (exactOk) "정확한 알람: 허용됨" else "정확한 알람: 꺼짐",
                    fontSize = 13.sp,
                    color = if (exactOk) MaterialTheme.colorScheme.onSurfaceVariant else LoseRed,
                )
                Text(
                    "시스템 강제종료(FORCE_STOP) 후에는 앱을 다시 열어야 감시가 복구됩니다.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(24.dp))
        Text("앱 정보", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        SectionCard {
            Column {
                Text(
                    "버전 ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                )
                Text(
                    "앱을 켜는 즉시 최신 빌드를 확인하고, 있으면 바로 받습니다.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { onCheckUpdate?.invoke() },
                    enabled = !checkingUpdate && onCheckUpdate != null,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (checkingUpdate) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(10.dp))
                    }
                    Text(
                        if (checkingUpdate) "업데이트 중…" else "지금 업데이트 확인",
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }

}

private fun openSamsungSleepSettings(context: android.content.Context) {
    val candidates = listOf(
        Intent("com.samsung.android.sm.ACTION_SM_TIPS"),
        Intent("com.samsung.android.sm.ACTION_BATTERY"),
        Intent().setClassName(
            "com.samsung.android.lool",
            "com.samsung.android.sm.battery.ui.BatteryActivity",
        ),
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        },
    )
    for (intent in candidates) {
        runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }.onSuccess { return }
    }
}

/** 꺼진 상태가 배경에 묻히지 않게 트랙 테두리와 손잡이를 진하게 한 스위치. */
@Composable
private fun AppSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val off = MaterialTheme.colorScheme.onSurfaceVariant
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
            uncheckedThumbColor = off,
            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
            uncheckedBorderColor = off,
        ),
    )
}

@Composable
private fun ModeChip(
    label: String,
    selected: Boolean?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    Text(
        label,
        modifier = modifier
            .clip(shape)
            .background(if (selected == true) LotteRed.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, if (selected == true) LotteRed else MaterialTheme.colorScheme.outline, shape)
            .then(
                if (selected == null) Modifier.clickable(role = Role.Button, onClick = onClick)
                else Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        color = if (selected == true) LotteRed else MaterialTheme.colorScheme.onSurface,
        fontWeight = if (selected == true) FontWeight.Bold else FontWeight.Medium,
        fontSize = 13.sp,
    )
}

@Composable
private fun ThemeOption(
    selected: Boolean,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val bg = when {
        selected -> LotteRed.copy(alpha = 0.14f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val border = if (selected) LotteRed else Color.Transparent
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .border(1.5.dp, border, RoundedCornerShape(14.dp))
            .background(bg)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 선택은 라디오처럼 체크 원으로만 보여 준다(테마마다 다른 아이콘은 상태로 오해된다).
        Box(
            Modifier
                .size(22.dp)
                .clip(CircleShape)
                .then(
                    if (selected) {
                        Modifier.background(LotteRed)
                    } else {
                        Modifier.border(1.5.dp, MaterialTheme.colorScheme.onSurfaceVariant, CircleShape)
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) LotteRed else MaterialTheme.colorScheme.onSurface,
        )
    }
}
