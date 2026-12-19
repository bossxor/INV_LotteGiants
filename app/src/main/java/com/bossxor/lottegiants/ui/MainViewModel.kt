package com.bossxor.lottegiants.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.bossxor.lottegiants.data.GiantsRepository
import com.bossxor.lottegiants.data.SharedFetchCanceledException
import com.bossxor.lottegiants.data.StaleLiveSnapshot
import com.bossxor.lottegiants.domain.DayEntryChanges
import com.bossxor.lottegiants.domain.LOTTE_TEAM_CODE
import com.bossxor.lottegiants.domain.FavoritePlayer
import com.bossxor.lottegiants.domain.GameStatus
import com.bossxor.lottegiants.domain.LeaderPlayer
import com.bossxor.lottegiants.domain.LineupSlot
import com.bossxor.lottegiants.domain.LiveSnapshot
import com.bossxor.lottegiants.domain.LotteGameInfo
import com.bossxor.lottegiants.domain.LotteTeamCard
import com.bossxor.lottegiants.domain.MiniGame
import com.bossxor.lottegiants.domain.PitcherLine
import com.bossxor.lottegiants.domain.PlayerDetail
import com.bossxor.lottegiants.domain.EntryDayResult
import com.bossxor.lottegiants.domain.RosterMove
import com.bossxor.lottegiants.domain.StadiumWeather
import com.bossxor.lottegiants.domain.TeamStanding
import com.bossxor.lottegiants.domain.ThemeMode
import com.bossxor.lottegiants.domain.belongsToKboToday
import com.bossxor.lottegiants.domain.cancelLabel
import com.bossxor.lottegiants.domain.focusName
import com.bossxor.lottegiants.domain.inningLabel
import com.bossxor.lottegiants.domain.involvesTeam
import com.bossxor.lottegiants.domain.kboToday
import com.bossxor.lottegiants.domain.teamHomeStadiumName
import com.bossxor.lottegiants.domain.normalizeTeamCode
import com.bossxor.lottegiants.domain.teamKeuboSlug
import com.bossxor.lottegiants.domain.teamLogoUrl
import com.bossxor.lottegiants.widget.WidgetUpdater
import android.util.Log
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

private const val STATE_VIEWING_GAME_ID = "viewing_detail_game_id"

class MainViewModel(app: Application, private val savedStateHandle: SavedStateHandle) : AndroidViewModel(app) {

    private val repo = GiantsRepository.get(app)

    private val _snapshot = MutableStateFlow<LiveSnapshot?>(null)
    val snapshot: StateFlow<LiveSnapshot?> = _snapshot.asStateFlow()

    private val _standings = MutableStateFlow<List<TeamStanding>>(emptyList())
    val standings: StateFlow<List<TeamStanding>> = _standings.asStateFlow()
    private val _standingsPhase = MutableStateFlow(GameLoadPhase.IDLE)
    val standingsPhase: StateFlow<GameLoadPhase> = _standingsPhase.asStateFlow()
    private var standingsJob: Job? = null

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /** 라이브 탭 자동 새로고침 실패 안내 (히스토리·엔트리와 무관) */
    private val _refreshError = MutableStateFlow<String?>(null)
    val refreshError: StateFlow<String?> = _refreshError.asStateFlow()
    /** 사용자가 배너를 닫으면 자동 폴링 실패로 다시 안 띄운다. */
    private var refreshErrorDismissed = false
    /** 공유 조회 취소 시 스냅샷이 비어 있으면 한 번만 짧은 재시도. */
    private var sharedFetchSoftRetried = false

    private val _favoriteStats = MutableStateFlow<Map<String, PlayerDetail>>(emptyMap())
    val favoriteStats: StateFlow<Map<String, PlayerDetail>> = _favoriteStats.asStateFlow()
    private var favoriteStatsJob: Job? = null

    private val calendarController = CalendarController(viewModelScope, repo, ::currentTeamCode)
    val daySchedule: StateFlow<DayScheduleStatus> = calendarController.daySchedule.asStateFlow()
    private val _dayGames = calendarController.dayGames
    val dayGames: StateFlow<List<MiniGame>> = _dayGames.asStateFlow()

    private val _dayGamesLoading = calendarController.loading
    val dayGamesLoading: StateFlow<Boolean> = _dayGamesLoading.asStateFlow()

