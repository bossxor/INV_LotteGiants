package com.bossxor.lottegiants

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.bossxor.lottegiants.BuildConfig
import com.bossxor.lottegiants.data.GiantsRepository
import com.bossxor.lottegiants.data.InstallResult
import com.bossxor.lottegiants.data.UpdateCheckResult
import com.bossxor.lottegiants.data.UpdateChecker
import com.bossxor.lottegiants.domain.GameStatus
import com.bossxor.lottegiants.domain.LOTTE_TEAM_CODE
import com.bossxor.lottegiants.domain.LeaderPlayer
import com.bossxor.lottegiants.domain.LineupSlot
import com.bossxor.lottegiants.domain.LotteTeamCard
import com.bossxor.lottegiants.domain.LotteGameInfo
import com.bossxor.lottegiants.domain.focusName
import com.bossxor.lottegiants.domain.teamCodeToName
import com.bossxor.lottegiants.domain.EntryDayResult
import com.bossxor.lottegiants.domain.ThemeMode
import com.bossxor.lottegiants.domain.inningLabel
import com.bossxor.lottegiants.live.LiveScoreService
import com.bossxor.lottegiants.live.NotificationHelper
import com.bossxor.lottegiants.ui.DayScheduleStatus
import com.bossxor.lottegiants.ui.GameLoadPhase
import com.bossxor.lottegiants.ui.LotteGiantsTheme
import com.bossxor.lottegiants.ui.LotteRed
import com.bossxor.lottegiants.ui.MainViewModel
import com.bossxor.lottegiants.ui.resolveHomeOpenRequest
import com.bossxor.lottegiants.ui.UpdateLifecycleGate
import com.bossxor.lottegiants.ui.TeamHistorySelection
import com.bossxor.lottegiants.ui.screens.EntryBoardScreen
import com.bossxor.lottegiants.ui.screens.LeadersScreen
import com.bossxor.lottegiants.ui.screens.LiveScreen
import com.bossxor.lottegiants.ui.screens.PlayerDetailSheet
import com.bossxor.lottegiants.ui.screens.PlayersScreen
import com.bossxor.lottegiants.ui.screens.ResultsScreen
import com.bossxor.lottegiants.ui.screens.SettingsScreen
import com.bossxor.lottegiants.ui.screens.StandingsScreen
import com.bossxor.lottegiants.ui.screens.TeamHistoryScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Overlay { None, TeamHistory, EntryBoard, Leaders }

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()
    private val openTabExtra = mutableStateOf<String?>(null)
    private val openGameIdExtra = mutableStateOf<String?>(null)
    private val openDetailTabExtra = mutableStateOf<String?>(null)
    private val openTabNonce = mutableIntStateOf(0)
    private var consumedDetailFocusNonce = -1

    private val notificationGuide = NotificationPermissionGuide()

    private val notifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notificationGuide.permissionFinished()
        if (!granted) {
            Toast.makeText(
                this,
                "알림 없이도 앱에서 점수를 볼 수 있습니다. 경기 알림은 설정에서 켤 수 있습니다.",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        openTabNonce.intValue = savedInstanceState?.getInt(STATE_OPEN_TAB_NONCE) ?: 0
        consumedDetailFocusNonce = savedInstanceState?.getInt(STATE_DETAIL_FOCUS_NONCE, -1) ?: -1
        applyOpenIntent(intent, advanceGeneration = savedInstanceState == null)

        setContent {
            val themeMode by vm.themeMode.collectAsStateWithLifecycle()
            val myTeamCode by vm.myTeamCode.collectAsStateWithLifecycle()
            LotteGiantsTheme(themeMode = themeMode, teamCode = myTeamCode) {
                val snapshot by vm.snapshot.collectAsStateWithLifecycle()
                val standings by vm.standings.collectAsStateWithLifecycle()
                val error by vm.error.collectAsStateWithLifecycle()
                val refreshError by vm.refreshError.collectAsStateWithLifecycle()
                val dayGames by vm.dayGames.collectAsStateWithLifecycle()
                val dayGamesLoading by vm.dayGamesLoading.collectAsStateWithLifecycle()
                val daySchedule by vm.daySchedule.collectAsStateWithLifecycle()
                val selectedDate by vm.selectedDate.collectAsStateWithLifecycle()
                val resultsToday by vm.resultsToday.collectAsStateWithLifecycle()
                val secondsUntilRefresh by vm.secondsUntilRefresh.collectAsStateWithLifecycle()
                val isRefreshing by vm.isRefreshing.collectAsStateWithLifecycle()
                val monthState by vm.monthSchedule.collectAsStateWithLifecycle()
                val calendarMonth by vm.calendarMonth.collectAsStateWithLifecycle()
                val monthForScreen = monthState.takeIf { it.month == calendarMonth }
                val weather by vm.weather.collectAsStateWithLifecycle()
                val entryDate by vm.entryDate.collectAsStateWithLifecycle()
                val dayEntry by vm.dayEntry.collectAsStateWithLifecycle()
                val entryLoading by vm.entryLoading.collectAsStateWithLifecycle()
                val entryFailed by vm.entryFailed.collectAsStateWithLifecycle()
                val recentEntries by vm.recentEntries.collectAsStateWithLifecycle()
                val entryChangeDates by vm.entryChangeDates.collectAsStateWithLifecycle()
                val teamCard by vm.teamCard.collectAsStateWithLifecycle()
                val batterLeaders by vm.batterLeaders.collectAsStateWithLifecycle()
                val pitcherLeaders by vm.pitcherLeaders.collectAsStateWithLifecycle()
                val playerDetail by vm.playerDetail.collectAsStateWithLifecycle()
                val playerLoading by vm.playerLoading.collectAsStateWithLifecycle()
                val favoriteCodes by vm.favoriteCodes.collectAsStateWithLifecycle()
                val favoritePlayers by vm.favoritePlayers.collectAsStateWithLifecycle()
                val favoriteStats by vm.favoriteStats.collectAsStateWithLifecycle()
                val viewingGame by vm.viewingGame.collectAsStateWithLifecycle()
                val viewingLoading by vm.viewingLoading.collectAsStateWithLifecycle()
                val viewingFailedGameId by vm.viewingFailedGameId.collectAsStateWithLifecycle()
                val resultsTeamCode by vm.resultsTeamCode.collectAsStateWithLifecycle()
                val seasonGames by vm.seasonGames.collectAsStateWithLifecycle()
                val seasonLoading by vm.seasonLoading.collectAsStateWithLifecycle()
                val seasonFailed by vm.seasonFailed.collectAsStateWithLifecycle()
                val standingsPhase by vm.standingsPhase.collectAsStateWithLifecycle()
                val jerseyPlayers by vm.jerseyPlayers.collectAsStateWithLifecycle()
                val jerseyLoading by vm.jerseyLoading.collectAsStateWithLifecycle()
                val playersTeamCode by vm.playersTeamCode.collectAsStateWithLifecycle()
                val overlayTeamCode by vm.overlayTeamCode.collectAsStateWithLifecycle()
                val overlayTeamCard by vm.overlayTeamCard.collectAsStateWithLifecycle()
                val scope = rememberCoroutineScope()
                var updateBusy by remember { mutableStateOf(false) }
                var updateStatus by remember { mutableStateOf<String?>(null) }
                val updateGate = remember { UpdateLifecycleGate() }

                fun finishUpdate(attempt: UpdateLifecycleGate.Attempt, result: InstallResult?) {
                    val outcome = when (result) {
                        is InstallResult.Launched -> UpdateLifecycleGate.Outcome.INSTALLER_LAUNCHED
                        is InstallResult.NeedsPermission -> UpdateLifecycleGate.Outcome.PERMISSION_NEEDED
                        else -> UpdateLifecycleGate.Outcome.NONE
                    }
                    if (!updateGate.finish(attempt, outcome)) return
                    updateBusy = false
                    updateStatus = null
                    val message = when (result) {
                        is InstallResult.Launched -> "설치 화면에서 「설치」를 눌러주세요."
                        is InstallResult.NeedsPermission ->
                            "「출처를 알 수 없는 앱 설치」를 허용한 뒤 앱으로 돌아오면 이어서 설치합니다."
                        is InstallResult.DownloadFailed -> result.message
                        is InstallResult.DuplicateSuppressed, null -> null
                    }
                    if (message != null && updateGate.started) {
                        Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
                    }
                }

                fun runUpdate(attempt: UpdateLifecycleGate.Attempt, work: suspend () -> InstallResult?) {
                    updateBusy = true
                    scope.launch {
                        try {
                            finishUpdate(attempt, work())
                        } catch (failure: CancellationException) {
                            throw failure
                        } catch (failure: Exception) {
                            finishUpdate(attempt, InstallResult.DownloadFailed(failure.message ?: "설치 준비 실패"))
                        } finally {
                            if (updateGate.finish(attempt, UpdateLifecycleGate.Outcome.NONE)) {
                                updateBusy = false
                                updateStatus = null
                            }
                        }
                    }
                }

                fun progressReporter(attempt: UpdateLifecycleGate.Attempt): (Long, Long) -> Unit {
                    var last = -1
                    return { downloaded, total ->
                        if (total > 0L) {
                            val percent = ((downloaded * 100) / total).toInt().coerceIn(0, 100)
                            if (last != percent) {
                                last = percent
                                scope.launch {
                                    if (updateGate.mayShowProgress(attempt)) {
                                        updateStatus = "업데이트 다운로드 중… ${percent}%"
                                    }
                                }
                            }
                        }
                    }
                }

                fun beginManualUpdate() {
                    val attempt = updateGate.beginManual() ?: return
                    updateStatus = "업데이트 확인 중…"
                    runUpdate(attempt) {
                        val store = GiantsRepository.get(this@MainActivity).store
                        val progress = progressReporter(attempt)
                        val result = withContext(Dispatchers.IO) {
                            UpdateChecker.syncPendingUpdateState(this@MainActivity, store)
                            if (store.pendingUpdateApkPath().isNotBlank() &&
                                store.pendingUpdateVersionCode() > BuildConfig.VERSION_CODE
                            ) {
                                UpdateChecker.resumePendingInstall(this@MainActivity, store, allowRepeatAfterHandoff = true)
                            } else {
                                when (val check = UpdateChecker.check(BuildConfig.VERSION_CODE)) {
                                    is UpdateCheckResult.UpToDate -> null
                                    is UpdateCheckResult.Failed ->
                                        InstallResult.DownloadFailed("업데이트 확인 실패: ${check.message}")
                                    is UpdateCheckResult.Available ->
                                        UpdateChecker.downloadAndInstall(
                                            this@MainActivity, check.info, store,
                                            allowRepeatAfterHandoff = true, onProgress = progress,
                                        )
                                }
                            }
                        }
                        if (result == null && updateGate.mayShowProgress(attempt)) {
                            Toast.makeText(this@MainActivity, "최신 버전입니다.", Toast.LENGTH_SHORT).show()
                        }
                        result
                    }
                }

                DisposableEffect(Unit) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_START -> {
                                vm.startPolling()
                                if (snapshot?.lotteGame?.status == GameStatus.LIVE) {
                                    LiveScoreService.start(this@MainActivity)
                                }
                                val attempt = updateGate.onStart(SystemClock.elapsedRealtime())
                                    ?: return@LifecycleEventObserver
                                runUpdate(attempt) {
                                    val store = GiantsRepository.get(this@MainActivity).store
                                    val progress = progressReporter(attempt)
                                    withContext(Dispatchers.IO) {
                                        UpdateChecker.syncPendingUpdateState(this@MainActivity, store)
                                        val needsPermission = store.pendingUpdateApkPath().isNotBlank() &&
                                            store.pendingUpdateVersionCode() > BuildConfig.VERSION_CODE &&
                                            !UpdateChecker.canInstallPackages(this@MainActivity)
                                        // A denied permission is only requested again after an explicit update tap.
                                        if (needsPermission) null
                                        else UpdateChecker.runAutoUpdate(this@MainActivity, store, onProgress = progress)
                                    }
                                }
                            }
                            Lifecycle.Event.ON_RESUME -> {
                                val attempt = updateGate.onResume() ?: return@LifecycleEventObserver
                                runUpdate(attempt) {
                                    val store = GiantsRepository.get(this@MainActivity).store
                                    withContext(Dispatchers.IO) {
                                        UpdateChecker.syncPendingUpdateState(this@MainActivity, store)
                                        if (store.pendingUpdateApkPath().isBlank() ||
                                            store.pendingUpdateVersionCode() <= BuildConfig.VERSION_CODE ||
                                            !UpdateChecker.canInstallPackages(this@MainActivity)
                                        ) {
                                            null
                                        } else {
                                            UpdateChecker.resumePendingInstall(this@MainActivity, store)
                                        }
                                    }
                                }
                            }
                            Lifecycle.Event.ON_STOP -> {
                                vm.stopPolling()
                                updateGate.onStop()
                                updateStatus = null
                            }
                            else -> {}
                        }
                    }
                    lifecycle.addObserver(observer)
                    onDispose { lifecycle.removeObserver(observer) }
                }

                updateStatus?.let { status ->
                    AlertDialog(
                        onDismissRequest = {},
                        title = { Text("업데이트") },
                        text = { Text(status) },
                        confirmButton = {
                            Text("잠시만요…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        },
                    )
                }

                AppScaffold(
                    initialTab = tabFromIntent(openTabExtra.value),
                    openEntry = isEntryIntent(openTabExtra.value),
                    openEntryNonce = openTabNonce.intValue,
                    openGameId = openGameIdExtra.value,
                    openDetailTab = openDetailTabExtra.value,
                    onDetailFocusConsumed = { nonce ->
                        if (nonce == openTabNonce.intValue) {
                            consumedDetailFocusNonce = nonce
                            openDetailTabExtra.value = null
                        }
                    },
                    snapshot = snapshot,
                    standings = standings,
                    error = error,
                    refreshError = refreshError,
                    onDismissRefreshError = vm::clearRefreshError,
                    offerNotificationPermission = Build.VERSION.SDK_INT >= 33 &&
                        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED,
                    onNotificationGuideChoice = ::handleNotificationGuideChoice,
                    loading = snapshot == null && error == null && refreshError == null,
                    dayGames = dayGames,
                    dayGamesLoading = dayGamesLoading,
                    daySchedule = daySchedule,
                    selectedDate = selectedDate,
                    resultsToday = resultsToday,
                    onSelectDate = vm::selectDate,
                    secondsUntilRefresh = secondsUntilRefresh,
                    isRefreshing = isRefreshing,
                    onRefresh = vm::refreshNow,
                    onRefreshStandings = vm::refreshStandings,
                    onRefreshDayGames = vm::refreshDayGames,
                    monthGames = monthForScreen?.games.orEmpty(),
                    calendarMonth = calendarMonth,
                    monthSchedulePhase = monthForScreen?.phase ?: com.bossxor.lottegiants.ui.GameLoadPhase.LOADING,
                    unverifiedMonthDays = monthForScreen?.unverifiedDays ?: 0,
                    onRetryMonth = { vm.loadMonthGames(calendarMonth) },
                    onSelectMonth = vm::selectCalendarMonth,
                    weather = weather,
                    entryDate = entryDate,
                    dayEntry = dayEntry,
                    entryLoading = entryLoading,
                    entryFailed = entryFailed,
                    recentEntries = recentEntries,
                    entryChangeDates = entryChangeDates,
                    onSelectEntryDate = vm::selectEntryDate,
                    onOpenEntrySmart = vm::openEntrySmart,
                    teamCard = teamCard?.cardFor(myTeamCode),
                    batterLeaders = batterLeaders,
                    pitcherLeaders = pitcherLeaders,
                    themeMode = themeMode,
                    onThemeModeChange = vm::setThemeMode,
                    playerDetail = playerDetail,
                    playerLoading = playerLoading,
                    favoriteCodes = favoriteCodes,
                    favoritePlayers = favoritePlayers,
                    favoriteStats = favoriteStats,
                    onPlayerClick = { slot ->
                        vm.loadPlayerDetail(slot, viewingGame?.gameId ?: snapshot?.lotteGame?.gameId)
                    },
                    onRosterPlayerClick = { slot -> vm.loadPlayerDetail(slot, null) },
                    onPitcherClick = { p -> vm.loadPitcherDetail(p) },
                    onLeaderPlayerClick = { p -> vm.loadPlayerFromLeader(p) },
                    onToggleFavorite = { code, name, team -> vm.toggleFavorite(code, name, team) },
                    onRemoveFavorite = vm::removeFavorite,
                    onClearPlayer = vm::clearPlayerDetail,
                    onSelectLiveGame = vm::selectLiveGame,
                    viewingGame = viewingGame,
                    viewingLoading = viewingLoading,
                    viewingFailedGameId = viewingFailedGameId,
                    onOpenGame = vm::openGame,
                    onBackToLotte = vm::backToLotte,
                    onNeedFullRelay = vm::ensureFullRelay,
                    incompleteRelayGame = vm.incompleteRelayGame.collectAsStateWithLifecycle().value,
                    resultsTeamCode = resultsTeamCode,
                    myTeamCode = myTeamCode,
                    onSelectResultsTeam = vm::setResultsTeam,
                    seasonGames = seasonGames,
                    seasonLoading = seasonLoading,
                    seasonFailed = seasonFailed,
                    onRetrySeason = vm::refreshSeasonGames,
                    standingsPhase = standingsPhase,
                    onNeedSeasonGames = vm::ensureSeasonGames,
                    onNeedStandingsTab = vm::ensureStandingsTab,
                    onNeedResultsTab = vm::ensureResultsTab,
                    onNeedPlayersTab = vm::ensurePlayersTab,
                    jerseyPlayers = jerseyPlayers,
                    jerseyLoading = jerseyLoading,
                    playersTeamCode = playersTeamCode,
                    onSelectPlayersTeam = vm::setPlayersTeam,
                    onRefreshJersey = vm::refreshJerseyRoster,
                    overlayTeamCode = overlayTeamCode,
                    overlayTeamCard = overlayTeamCard,
                    onOpenTeamHistory = vm::openTeamHistory,
                    onOpenEntryForTeam = vm::openEntryForTeam,
                    onOpenLeadersForTeam = vm::openLeadersForTeam,
                    onCheckUpdate = ::beginManualUpdate,
                    checkingUpdate = updateBusy,
                    onExit = { finish() },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyOpenIntent(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_OPEN_TAB_NONCE, openTabNonce.intValue)
        outState.putInt(STATE_DETAIL_FOCUS_NONCE, consumedDetailFocusNonce)
    }

    override fun onStop() {
        super.onStop()
        LauncherIcon.applyPending(this)
    }

    private fun applyOpenIntent(intent: Intent?, advanceGeneration: Boolean = true) {
        var tab = intent?.getStringExtra(EXTRA_OPEN_TAB)
        var gameId = intent?.getStringExtra(EXTRA_GAME_ID)
        var detail = intent?.getStringExtra(EXTRA_DETAIL_TAB)
        val data = intent?.data
        if (data?.scheme == "sajik") {
            when (data.host) {
                "entry", "roster" -> {
                    tab = "entry"
                    gameId = ""
                    detail = null
                }
                "standings", "standing" -> {
                    tab = "standings"
                    gameId = ""
                    detail = null
                }
                "game" -> {
                    tab = "live"
                    val id = data.pathSegments.firstOrNull().orEmpty()
                    if (id.isNotBlank()) gameId = id
                    detail = data.getQueryParameter("tab") ?: detail
                }
                "live" -> {
                    tab = tab ?: "live"
                }
            }
        }
        openTabExtra.value = tab
        openGameIdExtra.value = gameId
        val meaningful = !tab.isNullOrBlank() ||
            !gameId.isNullOrBlank() ||
            !detail.isNullOrBlank() ||
            data?.scheme == "sajik"
        if (meaningful && advanceGeneration) openTabNonce.intValue++
        openDetailTabExtra.value = detail.takeUnless { openTabNonce.intValue == consumedDetailFocusNonce }
    }

    private fun handleNotificationGuideChoice(choice: NotificationGuideChoice) {
        val runtimePermissionRequired = Build.VERSION.SDK_INT >= 33
        val alreadyGranted = runtimePermissionRequired &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!notificationGuide.request(choice, runtimePermissionRequired, alreadyGranted)) return
        try {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } catch (_: IllegalStateException) {
            notificationGuide.permissionFinished()
            Toast.makeText(this, "알림 요청을 열 수 없습니다. 필요할 때 설정에서 켜 주세요.", Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        private const val STATE_OPEN_TAB_NONCE = "home_open_tab_nonce"
        private const val STATE_DETAIL_FOCUS_NONCE = "home_detail_focus_nonce"
        const val EXTRA_OPEN_TAB = "open_tab"
        const val EXTRA_GAME_ID = "game_id"
        const val EXTRA_DETAIL_TAB = "detail_tab"

        fun tabFromIntent(value: String?): Int = when (value?.lowercase()) {
            "results", "result", "1" -> 1
            "players", "player" -> 2
            "standings", "standing", "2" -> 3
            "settings", "3" -> 4
            else -> 0
        }

        fun isEntryIntent(value: String?): Boolean =
            value?.lowercase() in setOf("entry", "roster")
    }
}

@Composable
private fun AppScaffold(
    initialTab: Int,
    openEntry: Boolean,
    openEntryNonce: Int,
    openGameId: String? = null,
    openDetailTab: String? = null,
    onDetailFocusConsumed: (Int) -> Unit,
    snapshot: com.bossxor.lottegiants.domain.LiveSnapshot?,
    standings: List<com.bossxor.lottegiants.domain.TeamStanding>,
    error: String?,
    refreshError: String?,
    onDismissRefreshError: () -> Unit,
    offerNotificationPermission: Boolean,
    onNotificationGuideChoice: (NotificationGuideChoice) -> Unit,
    loading: Boolean,
    dayGames: List<com.bossxor.lottegiants.domain.MiniGame>,
    dayGamesLoading: Boolean,
    daySchedule: DayScheduleStatus,
    selectedDate: java.time.LocalDate,
    resultsToday: java.time.LocalDate,
    onSelectDate: (java.time.LocalDate) -> Unit,
    secondsUntilRefresh: Int,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onRefreshStandings: () -> Unit,
    onRefreshDayGames: () -> Unit,
    monthGames: List<com.bossxor.lottegiants.domain.MiniGame>,
    calendarMonth: java.time.YearMonth,
    monthSchedulePhase: com.bossxor.lottegiants.ui.GameLoadPhase,
    unverifiedMonthDays: Int,
    onRetryMonth: () -> Unit,
    onSelectMonth: (java.time.YearMonth) -> Unit,
    weather: com.bossxor.lottegiants.domain.StadiumWeather?,
    entryDate: java.time.LocalDate,
    dayEntry: com.bossxor.lottegiants.domain.DayEntryChanges?,
    entryLoading: Boolean,
    entryFailed: Boolean,
    recentEntries: List<EntryDayResult>,
    entryChangeDates: Set<java.time.LocalDate>,
    onSelectEntryDate: (java.time.LocalDate) -> Unit,
    onOpenEntrySmart: () -> Unit,
    teamCard: LotteTeamCard?,
    batterLeaders: List<LeaderPlayer>,
    pitcherLeaders: List<LeaderPlayer>,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    playerDetail: com.bossxor.lottegiants.domain.PlayerDetail?,
    playerLoading: Boolean,
    favoriteCodes: Set<String>,
    favoritePlayers: List<com.bossxor.lottegiants.domain.FavoritePlayer>,
    favoriteStats: Map<String, com.bossxor.lottegiants.domain.PlayerDetail> = emptyMap(),
    onPlayerClick: (LineupSlot) -> Unit,
    onRosterPlayerClick: (LineupSlot) -> Unit,
    onPitcherClick: (com.bossxor.lottegiants.domain.PitcherLine) -> Unit,
    onLeaderPlayerClick: (LeaderPlayer) -> Unit,
    onToggleFavorite: (String, String, String) -> Unit,
    onRemoveFavorite: (String) -> Unit,
    onClearPlayer: () -> Unit,
    onSelectLiveGame: (String) -> Unit,
    viewingGame: LotteGameInfo?,
    viewingLoading: Boolean,
    viewingFailedGameId: String?,
    onOpenGame: (String) -> Unit,
    onBackToLotte: () -> Unit,
    onNeedFullRelay: (String) -> Unit,
    incompleteRelayGame: String?,
    resultsTeamCode: String,
    myTeamCode: String,
    onSelectResultsTeam: (String) -> Unit,
    seasonGames: List<com.bossxor.lottegiants.domain.MiniGame>,
    seasonLoading: Boolean,
    seasonFailed: Boolean,
    onRetrySeason: () -> Unit,
    standingsPhase: GameLoadPhase,
    onNeedSeasonGames: () -> Unit,
    onNeedStandingsTab: () -> Unit,
    onNeedResultsTab: () -> Unit,
    onNeedPlayersTab: () -> Unit,
    jerseyPlayers: List<com.bossxor.lottegiants.domain.EntryPlayer>,
    jerseyLoading: Boolean,
    playersTeamCode: String,
    onSelectPlayersTeam: (String) -> Unit,
    onRefreshJersey: () -> Unit,
    overlayTeamCode: String,
    overlayTeamCard: TeamHistorySelection<LotteTeamCard>?,
    onOpenTeamHistory: (String) -> Unit,
    onOpenEntryForTeam: (String) -> Unit,
    onOpenLeadersForTeam: (String) -> Unit,
    onCheckUpdate: () -> Unit,
    checkingUpdate: Boolean,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { GiantsRepository.get(context).store }
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }
    var returnTab by rememberSaveable { mutableIntStateOf(-1) }
    var overlay by rememberSaveable { mutableStateOf(if (openEntry) Overlay.EntryBoard else Overlay.None) }
    var handledOpenNonce by rememberSaveable { mutableIntStateOf(0) }
    var showPlayerSheet by rememberSaveable { mutableStateOf(false) }
    var lastBackAt by remember { mutableLongStateOf(0L) }
    var showOnboarding by rememberSaveable { mutableStateOf(false) }
    var closedOnboardingThisVisit by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!closedOnboardingThisVisit && !store.isOnboardingDone()) {
            showOnboarding = true
        }
    }
    LaunchedEffect(tab) {
        when (tab) {
            1 -> onNeedResultsTab()
            2 -> onNeedPlayersTab()
            3 -> onNeedStandingsTab()
        }
    }
    LaunchedEffect(openEntryNonce) {
        val request = resolveHomeOpenRequest(openEntryNonce, handledOpenNonce, initialTab, openEntry, openGameId)
            ?: return@LaunchedEffect
        handledOpenNonce = request.generation
        if (showPlayerSheet) {
            showPlayerSheet = false
            onClearPlayer()
        }
        if (request.openEntry) {
            overlay = Overlay.EntryBoard
            onOpenEntrySmart()
            return@LaunchedEffect
        }
        overlay = Overlay.None
        returnTab = -1
        if (request.gameId == null) onBackToLotte()
        tab = request.tab
        request.gameId?.let(onOpenGame)
    }

    BackHandler {
        when {
            showPlayerSheet -> {
                showPlayerSheet = false
                onClearPlayer()
            }
            overlay != Overlay.None -> overlay = Overlay.None
            viewingGame != null || viewingLoading || viewingFailedGameId != null -> {
                onBackToLotte()
                if (returnTab >= 0) {
                    tab = returnTab
                    returnTab = -1
                }
            }
            tab == 0 && returnTab >= 0 -> {
                tab = returnTab
                returnTab = -1
            }
            tab != 0 -> tab = 0
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBackAt < 2000L) {
                    onExit()
                } else {
                    lastBackAt = now
                    Toast.makeText(context, "한 번 더 누르면 종료", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    if (showOnboarding) {
        val closeGuide: (NotificationGuideChoice) -> Unit = { choice ->
            if (!closedOnboardingThisVisit) {
                closedOnboardingThisVisit = true
                showOnboarding = false
                scope.launch {
                    try {
                        store.setOnboardingDone(true)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        Toast.makeText(context, "안내를 닫았습니다. 설정을 저장하지 못해 다음에 다시 표시될 수 있습니다.", Toast.LENGTH_LONG).show()
                    }
                }
                onNotificationGuideChoice(choice)
            }
        }
        AlertDialog(
            onDismissRequest = { closeGuide(NotificationGuideChoice.DISMISS) },
            title = { Text("집관 안내", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "알림 없이도 점수와 경기 정보를 볼 수 있습니다. 경기 알림은 선택 사항입니다.\n\n" +
                        "응원팀과 알림은 나중에 설정에서 바꿀 수 있고, 홈 화면 위젯도 필요할 때 추가할 수 있습니다.",
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    closeGuide(if (offerNotificationPermission) NotificationGuideChoice.ALLOW else NotificationGuideChoice.CONTINUE)
                }) {
                    Text(if (offerNotificationPermission) "알림 허용" else "점수 보기")
                }
            },
            dismissButton = if (offerNotificationPermission) {
                { TextButton(onClick = { closeGuide(NotificationGuideChoice.CONTINUE) }) { Text("점수 먼저 보기") } }
            } else null,
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (overlay == Overlay.None) {
                CompactBottomBar(
                    selectedTab = tab,
                    onSelectTab = { index ->
                        if (index != tab || index == 0) returnTab = -1
                        if (index == 0 || (tab == 0 && index != tab)) onBackToLotte()
                        tab = index
                    },
                )
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding)) {
            when (overlay) {
                Overlay.TeamHistory -> TeamHistoryScreen(
                    onBack = { overlay = Overlay.None },
                    teamCode = overlayTeamCode,
                    teamCard = overlayTeamCard?.cardFor(overlayTeamCode),
                    seasonLoading = overlayTeamCard?.takeIf { it.teamCode == overlayTeamCode }?.loading == true,
                    seasonFailed = overlayTeamCard?.takeIf { it.teamCode == overlayTeamCode }?.failed == true,
                    onRetrySeason = { onOpenTeamHistory(overlayTeamCode) },
                )
                Overlay.EntryBoard -> EntryBoardScreen(
                    selectedDate = entryDate,
                    dayEntry = dayEntry,
                    loading = entryLoading,
                    failed = entryFailed,
                    recentEntries = recentEntries,
                    changeDates = entryChangeDates,
                    onSelectDate = onSelectEntryDate,
                    onBack = { overlay = Overlay.None },
                    teamName = teamCodeToName(overlayTeamCode).ifBlank { "롯데" },
                    onPlayerClick = { p ->
                        showPlayerSheet = true
                        onRosterPlayerClick(
                            LineupSlot(
                                batOrder = 0,
                                name = p.name,
                                position = p.position,
                                playerCode = p.playerCode,
                                backNumber = p.backNumber,
                                hitType = p.hitType,
                                isPitcher = p.isPitcher || p.position.contains("투수"),
                            ),
                        )
                    },
                )
                Overlay.Leaders -> LeadersScreen(
                    batters = batterLeaders,
                    pitchers = pitcherLeaders,
                    favoriteCodes = favoriteCodes,
                    filterTeamCode = overlayTeamCode,
                    onBack = { overlay = Overlay.None },
                    onRetry = onRefreshStandings,
                    onPlayerClick = { p ->
                        showPlayerSheet = true
                        onLeaderPlayerClick(p)
                    },
                    onToggleFavorite = { p ->
                        onToggleFavorite(p.playerCode, p.name, p.team)
                    },
                )
                Overlay.None -> when (tab) {
                    0 -> LiveScreen(
                        snapshot = snapshot,
                        error = error,
                        refreshError = refreshError,
                        onDismissRefreshError = onDismissRefreshError,
                        loading = loading,
                        secondsUntilRefresh = secondsUntilRefresh,
                        isRefreshing = isRefreshing,
                        onRefresh = onRefresh,
                        weather = weather,
                        batterLeaders = batterLeaders,
                        onOpenTeamHistory = { code ->
                            onOpenTeamHistory(code)
                            overlay = Overlay.TeamHistory
                        },
                        onOpenEntryBoard = { code ->
                            onOpenEntryForTeam(code)
                            overlay = Overlay.EntryBoard
                        },
                        onOpenLeaders = { code ->
                            onOpenLeadersForTeam(code)
                            overlay = Overlay.Leaders
                        },
                        onPlayerClick = { slot ->
                            showPlayerSheet = true
                            onPlayerClick(slot)
                        },
                        onPitcherClick = { p ->
                            showPlayerSheet = true
                            onPitcherClick(p)
                        },
                        onKeyPlayerClick = { code, name ->
                            showPlayerSheet = true
                            val byCode = batterLeaders.firstOrNull { p ->
                                code.isNotBlank() && p.playerCode == code
                            }
                            val byName = batterLeaders.filter { p ->
                                name.isNotBlank() && p.name == name
                            }
                            val leader = byCode
                                ?: byName.firstOrNull { it.isLotte }
                                ?: byName.firstOrNull()
                            if (leader != null) {
                                onLeaderPlayerClick(leader)
                            } else {
                                onPlayerClick(LineupSlot(0, name, "", playerCode = code))
                            }
                        },
                        onShare = { g ->
                            com.bossxor.lottegiants.ui.ScoreShare.share(context, g)
                        },
                        onSelectLiveGame = onSelectLiveGame,
                        viewingGame = viewingGame,
                        viewingLoading = viewingLoading,
                        viewingFailedGameId = viewingFailedGameId,
                        onOpenGame = onOpenGame,
                        onBackToLotte = {
                            onBackToLotte()
                            if (returnTab >= 0) {
                                tab = returnTab
                                returnTab = -1
                            }
                        },
                        onNeedFullRelay = onNeedFullRelay,
                        incompleteRelayGame = incompleteRelayGame,
                        initialDetailTab = openDetailTab,
                        detailFocusGameId = openGameId,
                        onDetailFocusConsumed = onDetailFocusConsumed,
                        focusNonce = openEntryNonce,
                    )
                    1 -> ResultsScreen(
                        selectedDate = selectedDate,
                        today = resultsToday,
                        games = dayGames,
                        loading = dayGamesLoading,
                        daySchedule = daySchedule,
                        onSelectDate = onSelectDate,
                        calendarMonth = calendarMonth,
                        monthGames = monthGames,
                        monthSchedulePhase = monthSchedulePhase,
                        unverifiedMonthDays = unverifiedMonthDays,
                        onRetryMonth = onRetryMonth,
                        onSelectMonth = onSelectMonth,
                        onRefresh = onRefreshDayGames,
                        refreshing = isRefreshing,
                        onOpenGame = { id ->
                            returnTab = 1
                            tab = 0
                            overlay = Overlay.None
                            onOpenGame(id)
                        },
                        resultsTeamCode = resultsTeamCode,
                        onSelectResultsTeam = onSelectResultsTeam,
                        myTeamCode = myTeamCode,
                        seasonGames = seasonGames,
                        seasonLoading = seasonLoading,
                        seasonFailed = seasonFailed,
                        onRetrySeason = onRetrySeason,
                    )
                    2 -> PlayersScreen(
                        favoritePlayers = favoritePlayers,
                        favoriteStats = favoriteStats,
                        jerseyPlayers = jerseyPlayers,
                        playersTeamCode = playersTeamCode,
                        myTeamCode = myTeamCode,
                        loading = jerseyLoading,
                        refreshing = jerseyLoading && jerseyPlayers.isNotEmpty(),
                        onSelectTeam = onSelectPlayersTeam,
                        onRefresh = onRefreshJersey,
                        onAppear = onNeedPlayersTab,
                        onRemoveFavorite = onRemoveFavorite,
                        onFavoriteClick = { fav ->
                            showPlayerSheet = true
                            onRosterPlayerClick(
                                LineupSlot(
                                    batOrder = 0,
                                    name = fav.name,
                                    position = "",
                                    playerCode = fav.code,
                                ),
                            )
                        },
                        onJerseyClick = { p ->
                            showPlayerSheet = true
                            onRosterPlayerClick(
                                LineupSlot(
                                    batOrder = 0,
                                    name = p.name,
                                    position = p.position,
                                    playerCode = p.playerCode,
                                    backNumber = p.backNumber,
                                    hitType = p.hitType,
                                    isPitcher = p.isPitcher || p.position.contains("투수"),
                                ),
                            )
                        },
                    )
                    3 -> StandingsScreen(
                        standings = standings,
                        loadPhase = standingsPhase,
                        teamCard = teamCard,
                        batterLeaders = batterLeaders,
                        pitcherLeaders = pitcherLeaders,
                        myTeamCode = myTeamCode,
                        onOpenLeaders = {
                            onOpenLeadersForTeam(myTeamCode)
                            overlay = Overlay.Leaders
                        },
                        onRefresh = onRefreshStandings,
                        refreshing = isRefreshing,
                        seasonGames = seasonGames,
                        onAppear = onNeedStandingsTab,
                        favoriteCodes = favoriteCodes,
                        onToggleFavorite = { p ->
                            onToggleFavorite(p.playerCode, p.name, p.team)
                        },
                        onLeaderClick = { p ->
                            showPlayerSheet = true
                            onLeaderPlayerClick(p)
                        },
                    )
                    4 -> SettingsScreen(
                        themeMode = themeMode,
                        onThemeModeChange = onThemeModeChange,
                        onCheckUpdate = onCheckUpdate,
                        checkingUpdate = checkingUpdate,
                    )
                }
            }

            if (showPlayerSheet) {
                PlayerDetailSheet(
                    detail = playerDetail,
                    loading = playerLoading,
                    isFavorite = playerDetail?.playerCode?.let { it in favoriteCodes } == true,
                    onToggleFavorite = {
                        val d = playerDetail ?: return@PlayerDetailSheet
                        onToggleFavorite(d.playerCode, d.name, "")
                    },
                    onDismiss = {
                        showPlayerSheet = false
                        onClearPlayer()
                    },
                )
            }
        }
    }
}

private data class BottomTab(val label: String, val icon: ImageVector)

@Composable
private fun CompactBottomBar(selectedTab: Int, onSelectTab: (Int) -> Unit) {
    val tabs = listOf(
        BottomTab("라이브", Icons.Default.Home),
        BottomTab("결과", Icons.AutoMirrored.Filled.List),
        BottomTab("선수", Icons.Default.Person),
        BottomTab("순위", Icons.Default.Star),
        BottomTab("설정", Icons.Default.Settings),
    )
    Box(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 16.dp,
            tonalElevation = 0.dp,
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .selectableGroup()
                    .padding(horizontal = 6.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEachIndexed { index, item ->
                    val selected = selectedTab == index
                    val tint = if (selected) LotteRed else MaterialTheme.colorScheme.onSurfaceVariant
                    Column(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .selectable(
                                selected = selected,
                                role = Role.Tab,
                                onClick = { onSelectTab(index) },
                            )
                            .padding(vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            item.icon,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = tint,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            item.label,
                            fontSize = 10.sp,
                            textAlign = TextAlign.Center,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = tint,
                        )
                    }
                }
            }
        }
    }
}
