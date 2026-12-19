package com.bossxor.lottegiants.data

import android.content.Context
import com.bossxor.lottegiants.domain.GamePreview
import com.bossxor.lottegiants.domain.resolveStadiumCoord
import com.bossxor.lottegiants.domain.GameStatus
import com.bossxor.lottegiants.domain.isPostseason
import com.bossxor.lottegiants.domain.LOTTE_TEAM_CODE
import com.bossxor.lottegiants.domain.LeaderPlayer
import com.bossxor.lottegiants.domain.LineupSlot
import com.bossxor.lottegiants.domain.LiveSnapshot
import com.bossxor.lottegiants.domain.LotteGameInfo
import com.bossxor.lottegiants.domain.LotteTeamCard
import com.bossxor.lottegiants.domain.MiniGame
import com.bossxor.lottegiants.domain.PitcherLine
import com.bossxor.lottegiants.domain.TeamStanding
import com.bossxor.lottegiants.domain.WinProb
import com.bossxor.lottegiants.domain.WinProbPoint
import com.bossxor.lottegiants.domain.cancelDisplayLabel
import com.bossxor.lottegiants.domain.estimateLotteWinProb
import com.bossxor.lottegiants.domain.teamHomeStadiumName
import com.bossxor.lottegiants.domain.teamKeuboSlug
import com.bossxor.lottegiants.domain.remainingGames
import com.bossxor.lottegiants.domain.seasonLength
import com.bossxor.lottegiants.domain.widgetRaceLine
import com.bossxor.lottegiants.domain.gameCountdownLabel
import com.bossxor.lottegiants.domain.isCanceledGame
import com.bossxor.lottegiants.domain.belongsToKboToday
import com.bossxor.lottegiants.domain.kboToday
import com.bossxor.lottegiants.domain.snapshotStaleForKboDay
import com.bossxor.lottegiants.domain.normalizedIfCanceled
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import android.util.Log
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException

class GiantsRepository private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val api: NaverSportsApi = NaverSportsApi.create()
    private val weatherApi: WeatherApi = WeatherApi.create()
    private val kboApi: KboMobileApi = KboMobileApi.create()
    private val kboOfficialApi: KboOfficialApi = KboOfficialApi.create()
    private val keuboApi: KeuboApi = KeuboApi.create()
    private val rutaApi: RutaApi = RutaApi.create()
    val store = SnapshotStore(appContext)

    private val snapshots = SnapshotCoordinator(store::loadSnapshot, store::saveSelectedSnapshot, {
        SnapshotIdentity(store.myTeamCode(), store.preferredLiveGameId(), kboToday().toString())
    })
    private val metadataScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
    private val metadataLock = Any()
    private var metadataJob: kotlinx.coroutines.Job? = null
    private val schedules = ScheduleSource(kboOfficialApi)
    private val relays = RelaySource(api)
    private val rosters = RosterSource(api, kboApi, keuboApi, store, ::fetchLeaders)
    private val previews = PreviewSource(api)
    private val weather = WeatherSource(weatherApi)
    private val players = PlayerSource(api, keuboApi, relays, previews, store, ::fetchLeaders)
    @Volatile private var snapshotFailCount = 0
    @Volatile private var snapshotCooldownUntil = 0L


    @Volatile private var lastRutaAt = 0L
    @Volatile private var lastRutaGameId = ""
    @Volatile private var lastRutaExtras = RutaGameExtras(connected = false)


    private var standingsCache: Pair<Long, List<TeamStanding>>? = null

    /** 일정·순위 캐시는 두고, 팀 전환 때 스냅샷·중계·루타만 비운다. */
    suspend fun clearTeamCaches() {
        snapshots.invalidate()
        relays.clear()
        lastRutaAt = 0L
        lastRutaGameId = ""
        lastRutaExtras = RutaGameExtras(connected = false)
        snapshotFailCount = 0
        snapshotCooldownUntil = 0L
    }

    /**
     * KBO 공식 일정을 1차 소스로 오늘·어제·최근 21일·향후 14일을 읽고,
     * 네이버 문자중계로 라인업·투구 위치 등 KBO에 없는 항목만 보완한다.
     *
     * [force]가 아니면 방금 받은 스냅샷(4초 이내)을 재사용한다.
     * 앱·서비스·위젯이 동시에 호출해도 네트워크는 한 번만 탄다.
     * 연속 실패 시 잠시 쉬고, 마지막 성공 스냅샷을 돌려 알림·위젯이 멈추지 않게 한다.
     */
    suspend fun refreshSnapshot(force: Boolean = false): LiveSnapshot =
        try { refreshSnapshotOrReportStale(force) }
        catch (offline: StaleLiveSnapshot) { offline.snapshot }

    internal suspend fun refreshSnapshotOrReportStale(force: Boolean): LiveSnapshot =
        snapshots.refresh(SnapshotKind.FULL, force, SNAPSHOT_FRESH_MS) {
            val stale = lastKnownSnapshot()
            if (stale != null && !force && System.currentTimeMillis() < snapshotCooldownUntil) {
                throw StaleLiveSnapshot(stale)
            }
            try {
                fetchFreshSnapshot().also { snapshotFailCount = 0; snapshotCooldownUntil = 0L }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                Log.e(TAG, "refreshSnapshot failed", e)
                snapshotFailCount += 1
                snapshotCooldownUntil = System.currentTimeMillis() + snapshotBackoffMs(snapshotFailCount)
                val todayOnly = try { fetchTodayOnlySnapshot() } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { null }
                when {
                    todayOnly?.lotteGame != null || todayOnly?.nextLotteGame != null -> todayOnly!!
                    stale?.lotteGame != null || stale?.nextLotteGame != null -> throw StaleLiveSnapshot(stale, e)
                    todayOnly != null -> todayOnly
                    stale != null -> throw StaleLiveSnapshot(stale, e)
                    else -> throw StaleLiveSnapshot(emptyFocusSnapshot(), e)
                }
            }
        }

    /** 화면·서비스·위젯이 같은 LIVE 갱신을 공유하고 보조 자료는 별도 주기로 보완한다. */
    suspend fun refreshLiveSnapshot(reportStale: Boolean = false): LiveSnapshot {
        val previous = lastKnownSnapshot()
        if (previous?.lotteGame?.status != GameStatus.LIVE || snapshotStaleForKboDay(previous.updatedAtMillis)) {
            return if (reportStale) refreshSnapshotOrReportStale(false) else refreshSnapshot()
        }
        refreshMetadataInBackground()
        return try {
            snapshots.refresh(SnapshotKind.LIVE, false, SNAPSHOT_FRESH_MS) {
                val prev = lastKnownSnapshot() ?: previous
                val today = kboToday()
                val games = fetchKboGamesFresh(today)
                val stored = store.myTeamCode()
                val (focus, selected) = pickPostseasonOrTeamGame(games, store.preferredLiveGameId(), stored)
                if (selected == null) throw StaleLiveSnapshot(prev)
                val official = selected.toLotteBase(focus)
                val cursor = com.bossxor.lottegiants.domain.LiveEventCursor.decode(store.liveEventCursor())
                val recover = cursor.inning.takeIf { cursor.gameId == official.gameId }
                val relay = fetchLiveRelay(official.gameId, recover)
                val (game, series) = assembleLiveRefresh(prev, official, relay)
                val (liveGames, others) = splitTodayLiveGames(games, stored)
                prev.copy(updatedAtMillis = System.currentTimeMillis(), lotteGame = game,
                    todayLotteGames = kboToMiniGames(today, liveGames),
                    otherGames = kboToMiniGames(today, others),
                    myTeamCode = stored,
                    pitchLocations = game.pitchLocations,
                    winProbSeries = series)
            }
        } catch (offline: StaleLiveSnapshot) {
            if (reportStale) throw offline
            offline.snapshot
        }
    }

    /** 라이브는 점수만 기다린다. 프리뷰·순위·날씨는 최대 1분 간격의 별도 작업이다. */
    private fun refreshMetadataInBackground() = synchronized(metadataLock) {
        if (metadataJob?.isActive == true) return@synchronized
        metadataJob = metadataScope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            try {
                if (snapshots.fresh(SnapshotKind.FULL, 60_000L) == null) refreshSnapshot()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { Log.w(TAG, "metadata refresh failed", e) }
        }.also { it.start() }
    }

    private suspend fun lastKnownSnapshot(): LiveSnapshot? = snapshots.latest()

    private fun snapshotBackoffMs(fails: Int): Long = when {
        fails <= 1 -> 15_000L
        fails == 2 -> 30_000L
        fails == 3 -> 60_000L
        else -> 120_000L
    }

    private suspend fun kboSeasonWindow(today: LocalDate): List<KboOfficialGame> = schedules.seasonWindow(today)

    /** 전체 스냅샷이 깨져도 오늘 내 팀 경기는 보여 준다. */
    private suspend fun fetchTodayOnlySnapshot(): LiveSnapshot {
        val stored = runCatching { store.myTeamCode() }.getOrDefault(LOTTE_TEAM_CODE)
        val today = kboToday()
        val games = fetchKboGames(today)
        val (focus, kbo) = pickPostseasonOrTeamGame(games, null, stored)
        val lotte = kbo?.toLotteBase(focus)?.takeIf { it.belongsToKboToday() }
        val (liveGames, others) = splitTodayLiveGames(games, stored)
        return LiveSnapshot(
            updatedAtMillis = System.currentTimeMillis(),
            lotteGame = lotte,
            otherGames = kboToMiniGames(today, others),
            todayLotteGames = kboToMiniGames(today, liveGames),
            myTeamCode = stored,
        )
    }

    private suspend fun emptyFocusSnapshot(): LiveSnapshot = LiveSnapshot(
        updatedAtMillis = System.currentTimeMillis(),
        myTeamCode = runCatching { store.myTeamCode() }.getOrDefault(LOTTE_TEAM_CODE),
    )

    private suspend fun safeEnrich(
        base: LotteGameInfo,
        seasonGames: List<KboOfficialGame>,
        kbo: KboOfficialGame? = null,
    ): LotteGameInfo = runCatching { enrichGameSummary(base, seasonGames, kbo) }
        .onFailure { Log.e(TAG, "enrichGameSummary ${base.gameId}", it) }
        .getOrDefault(base)

    private suspend fun fetchFreshSnapshot(): LiveSnapshot {
        val storedFocus = runCatching { store.myTeamCode() }.getOrDefault(LOTTE_TEAM_CODE)
        val today = kboToday()
        val fmt = DateTimeFormatter.ISO_LOCAL_DATE
        val todayStr = today.format(fmt)
        val prev = lastKnownSnapshot()
        val rangeWasCached = schedules.hasSeasonWindow(today)

        val (kboToday, kboYesterday, kboRange) = coroutineScope {
            val a = async { fetchKboGames(today) }
            val b = async { fetchKboGames(today.minusDays(1)) }
            val c = async { runCatching { kboSeasonWindow(today) }.getOrDefault(emptyList()) }
            Triple(a.await(), b.await(), c.await())
        }
        val preferredLiveId = store.preferredLiveGameId()
        val (kboFocus, kboPicked) = pickPostseasonOrTeamGame(kboToday, preferredLiveId, storedFocus)
        // 오늘 포스트시즌 경기가 없는 날도 포스트시즌 기간이면 가을야구 경기를 따라간다.
        val periodFocus = if (kboToday.none { it.isPostseason() }) {
            postseasonPeriodFocus(kboRange, todayStr, kboToday, storedFocus)
        } else {
            null
        }
        var focus = periodFocus ?: kboFocus
        val kboLotte = kboPicked
        // 옆 카드(다음·최근 경기)는 같은 모드일 때만 다시 쓴다. 포스트시즌 ↔ 정규시즌이 바뀌거나 정규시즌에서
        // 응원팀이 바뀌면 새로 만든다. 포스트시즌은 경기마다 홈팀이 달라 팀 비교로는 매번 놓치므로 모드만 본다.
        val psMode = kboToday.any { it.isPostseason() } || periodFocus != null
        val reuseSideCards = rangeWasCached &&
            prev?.nextLotteGame != null &&
            prev.recentLotteGames.isNotEmpty() &&
            prev.nextLotteGame.isPostseason == psMode &&
            (psMode || prev.nextLotteGame.focusTeamCode.equals(focus, ignoreCase = true))
        val lotteTodayNaver = if (kboLotte == null) {
            val naverTodayAll = runCatching {
                api.getGames(fromDate = todayStr, toDate = todayStr)
                    .result?.games.orEmpty().filter { it.categoryId == "kbo" }
            }.getOrDefault(emptyList())
            val picked = pickNaverPostseasonOrTeamGame(naverTodayAll, preferredLiveId, storedFocus)
            if (picked.second != null || periodFocus == null) focus = picked.first
            picked.second
        } else {
            null
        }

        val (todayLiveKbo, todayOtherKbo) = splitTodayLiveGames(kboToday, storedFocus)
        val otherGames = if (kboToday.isNotEmpty()) {
            kboToMiniGames(today, todayOtherKbo)
        } else {
            val naverToday = runCatching {
                api.getGames(fromDate = todayStr, toDate = todayStr)
                    .result?.games.orEmpty().filter { it.categoryId == "kbo" }
            }.getOrDefault(emptyList())
            val reasons = cancelReasonsFor(naverToday, today)
            val psDay = naverToday.any { it.isPostseason() }
            naverToday
                .filter { g ->
                    if (psDay) !g.isPostseason() else !g.involvesTeam(storedFocus)
                }
                .map { it.toMiniGame(kboCancelLabel = reasons[it.matchKey()]) }
        }
        val yesterdayGames = if (kboYesterday.isNotEmpty()) {
            kboToMiniGames(today.minusDays(1), kboYesterday)
        } else {
            val yesterdayStr = today.minusDays(1).format(fmt)
            val naverYesterday = runCatching {
                api.getGames(fromDate = yesterdayStr, toDate = yesterdayStr)
                    .result?.games.orEmpty().filter { it.categoryId == "kbo" }
            }.getOrDefault(emptyList())
            val reasons = cancelReasonsFor(naverYesterday, today.minusDays(1))
            naverYesterday.map { it.toMiniGame(kboCancelLabel = reasons[it.matchKey()]) }
        }

        val rutaConnected = tryConnectRuta()

        var lotteInfo = kboLotte?.toLotteBase(focus)
            ?: lotteTodayNaver?.toLotteBase(
                kboCancelLabel = cancelReasonsFor(
                    listOfNotNull(lotteTodayNaver),
                    today,
                )[lotteTodayNaver.matchKey()],
                focusTeamCode = focus,
            )
        if (lotteInfo != null && !lotteInfo.belongsToKboToday(todayStr)) {
            lotteInfo = null
        }
        val relayGameId = kboLotte?.naverGameId() ?: lotteTodayNaver?.gameId
        var relayData: TextRelayData? = null
        if (relayGameId != null && lotteInfo != null) {
            // KBO 스코어보드·박스스코어 우선 (LIVE/ENDED/BEFORE 모두)
            lotteInfo = enrichFromKboDetail(lotteInfo, kboLotte)
            val wantRelay = lotteInfo.status == GameStatus.LIVE ||
                lotteInfo.status == GameStatus.ENDED ||
                lotteInfo.status == GameStatus.BEFORE
            if (wantRelay) {
                val relayResult = runCatching {
                    fetchRelayForPoll(relayGameId, lotteInfo.status, lotteInfo.lineupAnnounced)
                }
                relayData = relayResult.getOrNull()
                if (relayData != null) {
                    lotteInfo = runCatching { mergeRelay(lotteInfo, relayData) }
                        .onFailure { Log.e(TAG, "mergeRelay ${lotteInfo.gameId}", it) }
                        .getOrDefault(lotteInfo)
                } else if (relayResult.isFailure &&
                    lotteInfo.lotteLineup.isEmpty() &&
                    lotteInfo.recentTexts.isEmpty()
                ) {
                    lotteInfo = lotteInfo.copy(detailError = "상세 기록을 불러오지 못했습니다.")
                }
            }
            lotteInfo = safeEnrich(lotteInfo, kboRange, kboLotte)
        }

        val todayIsPostseason = kboToday.any { it.isPostseason() } || lotteTodayNaver?.isPostseason() == true ||
            periodFocus != null
        // 포스트시즌은 팀과 무관하게 앞으로의 경기 전부를 보여 준다. 기본 창(14일)보다 멀리(30일)까지 본다.
        val postseasonUpcoming = if (todayIsPostseason) {
            val far = runCatching { schedules.range(today.plusDays(15), today.plusDays(30)) }.getOrDefault(emptyList())
            (kboRange + far).distinctBy { it.gameId }
                .filter {
                    it.isPostseason() && it.status() == GameStatus.BEFORE && it.isoDate() >= todayStr &&
                        it.homeId.isNotBlank() && it.awayId.isNotBlank() && it.naverGameId() != lotteInfo?.gameId
                }
                .sortedWith(compareBy({ it.isoDate() }, { it.startTime }))
                .map { it.toLotteBase(it.homeId.trim().uppercase()) }
        } else {
            emptyList()
        }
        val nextLotte = if (reuseSideCards) {
            prev?.nextLotteGame
        } else {
            val nextKbo = if (todayIsPostseason) {
                kboRange
                    .filter {
                        it.isPostseason() &&
                            it.status() == GameStatus.BEFORE &&
                            it.isoDate() >= todayStr &&
                            it.naverGameId() != lotteInfo?.gameId
                    }
                    .minWithOrNull(compareBy({ it.isoDate() }, { it.startTime }))
            } else {
                kboRange
                .filter {
                    it.involvesTeam(focus) &&
                        it.status() == GameStatus.BEFORE &&
                        it.isoDate() >= todayStr &&
                        it.naverGameId() != lotteInfo?.gameId
                }
                .minWithOrNull(compareBy({ it.isoDate() }, { it.startTime }))
            }
            nextKbo?.let { kbo ->
                val nextFocus = if (todayIsPostseason) {
                    kbo.homeId.trim().uppercase().ifBlank { focus }
                } else {
                    focus
                }
                val prevNext = prev?.nextLotteGame
                if (prevNext != null && prevNext.gameId == kbo.naverGameId() &&
                    (prevNext.lotteLineup.size >= 9 || prevNext.lineupAnnounced)
                ) {
                    enrichFromKboDetail(prevNext, kbo)
                } else {
                    var info = enrichFromKboDetail(kbo.toLotteBase(nextFocus), kbo)
                    runCatching {
                        fetchRelayForPoll(kbo.naverGameId(), info.status, info.lineupAnnounced)
                    }.getOrNull()?.let { relay ->
                        info = runCatching { mergeRelay(info, relay) }.getOrDefault(info)
                    }
                    safeEnrich(info, kboRange, kbo)
                }
            } ?: run {
                val nextDto = runCatching {
                    api.getGames(
                        fromDate = today.plusDays(1).format(fmt),
                        toDate = today.plusDays(14).format(fmt),
                    ).result?.games.orEmpty()
                        .filter { it.categoryId == "kbo" && it.involvesTeam(focus) && !it.cancel }
                        .minByOrNull { it.gameDateTime }
                }.getOrNull()
                nextDto?.let { dto ->
                    val kboNext = runCatching { LocalDate.parse(dto.gameDate) }.getOrNull()
                        ?.let { fetchKboGames(it) }
                        ?.firstOrNull { it.involvesTeam(focus) && it.naverGameId() == dto.gameId }
                    val base = kboNext?.toLotteBase(focus) ?: dto.toLotteBase(focusTeamCode = focus)
                    safeEnrich(base, kboRange, kboNext)
                }
            }
        }

        val focusGame = lotteInfo ?: nextLotte
        val rutaExtras = if (focusGame != null && rutaConnected) {
            cachedRutaExtras(focusGame.gameId, focusGame.isHome)
        } else {
            RutaGameExtras(connected = rutaConnected)
        }
        val naverWinProb = relayData?.let { buildWinProbFromRelay(it, lotteInfo?.isHome == true) }.orEmpty()
        val estimated = lotteInfo?.takeIf {
            it.status == GameStatus.LIVE || it.status == GameStatus.ENDED
        }?.let {
            listOf(WinProbPoint(seq = 0, label = "현재", homeProb = estimateLotteWinProb(it)))
        }.orEmpty()
        val freshWin = WinProb.sanitizeSeries(
            lotteInfo,
            WinProb.pickSeries(naverWinProb, rutaExtras.winProbSeries, estimated),
        )
        val prevWin = prev?.winProbSeries.orEmpty()
        val winProbSeries = when {
            freshWin.size >= 2 -> freshWin.takeLast(48)
            freshWin.isNotEmpty() && prevWin.isNotEmpty() &&
                prev?.lotteGame?.gameId == lotteInfo?.gameId -> {
                (prevWin + freshWin.mapIndexed { i, p -> p.copy(seq = prevWin.size + i) })
                    .distinctBy { "%.4f".format(it.homeProb) to it.label }
                    .takeLast(48)
            }
            freshWin.isNotEmpty() -> freshWin
            prev?.lotteGame?.gameId == lotteInfo?.gameId -> prevWin
            else -> emptyList()
        }

        val recentLotte = if (reuseSideCards) {
            prev?.recentLotteGames.orEmpty()
        } else {
            // 포스트시즌은 팀과 무관하게 최근 포스트시즌 경기들(각 경기 홈팀 기준).
            kboRange
                .filter {
                    (if (todayIsPostseason) it.isPostseason() else it.involvesTeam(focus)) &&
                        it.status() == GameStatus.ENDED && it.isoDate() <= todayStr
                }
                .sortedWith(compareByDescending<KboOfficialGame> { it.gameDate }.thenByDescending { it.startTime })
                .take(5)
                .map { kbo ->
                    val f = if (todayIsPostseason) kbo.homeId.trim().uppercase().ifBlank { focus } else focus
                    val base = enrichFromKboDetail(kbo.toLotteBase(f), kbo)
                    safeEnrich(base, kboRange, kbo)
                }
        }
        val lastLotte = recentLotte.firstOrNull()

        val todayLotteGames = if (kboToday.isNotEmpty()) {
            kboToMiniGames(today, todayLiveKbo)
                .sortedWith(compareBy({ it.doubleHeaderNo }, { it.startTime }))
        } else {
            runCatching {
                val naverToday = api.getGames(fromDate = todayStr, toDate = todayStr)
                    .result?.games.orEmpty().filter { it.categoryId == "kbo" }
                val psDay = naverToday.any { it.isPostseason() }
                naverToday
                    .filter { g ->
                        if (psDay) g.isPostseason() else g.involvesTeam(storedFocus)
                    }
                    .map { it.toMiniGame() }
                    .sortedWith(compareBy({ it.doubleHeaderNo }, { it.startTime }))
            }.getOrDefault(emptyList())
        }

        val now = System.currentTimeMillis()
        val keepHighlight = (prev?.highlightUntilMillis ?: 0L) > now

        val weatherStadium = lotteInfo?.stadium?.takeIf { it.isNotBlank() }
            ?: nextLotte?.stadium?.takeIf { it.isNotBlank() }
            ?: teamHomeStadiumName(focus)
        val weatherVenue = knownStadiumName(weatherStadium, teamHomeStadiumName(focus))
        var weather = prev?.weather?.takeIf { weatherVenue != null && it.stadium == weatherVenue }
        val weatherFresh = weather != null && now - weather.fetchedAtMillis in 0 until WEATHER_TTL_MS
        if (weatherVenue != null && !weatherFresh) {
            weather = runCatching { fetchStadiumWeather(weatherStadium, focus) }.getOrNull() ?: weather
        }
        lotteInfo = lotteInfo?.let { g ->
            g.copy(preview = g.preview?.copy(weather = weather) ?: g.preview)
                .normalizedIfCanceled()
                .fillSuspendFromRelay()
        }

        val standingsNow = runCatching { fetchStandings() }.getOrDefault(emptyList())
        val lotteSt = standingsNow.firstOrNull { it.teamId.equals(focus, true) }
        val seasonG = seasonLength(standingsNow)
        val rem = lotteSt?.let { remainingGames(it, seasonG) } ?: 0
        val rank = lotteSt?.ranking ?: lotteInfo?.lotteRank ?: nextLotte?.lotteRank ?: 0
        val starter = when {
            lotteInfo?.status == GameStatus.BEFORE -> lotteInfo.lotteStartingPitcher
            lotteInfo?.status == GameStatus.LIVE -> lotteInfo.currentPitcherName
            else -> nextLotte?.lotteStartingPitcher.orEmpty()
        }
        val countdownGame = when {
            lotteInfo?.isCanceledGame() == true -> null
            lotteInfo?.status == GameStatus.BEFORE -> lotteInfo
            lotteInfo?.status == GameStatus.LIVE -> null
            else -> nextLotte?.takeUnless { it.isCanceledGame() }
        }
        val countdown = countdownGame?.let { gameCountdownLabel(it.gameDate, it.startTime, now) }.orEmpty()

        val snapshot = LiveSnapshot(
            updatedAtMillis = now,
            lotteGame = lotteInfo,
            nextLotteGame = nextLotte,
            lastLotteGame = lastLotte,
            recentLotteGames = recentLotte,
            postseasonUpcoming = postseasonUpcoming,
            otherGames = otherGames,
            yesterdayGames = yesterdayGames,
            todayLotteGames = todayLotteGames,
            highlightText = when {
                rutaExtras.highlightText.isNotBlank() -> rutaExtras.highlightText
                keepHighlight -> prev?.highlightText.orEmpty()
                else -> ""
            },
            highlightUntilMillis = when {
                rutaExtras.highlightText.isNotBlank() -> now + 45_000L
                keepHighlight -> prev?.highlightUntilMillis ?: 0L
                else -> 0L
            },
            mediaHighlightText = rutaExtras.highlightText.ifBlank { prev?.mediaHighlightText.orEmpty() },
            mediaHighlightUrl = rutaExtras.highlightUrl.ifBlank { prev?.mediaHighlightUrl.orEmpty() },
            weather = weather,
            rutaConnected = rutaExtras.connected || rutaConnected,
            winProbSeries = winProbSeries,
            hotColdZone = run {
                val fresh = hotColdCellsFor(lotteInfo)
                val prevHot = prev?.hotColdZone.orEmpty()
                when {
                    fresh.isNotEmpty() -> fresh
                    prev?.lotteGame?.gameId == lotteInfo?.gameId && prevHot.isNotEmpty() -> prevHot
                    else -> fresh
                }
            },
            pitchLocations = lotteInfo?.pitchLocations.orEmpty(),
            lotteSeasonRank = rank,
            lotteRemainingGames = rem,
            widgetRaceLine = widgetRaceLine(rank, rem, starter, countdown),
            myTeamCode = storedFocus,
        )
        return snapshot
    }

    /**
     * 특정 경기 상세. 위젯·알림 스냅샷은 건드리지 않는다.
     * 롯데가 나오면 롯데 기준, 아니면 홈팀 기준으로 같은 화면 모델을 채운다.
     */
    suspend fun fetchGameDetail(gameId: String): LotteGameInfo? {
        if (gameId.isBlank()) return null
        val date = parseNaverGameIdDate(gameId) ?: kboToday()
        val dayGames = fetchKboGames(date)
        val kbo = dayGames.firstOrNull { it.naverGameId() == gameId || it.gameId == gameId }
        if (kbo != null) {
            val myTeam = store.myTeamCode()
            val focus = if (kbo.involvesTeam(myTeam) && !kbo.isPostseason()) {
                myTeam
            } else {
                kbo.homeId.trim().uppercase()
            }
            var info = kbo.toLotteBase(focus)
            info = enrichFromKboDetail(info, kbo)
            val wantRelay = info.status == GameStatus.LIVE ||
                info.status == GameStatus.ENDED ||
                info.status == GameStatus.BEFORE
            if (wantRelay) {
                val relayResult = runCatching {
                    fetchRelayForPoll(kbo.naverGameId(), info.status, info.lineupAnnounced)
                }
                val relay = relayResult.getOrNull()
                if (relay != null) {
                    info = mergeRelay(info, relay)
                } else if (
                    relayResult.isFailure &&
                    info.lotteLineup.isEmpty() &&
                    info.recentTexts.isEmpty()
                ) {
                    info = info.copy(detailError = "상세 기록을 불러오지 못했습니다.")
                }
            }
            val season = fetchKboGamesCached(date.minusDays(45), date.plusDays(1))
            return withStadiumWeather(enrichGameSummary(info, season, kbo)).fillSuspendFromRelay()
        }
        val dateStr = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val dto = runCatching {
            api.getGames(fromDate = dateStr, toDate = dateStr)
                .result?.games.orEmpty()
                .firstOrNull { it.gameId == gameId }
        }.getOrNull() ?: return null
        val myTeam = store.myTeamCode()
        val focus = if (dto.involvesTeam(myTeam)) {
            myTeam
        } else {
            dto.homeTeamCode.trim().uppercase().ifBlank { myTeam }
        }
        var info = dto.toLotteBase(focusTeamCode = focus)
        runCatching { fetchRelayForPoll(gameId, info.status, info.lineupAnnounced) }.getOrNull()?.let { relay ->
            info = mergeRelay(info, relay)
        }
        val season = fetchKboGamesCached(date.minusDays(45), date.plusDays(1))
        return withStadiumWeather(enrichGameSummary(info, season, null)).fillSuspendFromRelay()
    }

    private suspend fun withStadiumWeather(game: LotteGameInfo): LotteGameInfo {
        val stadium = game.stadium.ifBlank { game.preview?.stadium.orEmpty() }
        if (stadium.isBlank()) return game
        val w = runCatching { fetchStadiumWeather(stadium) }.getOrNull() ?: return game
        val preview = game.preview?.copy(weather = w) ?: GamePreview(
            gameDate = game.gameDate,
            startTime = game.startTime,
            stadium = stadium,
            weather = w,
        )
        return game.copy(preview = preview)
    }

    private suspend fun tryConnectRuta(): Boolean {
        if (!RutaApi.bearerOrNull().isNullOrBlank()) return true
        return runCatching {
            val deviceId = UUID.nameUUIDFromBytes(
                (android.provider.Settings.Secure.getString(
                    appContext.contentResolver,
                    android.provider.Settings.Secure.ANDROID_ID,
                ) ?: "sajik-score").toByteArray(),
            ).toString()
            RutaApi.tryEnsureGuestToken(rutaApi, deviceId) && !RutaApi.bearerOrNull().isNullOrBlank()
        }.getOrDefault(false)
    }

    private suspend fun cachedRutaExtras(gameId: String, isHome: Boolean): RutaGameExtras {
        val now = System.currentTimeMillis()
        if (gameId == lastRutaGameId && now - lastRutaAt < RUTA_TTL_MS) {
            return lastRutaExtras
        }
        val extras = fetchRutaExtras(gameId, isHome)
        lastRutaGameId = gameId
        lastRutaAt = now
        lastRutaExtras = extras
        return extras
    }

    /** 루타 우선 고급 데이터. 실패 시 빈 extras → 호출부가 네이버 fallback 사용 */
    private suspend fun fetchRutaExtras(gameId: String, isHome: Boolean): RutaGameExtras {
        val bearer = RutaApi.bearerOrNull() ?: return RutaGameExtras(connected = false)
        val winObj = runCatching { rutaApi.getWinRate(gameId = gameId, authorization = bearer) }.getOrNull()
        val gameObj = runCatching { rutaApi.getGame(gameId, bearer) }.getOrNull()
        val highlightObj = runCatching { rutaApi.getGameHighlight(gameId, bearer) }.getOrNull()
        val series = parseRutaWinRate(winObj, isHome).ifEmpty { parseRutaWinRate(gameObj, isHome) }
        val highlight = highlightObj?.let { extractRutaHighlight(it) }
        val ok = winObj != null || gameObj != null || highlightObj != null
        return RutaGameExtras(
            connected = ok || bearer.isNotBlank(),
            winProbSeries = series,
            highlightText = highlight?.text.orEmpty(),
            highlightUrl = highlight?.url.orEmpty(),
        )
    }


    /** KBO 스코어보드·박스스코어로 이닝·RHE·관중·엠블럼·주요장면 보강 */
    private suspend fun enrichFromKboDetail(base: LotteGameInfo, kbo: KboOfficialGame?): LotteGameInfo {
        if (kbo == null || kbo.gameId.isBlank()) return base
        val seasonId = kbo.seasonId.takeIf { it > 0 } ?: LocalDate.now().year
        val sb = runCatching {
            kboOfficialApi.getScoreBoardScroll(
                seasonId = seasonId,
                gameId = kbo.gameId,
                srId = kbo.srId,
            )
        }.getOrNull() ?: return base

        val board = runCatching {
            KboTableParser.parseInningBoard(sb.table2, sb.table3, sb.maxInning)
        }.getOrNull() ?: return base
        val isHome = base.isHome

        var result = base.copy(
            lotteInningScores = if (isHome) board.homeScores else board.awayScores,
            opponentInningScores = if (isHome) board.awayScores else board.homeScores,
            lotteHits = if (isHome) board.homeHits else board.awayHits,
            opponentHits = if (isHome) board.awayHits else board.homeHits,
            lotteErrors = if (isHome) board.homeErrors else board.awayErrors,
            opponentErrors = if (isHome) board.awayErrors else board.homeErrors,
            lotteBb = if (isHome) board.homeWalks else board.awayWalks,
            opponentBb = if (isHome) board.awayWalks else board.homeWalks,
            crowdCount = sb.crowd.ifBlank { base.crowdCount },
            gameDuration = sb.duration.ifBlank { base.gameDuration },
        )

        if (base.status == GameStatus.ENDED || base.status == GameStatus.LIVE) {
            val box = runCatching {
                kboOfficialApi.getBoxScoreScroll(
                    seasonId = seasonId,
                    gameId = kbo.gameId,
                    srId = kbo.srId,
                )
            }.getOrNull()
            if (box != null) {
                val keyPlays = KboTableParser.parseKeyPlays(box.tableEtc)
                if (keyPlays.isNotEmpty()) {
                    result = result.copy(keyPlays = keyPlays)
                }
            }
        }
        return result
    }

    /** 네이버 preview + KBO 순위/맞대결로 GamePreview·주요장면·MVP 채움 */
    private suspend fun enrichGameSummary(
        base: LotteGameInfo,
        seasonGames: List<KboOfficialGame>,
        kbo: KboOfficialGame? = null,
    ): LotteGameInfo {
        val previewDto = if (base.status != GameStatus.CANCELED) {
            runCatching { previews.get(base.gameId) }.getOrNull()
        } else {
            null
        }
        val standings = runCatching { fetchStandings() }.getOrDefault(emptyList())
        val preview = buildGamePreview(base, previewDto, standings, seasonGames, kbo)
        val filled = fillLineupFromPreview(base, previewDto)
        val withSeason = fillMissingSeasonStats(filled)
        val keyPlays = if (withSeason.keyPlays.isNotEmpty()) {
            withSeason.keyPlays
        } else {
            extractKeyPlays(withSeason.recentTexts)
        }
        val pitchCount = currentPitcherCount(withSeason)
        val (mvpName, mvpLine) = provisionalMvp(withSeason)
        return withSeason.copy(
            preview = preview,
            keyPlays = keyPlays,
            currentPitcherPitchCount = pitchCount,
            provisionalMvpName = mvpName,
            provisionalMvpLine = mvpLine,
        )
    }

    /** 시즌 타율/ERA가 비어 있으면 Keubo 리더보드로 보강 */
    private suspend fun fillMissingSeasonStats(game: LotteGameInfo): LotteGameInfo {
        val needBatter = (game.lotteLineup + game.opponentLineup + game.lotteBenchBatters + game.opponentBenchBatters)
            .any { it.seasonAvg == null }
        val needPitcher = (game.lottePitchers + game.opponentPitchers).any { it.seasonEra.isBlank() }
        if (!needBatter && !needPitcher) return game

        val batters = if (needBatter) runCatching { fetchLeaders(false) }.getOrDefault(emptyList()) else emptyList()
        val pitchers = if (needPitcher) runCatching { fetchLeaders(true) }.getOrDefault(emptyList()) else emptyList()

        fun fillSlot(s: LineupSlot): LineupSlot {
            if (s.seasonAvg != null) return s
            val hit = batters.firstOrNull {
                (s.playerCode.isNotBlank() && it.playerCode == s.playerCode) ||
                    (s.name.isNotBlank() && it.name == s.name)
            } ?: return s
            val avg = hit.avg.toDoubleOrNull()?.takeIf { it in 0.0..1.0 } ?: return s
            return s.copy(seasonAvg = avg)
        }
        fun fillPitcher(p: PitcherLine): PitcherLine {
            if (p.seasonEra.isNotBlank()) return p
            val hit = pitchers.firstOrNull {
                (p.playerCode.isNotBlank() && it.playerCode == p.playerCode) ||
                    (p.name.isNotBlank() && it.name == p.name)
            } ?: return p
            return p.copy(seasonEra = hit.era.ifBlank { p.seasonEra })
        }
        return game.copy(
            lotteLineup = game.lotteLineup.map(::fillSlot),
            opponentLineup = game.opponentLineup.map(::fillSlot),
            lotteBenchBatters = game.lotteBenchBatters.map(::fillSlot),
            opponentBenchBatters = game.opponentBenchBatters.map(::fillSlot),
            lottePitchers = game.lottePitchers.map(::fillPitcher),
            opponentPitchers = game.opponentPitchers.map(::fillPitcher),
        )
    }

    suspend fun fetchGamesForDate(date: LocalDate, fresh: Boolean = false): List<MiniGame> {
        val official = try {
            if (fresh) fetchKboGamesFresh(date) else fetchKboGames(date)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList()
        }
        if (official.isNotEmpty()) return kboToMiniGames(date, official)
        val day = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val naver = api.getGames(fromDate = day, toDate = day)
            .requireScheduleGames()
            .filter { it.categoryId == "kbo" && it.gameDate == day }
        val reasons = cancelReasonsFor(naver, date)
        return naver.map { it.toMiniGame(kboCancelLabel = reasons[it.matchKey()]) }
    }

    suspend fun fetchGamesForMonth(month: YearMonth): ScheduleCoverage =
        fetchScheduleRange(month.atDay(1), month.atEndOfMonth())

    suspend fun fetchGamesForSeason(year: Int): ScheduleCoverage =
        fetchScheduleRange(LocalDate.of(year, 3, 1), LocalDate.of(year, 11, 15))

    private suspend fun fetchScheduleRange(from: LocalDate, to: LocalDate): ScheduleCoverage {
        val days = mutableListOf<DaySchedule<MiniGame>>()
        var cursor = from
        while (cursor <= to) {
            val end = minOf(cursor.plusDays(9), to)
            val official = schedules.rangeWithCoverage(cursor, end).map { day ->
                DaySchedule(day.date, kboToMiniGames(day.date, day.games), day.verified)
            }
            days += reconcileSchedule(official) { first, last ->
                api.getGames(fromDate = first.toString(), toDate = last.toString())
                    .requireScheduleGames()
                    .filter { it.categoryId == "kbo" }
                    .map { game ->
                        check(game.gameId.isNotBlank()) { "보조 일정에 경기 식별자가 없어요" }
                        LocalDate.parse(game.gameDate) to game
                    }
                    .filter { (date, _) -> date in first..last }
                    .groupBy({ it.first }, { it.second })
                    .mapValues { (date, games) ->
                        val reasons = cancelReasonsFor(games, date)
                        games.map { it.toMiniGame(kboCancelLabel = reasons[it.matchKey()]) }
                    }
            }
            cursor = end.plusDays(1)
        }
        return ScheduleCoverage(days.flatMap { it.games }, days.filterNot { it.verified }.mapTo(linkedSetOf()) { it.date })
    }

    private suspend fun kboToMiniGames(date: LocalDate, games: List<KboOfficialGame>): List<MiniGame> =
        games.map { g ->
            if (g.status() != GameStatus.CANCELED) return@map g.toMiniGame()
            val reason = g.cancelReasonLabel().orEmpty()
            g.toMiniGame().copy(
                status = GameStatus.CANCELED,
                cancelReason = reason,
                statusText = cancelDisplayLabel(reason.ifBlank { null }),
            )
        }

    suspend fun fetchStandings(force: Boolean = false): List<TeamStanding> {
        val now = System.currentTimeMillis()
        if (!force) standingsCache?.let { (t, list) ->
            if (now - t < STANDINGS_TTL_MS) return list
        }
        val kbo = try { KboTableParser.parseStandings(kboOfficialApi.getTeamRank()) }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { emptyList() }
        if (!kbo.isNullOrEmpty()) {
            standingsCache = now to kbo
            return kbo
        }
        val season = LocalDate.now().let { if (it.monthValue < 3) it.year - 1 else it.year }
        return api.getStandings(season.toString()).requireStandingRows()
            .map {
                TeamStanding(
                    teamId = it.teamId,
                    teamName = it.teamName,
                    ranking = it.ranking,
                    wra = it.wra,
                    gameCount = it.gameCount,
                    win = it.winGameCount,
                    draw = it.drawnGameCount,
                    lose = it.loseGameCount,
                    gameBehind = it.gameBehind,
                    streak = it.continuousGameResult.orEmpty(),
                    lastFive = it.lastFiveGames.orEmpty(),
                )
            }
            .sortedBy { it.ranking }
    }

    suspend fun fetchStadiumWeather(stadium: String, fallbackTeamCode: String = LOTTE_TEAM_CODE) =
        weather.get(stadium, fallbackTeamCode)

    /**
     * KBO 공식 선수등록현황(날짜별 등록/말소).
     * 출처: m.koreabaseball.com GetRoster
     */
    suspend fun fetchDayEntryChanges(date: LocalDate, resolveCodes: Boolean = true, teamCode: String = LOTTE_TEAM_CODE) = rosters.fetchDayEntryChanges(date, resolveCodes, teamCode)
    suspend fun fetchTeamJerseyRoster(teamCode: String = LOTTE_TEAM_CODE, force: Boolean = false) = rosters.fetchTeamJerseyRoster(teamCode, force)
    suspend fun findLatestEntryDate(lookback: Int = 21, teamCode: String = LOTTE_TEAM_CODE) = rosters.findLatestEntryDate(lookback, teamCode)
    suspend fun fetchEntryChangeDates(month: YearMonth, teamCode: String = LOTTE_TEAM_CODE) = rosters.fetchEntryChangeDates(month, teamCode)
    suspend fun fetchAllRosterMoves(teamCode: String = LOTTE_TEAM_CODE) = rosters.fetchAllRosterMoves(teamCode)
    suspend fun fetchRecentRosterMoves(days: Int = 7, teamCode: String = LOTTE_TEAM_CODE) = rosters.fetchRecentRosterMoves(days, teamCode)
    suspend fun pollRosterMovesForAlert(teamCode: String = "") = rosters.pollRosterMovesForAlert(teamCode)

    /** 내 팀 시즌이 끝났으면 「등말소 변화 없음」 같은 시즌 중 안내를 보내지 않는다. */
    suspend fun isMyTeamSeasonOver(): Boolean {
        val today = kboToday()
        val range = runCatching { kboSeasonWindow(today) }.getOrDefault(emptyList())
        return teamSeasonOver(range, store.myTeamCode(), today.toString())
    }

    /**
     * 라인업 알림용 경량 조회 — 당일 KBO 일정 + (필요 시) 네이버 라인업 relay만 본다.
     */
    suspend fun refreshLineupAlert(requestedGameId: String? = null): LotteGameInfo? {
        val today = kboToday()
        val stored = store.myTeamCode()
        val games = try { fetchKboGamesFresh(today) } catch (e: CancellationException) { throw e }
            catch (_: Exception) { emptyList() }
        val (focus, kboPicked) = pickPostseasonOrTeamGame(games, requestedGameId ?: store.preferredLiveGameId(), stored)
        val kboLotte = games.firstOrNull { it.naverGameId() == requestedGameId || it.gameId == requestedGameId }
            ?: kboPicked
            ?: pickKboLotte(games.filter { it.toLotteBase(focus).status == GameStatus.BEFORE }, "", focus)
        var lotteInfo = kboLotte?.toLotteBase(
            if (kboLotte.isPostseason()) kboLotte.homeId.trim().uppercase().ifBlank { focus } else focus,
        ) ?: run {
            val candidates = api.getGames(today.toString(), today.toString()).result?.games.orEmpty()
                .filter { it.categoryId == "kbo" }
            val (naverFocus, naverPicked) = pickNaverPostseasonOrTeamGame(
                candidates,
                requestedGameId ?: store.preferredLiveGameId(),
                stored,
            )
            val naver = candidates.firstOrNull { it.gameId == requestedGameId }
                ?: naverPicked
                ?: pickNaverLotte(candidates.filter { it.toLotteBase(focusTeamCode = naverFocus).status == GameStatus.BEFORE }, "")
            ?: return null
            val nFocus = if (naver.isPostseason()) {
                naver.homeTeamCode.trim().uppercase().ifBlank { naverFocus }
            } else {
                naverFocus
            }
            naver.toLotteBase(focusTeamCode = nFocus)
        }
        if (lotteInfo.status == GameStatus.CANCELED || lotteInfo.status == GameStatus.ENDED) {
            return lotteInfo
        }
        val gameId = lotteInfo.gameId
        if (gameId.isNotBlank() &&
            (lotteInfo.lineupAnnounced || lotteInfo.lotteLineup.size < 9)
        ) {
            fetchLineupRelay(gameId)?.let { relay ->
                if (relayHasLineup(relay) || lotteInfo.lineupAnnounced) {
                    lotteInfo = mergeRelay(lotteInfo, relay)
                }
            }
        }
        return lotteInfo.copy(
            lineupAnnounced = lotteInfo.lineupAnnounced || lotteInfo.lotteLineup.size >= 9,
        )
    }

    suspend fun fetchLeaders(isPitcher: Boolean): List<LeaderPlayer> {
        val season = LocalDate.now().let { if (it.monthValue < 3) it.year - 1 else it.year }
        val type = if (isPitcher) "pitcher" else "batter"
        return keuboApi.getStats(type, season).stats.map { it.toLeader(isPitcher) }
    }

    suspend fun fetchTeamCard(slug: String = KeuboApi.LOTTE_SLUG): LotteTeamCard =
        runCatching { keuboApi.getTeamCard(slug).toDomain() }.getOrDefault(LotteTeamCard())

    suspend fun fetchMyTeamCard(): LotteTeamCard =
        fetchTeamCard(teamKeuboSlug(store.myTeamCode()))

    suspend fun fetchLotteTeamCard(): LotteTeamCard = fetchMyTeamCard()

    suspend fun fetchPlayerDetail(playerCode: String, fallback: LineupSlot? = null, gameIdHint: String? = null) =
        players.fetchPlayerDetail(playerCode, fallback, gameIdHint)

    private suspend fun fetchKboGamesFresh(date: LocalDate): List<KboOfficialGame> = schedules.day(date, fresh = true)
    private suspend fun fetchKboGames(date: LocalDate): List<KboOfficialGame> = schedules.day(date)
    private suspend fun fetchKboGamesCached(from: LocalDate, to: LocalDate): List<KboOfficialGame> = schedules.range(from, to)

    /** 네이버 폴백 경로에서 KBO 취소 사유 보강 (키: AWAY_HOME) */
    private suspend fun cancelReasonsFor(
        dtos: List<GameDto>,
        date: LocalDate,
    ): Map<String, String> {
        if (dtos.none { it.cancel }) return emptyMap()
        return fetchKboGames(date)
            .mapNotNull { g ->
                g.cancelReasonLabel()?.let { g.matchKey() to it }
            }
            .toMap()
    }

    private suspend fun fetchLineupRelay(gameId: String): TextRelayData? = relays.current(gameId)
    private fun relayHasLineup(relay: TextRelayData): Boolean = relays.hasLineup(relay)
    private suspend fun fetchLiveRelay(gameId: String, recoverFrom: Int? = null): TextRelayData? = relays.live(gameId, recoverFrom)
    private suspend fun fetchRelayForPoll(gameId: String, status: GameStatus, lineupAnnounced: Boolean): TextRelayData? =
        relays.poll(gameId, status, lineupAnnounced)
    internal data class ExpandedRelay(val game: LotteGameInfo, val complete: Boolean, val verifiedInnings: Set<Int>)

    internal suspend fun expandFullRelay(game: LotteGameInfo): ExpandedRelay? =
        game.gameId.takeIf { it.isNotBlank() }?.let { id ->
            relays.fullWithCoverage(id)?.let { coverage -> ExpandedRelay(mergeRelay(game, coverage.data), coverage.complete, coverage.verifiedInnings) }
        }

    companion object {
        private const val STANDINGS_TTL_MS = 5 * 60_000L
        private const val WEATHER_TTL_MS = 15 * 60_000L
        private const val SNAPSHOT_FRESH_MS = 4_000L
        private const val RUTA_TTL_MS = 25_000L
        private const val TAG = "GiantsRepo"

        @Volatile
        private var instance: GiantsRepository? = null

        fun get(context: Context): GiantsRepository =
            instance ?: synchronized(this) {
                instance ?: GiantsRepository(context.applicationContext).also { instance = it }
            }
    }
}