    private val _resultsToday = MutableStateFlow(kboToday())
    val resultsToday: StateFlow<LocalDate> = _resultsToday.asStateFlow()
    private val _selectedDate = MutableStateFlow(_resultsToday.value)
    val selectedDate: StateFlow<LocalDate> = _selectedDate.asStateFlow()
    /** 결과 탭에서 날짜를 고르면 false. 오전 5시 경계에 '오늘'을 따라간다. */
    private var followKboToday = true

    internal val monthSchedule = calendarController.monthSchedule.asStateFlow()

    private val _calendarMonth = calendarController.month
    val calendarMonth: StateFlow<YearMonth> = _calendarMonth.asStateFlow()

    private val weatherRequests = LatestRequest(viewModelScope)
    private var requestedWeather: Pair<String, String>? = null
    private val _weather = MutableStateFlow<StadiumWeather?>(null)
    val weather: StateFlow<StadiumWeather?> = _weather.asStateFlow()

    private val entryController = EntryController(viewModelScope, repo)
    private val _entryDate = entryController.date
    val entryDate: StateFlow<LocalDate> = _entryDate.asStateFlow()

    private val _dayEntry = entryController.changes
    val dayEntry: StateFlow<DayEntryChanges?> = _dayEntry.asStateFlow()

    private val _entryLoading = entryController.loading
    val entryLoading: StateFlow<Boolean> = _entryLoading.asStateFlow()
    val entryFailed: StateFlow<Boolean> = entryController.failed.asStateFlow()

    private val _entryChangeDates = entryController.dates
    val entryChangeDates: StateFlow<Set<LocalDate>> = _entryChangeDates.asStateFlow()

    private val _recentEntries = entryController.recent
    val recentEntries: StateFlow<List<EntryDayResult>> = _recentEntries.asStateFlow()

    private val focusedTeamTrend = FocusedTeamTrend<LotteTeamCard>(viewModelScope) { teamCode ->
        repo.fetchTeamCard(teamKeuboSlug(teamCode))
    }
    internal val teamCard = focusedTeamTrend.selection

    private val _batterLeaders = MutableStateFlow<List<LeaderPlayer>>(emptyList())
    val batterLeaders: StateFlow<List<LeaderPlayer>> = _batterLeaders.asStateFlow()

    private val _pitcherLeaders = MutableStateFlow<List<LeaderPlayer>>(emptyList())
    val pitcherLeaders: StateFlow<List<LeaderPlayer>> = _pitcherLeaders.asStateFlow()

    private val playerController = PlayerDetailController(viewModelScope, repo) { _snapshot.value?.lotteGame?.gameId }
    private val _playerDetail = playerController._playerDetail
    val playerDetail: StateFlow<PlayerDetail?> = _playerDetail.asStateFlow()

    private val _playerLoading = playerController._playerLoading
    val playerLoading: StateFlow<Boolean> = _playerLoading.asStateFlow()

    val favoritePlayers: StateFlow<List<FavoritePlayer>> = repo.store.favoritePlayersFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val favoriteCodes: StateFlow<Set<String>> = favoritePlayers
        .map { list -> list.map { it.code }.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val themeMode: StateFlow<ThemeMode> = repo.store.themeModeFlow
        .map { runCatching { ThemeMode.valueOf(it) }.getOrDefault(ThemeMode.SYSTEM) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)

    val myTeamCode: StateFlow<String> = repo.store.myTeamCodeFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, LOTTE_TEAM_CODE)

    private val _secondsUntilRefresh = MutableStateFlow(POLL_LIVE_SEC)
    val secondsUntilRefresh: StateFlow<Int> = _secondsUntilRefresh.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _viewingGame = MutableStateFlow<LotteGameInfo?>(null)
    val viewingGame: StateFlow<LotteGameInfo?> = _viewingGame.asStateFlow()

    private val _viewingLoading = MutableStateFlow(false)
    val viewingLoading: StateFlow<Boolean> = _viewingLoading.asStateFlow()
    private val _viewingFailedGameId = MutableStateFlow<String?>(null)
    val viewingFailedGameId: StateFlow<String?> = _viewingFailedGameId.asStateFlow()

    private val _resultsTeamCode = MutableStateFlow("")
    val resultsTeamCode: StateFlow<String> = _resultsTeamCode.asStateFlow()

    private val _seasonGames = MutableStateFlow<List<MiniGame>>(emptyList())
    val seasonGames: StateFlow<List<MiniGame>> = _seasonGames.asStateFlow()

    private val _seasonLoading = MutableStateFlow(false)
    val seasonLoading: StateFlow<Boolean> = _seasonLoading.asStateFlow()

    private val rosterController = PlayerRosterController(viewModelScope, repo)
    private val _jerseyPlayers = rosterController.players
    val jerseyPlayers: StateFlow<List<com.bossxor.lottegiants.domain.EntryPlayer>> = _jerseyPlayers.asStateFlow()

    private val _jerseyLoading = rosterController.loading
    val jerseyLoading: StateFlow<Boolean> = _jerseyLoading.asStateFlow()

    private val _playersTeamCode = rosterController.team
    val playersTeamCode: StateFlow<String> = _playersTeamCode.asStateFlow()

    private val _overlayTeamCode = MutableStateFlow(LOTTE_TEAM_CODE)
    val overlayTeamCode: StateFlow<String> = _overlayTeamCode.asStateFlow()

    private val teamHistory = TeamHistoryController<LotteTeamCard>(viewModelScope) { teamCode ->
        repo.fetchTeamCard(teamKeuboSlug(teamCode))
    }
    internal val overlayTeamCard = teamHistory.selection

    private var viewingGameId: String? = null
    private var viewingGeneration = Any()
    private enum class RelaySlot { OVERLAY, LIVE, NEXT }
    private data class RelayTarget(val gameId: String, val slot: RelaySlot)
    private val relayRequests = RelayRequestGate<RelayTarget>()

    private var pollJob: Job? = null
    private var seasonJob: Job? = null
    private val _seasonFailed = MutableStateFlow(false)
    val seasonFailed: StateFlow<Boolean> = _seasonFailed.asStateFlow()
    private var seasonLoadedYear: Int? = null
    private var seasonRequestedYear: Int? = null

    init {
        viewModelScope.launch {
            myTeamCode.collect { focusedTeamTrend.focusChanged(normalizeTeamCode(it)) }
        }
        val detailGenerationAtStartup = viewingGeneration
        viewModelScope.launch {
            val cached = repo.store.loadSnapshot()
            if (_snapshot.value == null) _snapshot.value = cached
            restoredDetailGame(savedStateHandle[STATE_VIEWING_GAME_ID],
                navigationUnchanged = viewingGeneration === detailGenerationAtStartup)
                ?.let { openGame(it, restoringDetail = true) }
            refreshWeatherFromSnapshot(_snapshot.value)
        }
        viewModelScope.launch {
            favoritePlayers.collect { list ->
                loadFavoriteStats(list)
            }
        }
    }

    fun startPolling() {
        if (pollJob?.isActive == true) return
        pollJob = viewModelScope.launch {
            while (isActive) {
                refreshOnce()
                val wait = pollIntervalSec()
                for (left in wait downTo 1) {
                    _secondsUntilRefresh.value = left
                    delay(1_000L)
                    if (!isActive) return@launch
                }
                _secondsUntilRefresh.value = 0
            }
        }
    }

    private fun pollIntervalSec(): Int {
        val live = _snapshot.value?.lotteGame?.status == GameStatus.LIVE
        return if (live) POLL_LIVE_SEC else POLL_IDLE_SEC
    }

    fun ensureStandingsTab() {
        if (_standings.value.isEmpty()) {
            refreshStandings(force = false)
        } else {
            ensureSeasonGames()
            ensureLeaders()
        }
    }

    fun ensureResultsTab() {
        if (_dayGames.value.isEmpty()) loadGamesForDate(_selectedDate.value)
        if (!calendarController.monthSchedule.value.let { it.month == _calendarMonth.value && it.phase == GameLoadPhase.READY }) loadMonthGames(_calendarMonth.value)
    }

    fun ensurePlayersTab() {
        val code = _playersTeamCode.value.ifBlank { currentTeamCode() }
        if (_jerseyPlayers.value.isEmpty() || _playersTeamCode.value != code) {
            loadJerseyRoster(code, force = false)
        } else {
            loadJerseyRoster(code, force = false, backgroundOnly = true)
        }
    }

    fun setPlayersTeam(code: String) {
        val next = code.trim().uppercase()
        if (_playersTeamCode.value == next && _jerseyPlayers.value.isNotEmpty()) {
            loadJerseyRoster(next, force = false, backgroundOnly = true)
            return
        }
        loadJerseyRoster(next, force = false)
    }

    fun refreshJerseyRoster() {
        loadJerseyRoster(_playersTeamCode.value.ifBlank { currentTeamCode() }, force = true)
        loadFavoriteStats(favoritePlayers.value)
    }

    private fun loadJerseyRoster(teamCode: String, force: Boolean, backgroundOnly: Boolean = false) {
        rosterController.load(teamCode.ifBlank { currentTeamCode() }, force, backgroundOnly)
    }

    fun ensureLeaders() {
        if (_batterLeaders.value.isNotEmpty() && _pitcherLeaders.value.isNotEmpty()) return
        viewModelScope.launch {
            runCatching { repo.fetchLeaders(false) }.onSuccess { _batterLeaders.value = it }
            runCatching { repo.fetchLeaders(true) }.onSuccess { _pitcherLeaders.value = it }
        }
    }

    fun stopPolling() {
        pollJob?.cancel()
        pollJob = null
    }

    fun refreshNow() {
        val trendRequest = focusedTeamTrend.refresh(normalizeTeamCode(currentTeamCode()))
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                refreshOnce(force = true)
                trendRequest.join()
            } finally {
                _isRefreshing.value = false
                stopPolling()
                startPolling()
            }
        }
    }

    fun selectLiveGame(gameId: String) {
        if (gameId.isBlank()) return
        backToLotte()
        viewModelScope.launch {
            repo.store.setPreferredLiveGameId(gameId)
            refreshNow()
        }
    }

    fun refreshStandings() = refreshStandings(force = true)

    private fun refreshStandings(force: Boolean) {
        if (standingsJob?.isActive == true) return
        val trendRequest = focusedTeamTrend.refresh(normalizeTeamCode(currentTeamCode()))
        _standingsPhase.value = GameLoadPhase.LOADING
        standingsJob = viewModelScope.launch {
            _isRefreshing.value = true
            try {
                try {
                    _standings.value = repo.fetchStandings(force = force)
                    _standingsPhase.value = GameLoadPhase.READY
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _standingsPhase.value = GameLoadPhase.FAILED
                }
                trendRequest.join()
                runCatching { repo.fetchLeaders(false) }
                    .onSuccess { _batterLeaders.value = it }
                    .onFailure { _error.value = it.message }
                runCatching { repo.fetchLeaders(true) }
                    .onSuccess { _pitcherLeaders.value = it }
                    .onFailure { _error.value = it.message }
                ensureSeasonGames(force = true)
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    fun refreshDayGames() {
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                fetchDayGames(_selectedDate.value, fresh = true)
                calendarController.loadMonth(_calendarMonth.value).join()
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    fun loadPlayerByCode(playerCode: String, name: String = "") = playerController.loadPlayerByCode(playerCode, name)

    fun loadPlayerFromLeader(player: LeaderPlayer) = playerController.loadPlayerFromLeader(player)

    fun loadPitcherDetail(p: PitcherLine) = playerController.loadPitcherDetail(p)

    fun toggleFavorite(code: String, name: String = "", team: String = "") {
        if (code.isBlank()) return
        viewModelScope.launch { repo.store.toggleFavorite(code, name, team) }
    }

    fun removeFavorite(code: String) {
        if (code.isBlank()) return
        viewModelScope.launch { repo.store.removeFavorite(code) }
    }

    fun clearRefreshError() {
        _refreshError.value = null
        refreshErrorDismissed = true
    }

    private fun loadFavoriteStats(list: List<FavoritePlayer>) {
        favoriteStatsJob?.cancel()
        if (list.isEmpty()) {
            _favoriteStats.value = emptyMap()
            return
        }
        favoriteStatsJob = viewModelScope.launch {
            val codes = list.map { it.code }.toSet()
            val out = _favoriteStats.value.filterKeys { it in codes }.toMutableMap()
            _favoriteStats.value = out.toMap()
            for (fav in list) {
                if (fav.code.isBlank()) continue
                val detail = try {
                    repo.fetchPlayerDetail(fav.code)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    continue
                }
                ensureActive()
                out[fav.code] = detail
                _favoriteStats.value = out.toMap()
            }
        }
    }

    suspend fun refreshOnce(force: Boolean = false) {
        val today = kboToday()
        _resultsToday.value = today
        if (followKboToday) {
            if (_selectedDate.value != today) {
                _selectedDate.value = today
                val ym = YearMonth.from(today)
                if (ym != _calendarMonth.value) {
                    _calendarMonth.value = ym
                    loadMonthGames(ym)
                }
                loadGamesForDate(today)
            }
        }
        val staleGame = _snapshot.value?.lotteGame?.let { !it.belongsToKboToday() } == true
        runCatching {
            if (!force && !staleGame && _snapshot.value?.lotteGame?.status == GameStatus.LIVE) repo.refreshLiveSnapshot(reportStale = true)
            else repo.refreshSnapshotOrReportStale(force || staleGame)
        }
            .onSuccess {
                _snapshot.value = it
                _refreshError.value = null
                refreshErrorDismissed = false
                sharedFetchSoftRetried = false
                WidgetUpdater.updateAll(getApplication())
                if (_selectedDate.value == kboToday()) {
                    syncTodayGamesFromSnapshot(it)
                }
                refreshWeatherFromSnapshot(it)
                refreshViewingGame()
            }
            .onFailure { e ->
                if (e is CancellationException) throw e
                val sharedCancel = e is SharedFetchCanceledException ||
                    e.message?.startsWith("공유 조회") == true
                if (sharedCancel) {
                    Log.d("LiveVM", "shared fetch canceled; soft retry", e)
                    if (_snapshot.value == null && !sharedFetchSoftRetried) {
                        sharedFetchSoftRetried = true
                        delay(400)
                        if (_snapshot.value == null) refreshOnce(force = false)
                    }
                    return@onFailure
                }
                Log.e("LiveVM", "refreshOnce", e)
                val retained = (e as? StaleLiveSnapshot)?.snapshot
                if (_snapshot.value == null && retained?.let {
                        normalizeTeamCode(it.myTeamCode) == normalizeTeamCode(currentTeamCode()) &&
                            (it.lotteGame != null || it.nextLotteGame != null)
                    } == true) {
                    _snapshot.value = retained
                }
                val snap = _snapshot.value
                if (snap == null) {
                    _refreshError.value = e.message ?: "경기를 불러오지 못했습니다."
                    return@onFailure
                }
                val whenStr = java.text.SimpleDateFormat("HH:mm", java.util.Locale.KOREA)
                    .format(java.util.Date(snap.updatedAtMillis.coerceAtLeast(0L)))
                val msg = "오프라인 · 마지막 갱신 $whenStr"
                // 수동 새로고침 실패는 항상, 자동은 닫기 전 한 번만
                if (force || !refreshErrorDismissed) {
                    _refreshError.value = msg
                }
            }
    }

    /** 이미 라이브에 표시 중인 경기만 홈을 재사용하고, 나머지는 요청한 상세를 유지한다. */
    fun openGame(gameId: String) = openGame(gameId, restoringDetail = false)

    private fun openGame(gameId: String, restoringDetail: Boolean) {
        if (gameId.isBlank()) return
        if (useHomeGameSelection(gameId, _snapshot.value, restoringDetail)) {
            selectLiveGame(gameId)
            return
        }
        savedStateHandle[STATE_VIEWING_GAME_ID] = gameId
        val generation = Any()
        viewingGeneration = generation
        viewingGameId = gameId
        _viewingGame.value = null
        _viewingFailedGameId.value = null
        relayRequests.reset()
        viewModelScope.launch {
            _viewingLoading.value = true
            try {
                val fetched = try {
                    repo.fetchGameDetail(gameId)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
                if (viewingGeneration !== generation || viewingGameId != gameId) return@launch
                if (fetched != null) {
                    _viewingGame.value = fetched
                } else {
                    viewingGameId = null
                    _viewingFailedGameId.value = gameId
                }
            } finally {
                if (viewingGeneration === generation) _viewingLoading.value = false
            }
        }
    }

    fun backToLotte() {
        savedStateHandle.remove<String>(STATE_VIEWING_GAME_ID)
        viewingGeneration = Any()
        viewingGameId = null
        _viewingGame.value = null
        _viewingLoading.value = false
        _viewingFailedGameId.value = null
        relayRequests.reset()
    }

    private fun relayTarget(gameId: String): RelayTarget? {
        if (gameId.isBlank()) return null
        if (viewingGameId != null) {
            // The open request owns the overlay; its returned relay ID may be canonicalized
            // from a raw KBO request ID. Open/back clear the card and reset relay generations.
            return RelayTarget(gameId, RelaySlot.OVERLAY)
                .takeIf { _viewingGame.value?.gameId == gameId }
        }
        val snapshot = _snapshot.value ?: return null
        return when (gameId) {
            snapshot.lotteGame?.gameId -> RelayTarget(gameId, RelaySlot.LIVE)
            snapshot.nextLotteGame?.gameId -> RelayTarget(gameId, RelaySlot.NEXT)
            else -> null
        }
    }

    private fun relayCard(target: RelayTarget): LotteGameInfo? =
        when (target.slot) {
            RelaySlot.OVERLAY -> _viewingGame.value
            RelaySlot.LIVE -> _snapshot.value?.lotteGame
            RelaySlot.NEXT -> _snapshot.value?.nextLotteGame
        }?.takeIf { it.gameId == target.gameId }

    /** 중계 탭을 열 때 지난 이닝 문자중계를 한 번에 합친다. */
    private val _incompleteRelayGame = MutableStateFlow<String?>(null)
    val incompleteRelayGame: StateFlow<String?> = _incompleteRelayGame.asStateFlow()

    fun ensureFullRelay(gameId: String) {
        val target = relayTarget(gameId) ?: return
        val seed = relayCard(target) ?: return
        val ticket = relayRequests.begin(target) ?: return
        viewModelScope.launch {
            try {
                val archive = repo.expandFullRelay(seed)
                relayRequests.publishIfCurrent(ticket, current = { requested ->
                    if (relayTarget(gameId) == requested) relayCard(requested) else null
                }) { latest ->
                    _incompleteRelayGame.value = if (archive?.complete == true ||
                        (archive != null && latest.status == GameStatus.BEFORE && latest.inning <= 0)
                    ) null else gameId
                    val selectedArchive = archive ?: return@publishIfCurrent
                    val expanded = selectedArchive.game
                    // Expanded archive replaces corrected prior plays, but newer live/current
                    // inning records in the active view take precedence.
                    val verifiedPast = selectedArchive.verifiedInnings.filter { it < latest.inning }.toSet()
                    val texts = (latest.recentTexts.filter { it.inning >= latest.inning } +
                        expanded.recentTexts + latest.recentTexts.filterNot { it.inning in verifiedPast })
                        .distinctBy { Triple(it.inning, it.isTopInning, it.seqno) }
                        .sortedByDescending { it.seqno }
                    val representedInnings = latest.pitchLocations.filter { it.inning >= latest.inning }
                        .mapTo(mutableSetOf()) { it.inning }
                    val archiveInnings = expanded.pitchLocations.mapTo(verifiedPast.toMutableSet()) { it.inning }
                    val pitches = expanded.pitchLocations.filter { it.inning !in representedInnings } +
                        latest.pitchLocations.filter { it.inning in representedInnings || it.inning !in archiveInnings }
                    val withHistory = latest.copy(recentTexts = texts, pitchLocations = pitches)
                    when (target.slot) {
                        RelaySlot.OVERLAY -> _viewingGame.value = withHistory
                        RelaySlot.LIVE -> _snapshot.value = _snapshot.value?.copy(lotteGame = withHistory)
                        RelaySlot.NEXT -> _snapshot.value = _snapshot.value?.copy(nextLotteGame = withHistory)
                    }
                }
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                if (relayRequests.isCurrent(ticket)) _incompleteRelayGame.value = gameId
                Log.w("LiveVM", "full relay load failed", failure)
            } finally {
                // A later revisit requests the archive again to pick up official corrections.
                relayRequests.finish(ticket, applied = false)
            }
        }
    }

    private suspend fun refreshViewingGame() {
        val id = viewingGameId ?: return
        val generation = viewingGeneration
        // The initial detail request owns the screen until it succeeds, fails or is canceled.
        if (_viewingLoading.value) return
        val existing = _viewingGame.value
        if (existing != null && (existing.status == GameStatus.ENDED || existing.status == GameStatus.CANCELED)) {
            return
        }
        runCatching { repo.fetchGameDetail(id) }.onSuccess { g ->
            if (g != null && viewingGeneration === generation && viewingGameId == id) _viewingGame.value = g
        }
    }

    fun selectDate(date: LocalDate) {
        followKboToday = date == kboToday()
        _selectedDate.value = date
        val ym = YearMonth.from(date)
        if (ym != _calendarMonth.value) loadMonthGames(ym)
        loadGamesForDate(date)
    }

    fun selectCalendarMonth(month: YearMonth) {
        _calendarMonth.value = month
        loadMonthGames(month)
    }

    fun loadGamesForDate(date: LocalDate) { calendarController.loadDay(date) }
    fun loadMonthGames(month: YearMonth) { calendarController.loadMonth(month) }
    private suspend fun fetchDayGames(date: LocalDate, fresh: Boolean = false) { calendarController.loadDay(date, fresh).join() }

    fun setResultsTeam(code: String) {
        _resultsTeamCode.value = code
        if (code.isNotBlank()) ensureSeasonGames()
    }

    fun ensureSeasonGames() = ensureSeasonGames(force = false)
    fun refreshSeasonGames() = ensureSeasonGames(force = true)

    private fun ensureSeasonGames(force: Boolean) {
        val year = kboToday().let { if (it.monthValue < 3) it.year - 1 else it.year }
        if (seasonJob?.isActive == true && seasonRequestedYear == year) return
        if (!force && seasonLoadedYear == year && _seasonGames.value.isNotEmpty() && !_seasonFailed.value) return
        seasonRequestedYear = year
        seasonJob?.cancel()
        if (seasonLoadedYear != year) _seasonGames.value = emptyList()
        _seasonFailed.value = false
        seasonJob = viewModelScope.launch {
            _seasonLoading.value = true
            try {
                val coverage = repo.fetchGamesForSeason(year)
                if (seasonRequestedYear == year && isActive) {
                    _seasonGames.value = coverage.games
                    seasonLoadedYear = year
                    _seasonFailed.value = coverage.unverifiedDates.isNotEmpty()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (seasonRequestedYear == year) {
                    _seasonFailed.value = true
                }
            } finally {
                if (seasonRequestedYear == year) _seasonLoading.value = false
            }
        }
    }

    fun openTeamHistory(code: String) {
        val teamCode = normalizeTeamCode(code)
        teamHistory.open(teamCode)
        _overlayTeamCode.value = teamCode
    }

    fun openLeadersForTeam(code: String) {
        _overlayTeamCode.value = code.ifBlank { LOTTE_TEAM_CODE }
        ensureLeaders()
    }

    fun openEntrySmart() = openEntryForTeam(LOTTE_TEAM_CODE)

    fun openEntryForTeam(teamCode: String) {
        val code = teamCode.ifBlank { LOTTE_TEAM_CODE }
        _overlayTeamCode.value = code
        entryController.open(code)
    }
    fun selectEntryDate(date: LocalDate) = entryController.select(date)
    fun loadEntryForDate(date: LocalDate) { entryController.load(date) }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repo.store.setThemeMode(mode.name) }
    }

    fun loadPlayerDetail(slot: LineupSlot, gameId: String?) = playerController.loadPlayerDetail(slot, gameId)

    fun clearPlayerDetail() = playerController.clearPlayerDetail()

    private fun refreshWeatherFromSnapshot(snap: LiveSnapshot?) {
        val stadium = snap?.lotteGame?.stadium
            ?: snap?.nextLotteGame?.stadium
            ?: teamHomeStadiumName(snap?.myTeamCode ?: currentTeamCode())
        val target = (snap?.myTeamCode ?: currentTeamCode()) to stadium
        if (requestedWeather == target && weatherRequests.active) return
        if (requestedWeather != target) _weather.value = null
        requestedWeather = target
        val gameId = snap?.lotteGame?.gameId ?: snap?.nextLotteGame?.gameId
        weatherRequests.launch {
            result { repo.fetchStadiumWeather(stadium, target.first) }.onSuccess {
                if (normalizeTeamCode(currentTeamCode()) != normalizeTeamCode(target.first)) return@onSuccess
                _weather.value = it
                repo.store.setWeatherForSelection(it, target.first, gameId)
            }
        }
    }

    private fun syncTodayGamesFromSnapshot(snap: LiveSnapshot) {
        val liveById = buildMap {
            snap.lotteGame?.let { put(it.gameId, it.toResultsMini()) }
            snap.otherGames.forEach { g ->
                put(
                    g.gameId,
                    if (g.status != GameStatus.CANCELED) g else g.copy(statusText = g.cancelLabel),
                )
            }
        }
        if (liveById.isEmpty()) return
        val current = _dayGames.value
        if (current.isEmpty()) return
        _dayGames.value = sortMyTeamFirst(
            current.map { g -> liveById[g.gameId]?.let { live -> g.mergeLive(live) } ?: g },
            snap.myTeamCode.ifBlank { currentTeamCode() },
        )
    }

    private fun LotteGameInfo.toResultsMini(): MiniGame {
        val name = focusName()
        val code = focusTeamCode.ifBlank { LOTTE_TEAM_CODE }
        val logo = lotteLogoUrl.ifBlank { teamLogoUrl(code) }
        return MiniGame(
            gameId = gameId,
            homeName = if (isHome) name else opponentName,
            awayName = if (isHome) opponentName else name,
            homeScore = if (isHome) lotteScore else opponentScore,
            awayScore = if (isHome) opponentScore else lotteScore,
            status = status,
            statusText = when {
                status == GameStatus.CANCELED -> cancelLabel
                status == GameStatus.LIVE -> inningLabel.ifBlank { statusText }
                else -> statusText
            },
            cancelReason = cancelReason,
            stadium = stadium,
            startTime = startTime,
            homeLogoUrl = if (isHome) logo else opponentLogoUrl,
            awayLogoUrl = if (isHome) opponentLogoUrl else logo,
            homeStarter = if (isHome) lotteStartingPitcher else opponentStartingPitcher,
            awayStarter = if (isHome) opponentStartingPitcher else lotteStartingPitcher,
            broadChannel = broadChannel,
            winPitcherName = winPitcherName,
            losePitcherName = losePitcherName,
            gameDate = gameDate,
            homeTeamCode = if (isHome) code else opponentCode,
            awayTeamCode = if (isHome) opponentCode else code,
            doubleHeaderNo = doubleHeaderNo,
        )
    }

    private fun MiniGame.mergeLive(live: MiniGame): MiniGame {
        val mergedStatusText = when {
            live.status == GameStatus.LIVE && live.statusText.contains("회") -> live.statusText
            live.status == GameStatus.LIVE && statusText.contains("회") -> statusText
            live.statusText.isNotBlank() && live.statusText != "진행 중" -> live.statusText
            else -> statusText
        }
        return copy(
            homeScore = live.homeScore,
            awayScore = live.awayScore,
            status = live.status,
            statusText = mergedStatusText,
            cancelReason = live.cancelReason.ifBlank { cancelReason },
            homeStarter = live.homeStarter.ifBlank { homeStarter },
            awayStarter = live.awayStarter.ifBlank { awayStarter },
            winPitcherName = live.winPitcherName.ifBlank { winPitcherName },
            losePitcherName = live.losePitcherName.ifBlank { losePitcherName },
            broadChannel = live.broadChannel.ifBlank { broadChannel },
            doubleHeaderNo = if (live.doubleHeaderNo > 0) live.doubleHeaderNo else doubleHeaderNo,
            isSuspended = live.isSuspended,
            resumeTime = live.resumeTime.ifBlank { resumeTime },
        )
    }

    private fun currentTeamCode(): String =
        myTeamCode.value.ifBlank { _snapshot.value?.myTeamCode.orEmpty().ifBlank { LOTTE_TEAM_CODE } }

    companion object {
        const val POLL_LIVE_SEC = 10
        const val POLL_IDLE_SEC = 45

        fun sortMyTeamFirst(games: List<MiniGame>, teamCode: String = LOTTE_TEAM_CODE): List<MiniGame> =
            games.sortedByDescending { it.involvesTeam(teamCode) }

        fun sortLotteFirst(games: List<MiniGame>): List<MiniGame> = sortMyTeamFirst(games, LOTTE_TEAM_CODE)
    }
}
