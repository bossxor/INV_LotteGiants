package com.bossxor.lottegiants.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.bossxor.lottegiants.domain.AlertPreset
import com.bossxor.lottegiants.domain.FavoritePlayer
import com.bossxor.lottegiants.domain.LOTTE_TEAM_CODE
import com.bossxor.lottegiants.domain.LiveDisplayMode
import com.bossxor.lottegiants.domain.LIVE_LEAD_MINUTES_DEFAULT
import com.bossxor.lottegiants.domain.LiveSnapshot
import com.bossxor.lottegiants.domain.ThemeMode
import com.bossxor.lottegiants.domain.clampLiveLeadMinutes
import com.bossxor.lottegiants.domain.normalizeTeamCode
import com.bossxor.lottegiants.domain.typesForPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private val Context.dataStore by preferencesDataStore(name = "giants_store")

/** 앱/서비스/위젯이 공유하는 최신 경기 스냅샷과 알림 설정 저장소 */
class SnapshotStore(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    /** DataStore가 비어 예외를 내도 전체 조회가 죽지 않게 한다 (2.0.5 / 2.0.17). */
    private suspend fun <T> safeFirst(flow: Flow<T>, default: T): T =
        runCatching { flow.first() }.getOrDefault(default)

    val snapshotFlow: Flow<LiveSnapshot?> = context.dataStore.data.map { prefs ->
        prefs[KEY_SNAPSHOT]?.let { runCatching { json.decodeFromString<LiveSnapshot>(it) }.getOrNull() }
    }

    suspend fun loadSnapshot(): LiveSnapshot? =
        runCatching { snapshotFlow.first() }.getOrNull()

    suspend fun saveSnapshot(snapshot: LiveSnapshot) {
        context.dataStore.edit { prefs ->
            prefs[KEY_SNAPSHOT] = json.encodeToString(LiveSnapshot.serializer(), snapshot)
        }
    }

    /** 선택 검증과 저장을 같은 DataStore 트랜잭션에서 수행한다. */
    internal suspend fun saveSelectedSnapshot(snapshot: LiveSnapshot, expected: SnapshotIdentity) {
        context.dataStore.edit { prefs ->
            val team = normalizeTeamCode(prefs[KEY_MY_TEAM].orEmpty().ifBlank { LOTTE_TEAM_CODE })
            if (team != expected.team || prefs[KEY_PREFERRED_LIVE].orEmpty() != expected.preferredGame ||
                com.bossxor.lottegiants.domain.kboToday().toString() != expected.day) {
                throw kotlinx.coroutines.CancellationException("조회 대상 변경")
            }
            prefs[KEY_SNAPSHOT] = json.encodeToString(LiveSnapshot.serializer(), snapshot)
        }
    }

    internal suspend fun alertPolicy(): AlertPolicySnapshot {
        val prefs = context.dataStore.data.first()
        val favorites = favoritePlayersFromPrefs(prefs)
        return AlertPolicySnapshot(enabled = NotificationType.entries.filterTo(mutableSetOf()) {
            prefs[booleanPreferencesKey("notif_${it.name}")] ?: true
        }, liveOnly = prefs[KEY_ALERTS_LIVE_ONLY] ?: false, vibrate = prefs[KEY_ALERT_VIBRATE] ?: true,
            quietEnabled = prefs[KEY_QUIET_ENABLED] ?: false, quietStart = prefs[KEY_QUIET_START] ?: 23,
            quietEnd = prefs[KEY_QUIET_END] ?: 8, chanceAtBatChange = prefs[KEY_CHANCE_AT_BAT_CHANGE] ?: true,
            favorites = favorites, masterEnabled = prefs[KEY_ALERTS_MASTER] ?: true)
    }

    fun notificationEnabledFlow(type: NotificationType): Flow<Boolean> =
        context.dataStore.data.map { it[booleanPreferencesKey("notif_${type.name}")] ?: true }

    suspend fun isNotificationEnabled(type: NotificationType): Boolean =
        safeFirst(notificationEnabledFlow(type), true)

    suspend fun setNotificationEnabled(type: NotificationType, enabled: Boolean) {
        context.dataStore.edit { it[booleanPreferencesKey("notif_${type.name}")] = enabled }
    }

    suspend fun applyAlertPreset(preset: AlertPreset) {
        val enabled = typesForPreset(preset)
        context.dataStore.edit { prefs ->
            NotificationType.entries.forEach { type ->
                prefs[booleanPreferencesKey("notif_${type.name}")] = type in enabled
            }
        }
    }

    val themeModeFlow: Flow<String> = context.dataStore.data.map {
        it[KEY_THEME] ?: ThemeMode.SYSTEM.name
    }

    suspend fun setThemeMode(mode: String) {
        context.dataStore.edit { it[KEY_THEME] = mode }
    }

    val liveScoreEnabledFlow: Flow<Boolean> = context.dataStore.data.map {
        it[KEY_LIVE_ENABLED] ?: true
    }

    suspend fun isLiveScoreEnabled(): Boolean = safeFirst(liveScoreEnabledFlow, true)

    suspend fun setLiveScoreEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_LIVE_ENABLED] = enabled }
    }

    /** 설정 '다시 표시'로 lead 창 밖에서도 알림을 고정할 때 */
    suspend fun isLiveNotificationPinned(): Boolean =
        safeFirst(context.dataStore.data.map { it[KEY_LIVE_PINNED] ?: false }, false)

    suspend fun setLiveNotificationPinned(pinned: Boolean) {
        context.dataStore.edit { it[KEY_LIVE_PINNED] = pinned }
    }

    val liveDisplayModeFlow: Flow<LiveDisplayMode> = context.dataStore.data.map { prefs ->
        runCatching {
            LiveDisplayMode.valueOf(prefs[KEY_LIVE_MODE] ?: LiveDisplayMode.FULL.name)
        }.getOrDefault(LiveDisplayMode.FULL)
    }

    suspend fun liveDisplayMode(): LiveDisplayMode =
        safeFirst(liveDisplayModeFlow, LiveDisplayMode.FULL)

    suspend fun setLiveDisplayMode(mode: LiveDisplayMode) {
        context.dataStore.edit { it[KEY_LIVE_MODE] = mode.name }
    }

    val liveLeadMinutesFlow: Flow<Int> = context.dataStore.data.map { prefs ->
        clampLiveLeadMinutes(prefs[KEY_LIVE_LEAD_MINUTES] ?: LIVE_LEAD_MINUTES_DEFAULT)
    }

    suspend fun liveLeadMinutes(): Int =
        safeFirst(liveLeadMinutesFlow, LIVE_LEAD_MINUTES_DEFAULT)

    suspend fun setLiveLeadMinutes(minutes: Int) {
        context.dataStore.edit { it[KEY_LIVE_LEAD_MINUTES] = clampLiveLeadMinutes(minutes) }
    }

    /** v1.3.40: ProgressStyle 라이브 바 → 점수판 카드로 한 번만 전환 */
    suspend fun migrateToScorecardModeIfNeeded() {
        context.dataStore.edit { prefs ->
            if (prefs[KEY_SCORECARD_MIGRATED] == true) return@edit
            prefs[KEY_LIVE_MODE] = LiveDisplayMode.FULL.name
            prefs[KEY_SCORECARD_MIGRATED] = true
        }
    }

    val onboardingDoneFlow: Flow<Boolean> = context.dataStore.data.map {
        it[KEY_ONBOARDING] ?: false
    }

    suspend fun isOnboardingDone(): Boolean = safeFirst(onboardingDoneFlow, false)

    suspend fun setOnboardingDone(done: Boolean = true) {
        context.dataStore.edit { it[KEY_ONBOARDING] = done }
    }

    suspend fun setHighlight(text: String, durationMs: Long = 45_000L) {
        val prev = loadSnapshot() ?: LiveSnapshot()
        saveSnapshot(
            prev.copy(
                highlightText = text,
                highlightUntilMillis = System.currentTimeMillis() + durationMs,
            ),
        )
    }

    suspend fun setWeatherForSelection(weather: com.bossxor.lottegiants.domain.StadiumWeather,
        teamCode: String, gameId: String?) {
        context.dataStore.edit { prefs ->
            val team = normalizeTeamCode(prefs[KEY_MY_TEAM].orEmpty().ifBlank { LOTTE_TEAM_CODE })
            if (team != normalizeTeamCode(teamCode)) return@edit
            val raw = prefs[KEY_SNAPSHOT] ?: return@edit
            val previous = runCatching { json.decodeFromString<LiveSnapshot>(raw) }.getOrNull() ?: return@edit
            if (previous.myTeamCode != team || (previous.lotteGame?.gameId ?: previous.nextLotteGame?.gameId) != gameId) return@edit
            prefs[KEY_SNAPSHOT] = json.encodeToString(LiveSnapshot.serializer(), previous.copy(weather = weather))
        }
    }

    val favoritePlayersFlow: Flow<List<FavoritePlayer>> =
        context.dataStore.data.map { prefs ->
            val raw = prefs[KEY_FAVORITE_PLAYERS]
            if (!raw.isNullOrBlank()) {
                runCatching {
                    json.decodeFromString(ListSerializer(FavoritePlayer.serializer()), raw)
                }.getOrNull()?.filter { it.code.isNotBlank() }.orEmpty()
            } else {
                prefs[KEY_FAVORITES]?.split(',')
                    ?.filter { it.isNotBlank() }
                    ?.map { FavoritePlayer(code = it) }
                    .orEmpty()
            }
        }

    val favoriteCodesFlow: Flow<Set<String>> = favoritePlayersFlow.map { list ->
        list.map { it.code }.toSet()
    }

    suspend fun favoriteCodes(): Set<String> = safeFirst(favoriteCodesFlow, emptySet())

    suspend fun favoritePlayers(): List<FavoritePlayer> =
        safeFirst(favoritePlayersFlow, emptyList())

    suspend fun toggleFavorite(code: String, name: String = "", team: String = ""): Boolean {
        if (code.isBlank()) return false
        var nowFav = false
        context.dataStore.edit { prefs ->
            val cur = favoritePlayersFromPrefs(prefs).toMutableList()
            val idx = cur.indexOfFirst { it.code == code }
            if (idx >= 0) {
                cur.removeAt(idx)
            } else {
                cur.add(FavoritePlayer(code = code, name = name, team = team))
                nowFav = true
            }
            prefs[KEY_FAVORITE_PLAYERS] =
                json.encodeToString(ListSerializer(FavoritePlayer.serializer()), cur)
            prefs[KEY_FAVORITES] = cur.joinToString(",") { it.code }
        }
        return nowFav
    }

    suspend fun removeFavorite(code: String) {
        if (code.isBlank()) return
        context.dataStore.edit { prefs ->
            val cur = favoritePlayersFromPrefs(prefs).filterNot { it.code == code }
            prefs[KEY_FAVORITE_PLAYERS] =
                json.encodeToString(ListSerializer(FavoritePlayer.serializer()), cur)
            prefs[KEY_FAVORITES] = cur.joinToString(",") { it.code }
        }
    }

    private fun favoritePlayersFromPrefs(
        prefs: androidx.datastore.preferences.core.Preferences,
    ): List<FavoritePlayer> {
        val raw = prefs[KEY_FAVORITE_PLAYERS]
        if (!raw.isNullOrBlank()) {
            return runCatching {
                json.decodeFromString(ListSerializer(FavoritePlayer.serializer()), raw)
            }.getOrNull()?.filter { it.code.isNotBlank() }.orEmpty()
        }
        return prefs[KEY_FAVORITES]?.split(',')
            ?.filter { it.isNotBlank() }
            ?.map { FavoritePlayer(code = it) }
            .orEmpty()
    }

    val bannerDismissedDayFlow: Flow<String> = context.dataStore.data.map {
        it[KEY_BANNER_DAY].orEmpty()
    }

    suspend fun bannerDismissedDay(): String = safeFirst(bannerDismissedDayFlow, "")

    suspend fun setBannerDismissedDay(day: String) {
        context.dataStore.edit { it[KEY_BANNER_DAY] = day }
    }

    /** 이미 알림을 보낸 등말소 키 (중복 알림 방지) */
    suspend fun notifiedRosterKeys(): Set<String> =
        safeFirst(context.dataStore.data.map { it[KEY_NOTIFIED_ROSTER].orEmpty() }, emptySet())

    suspend fun setNotifiedRosterKeys(keys: Set<String>) {
        context.dataStore.edit { it[KEY_NOTIFIED_ROSTER] = keys }
    }

    /** 당일 「등말소 변화 없음」알림을 이미 보냈는지 (yyyy-MM-dd) */
    suspend fun notifiedRosterNoneDay(): String =
        safeFirst(context.dataStore.data.map { it[KEY_NOTIFIED_ROSTER_NONE].orEmpty() }, "")

    suspend fun setNotifiedRosterNoneDay(day: String) {
        context.dataStore.edit { it[KEY_NOTIFIED_ROSTER_NONE] = day }
    }

    suspend fun jerseyRoster(teamCode: String, season: Int): List<com.bossxor.lottegiants.domain.EntryPlayer> {
        val key = jerseyKey(teamCode, season)
        val raw = safeFirst(context.dataStore.data.map { it[key].orEmpty() }, "")
        if (raw.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString(
                ListSerializer(com.bossxor.lottegiants.domain.EntryPlayer.serializer()),
                raw,
            )
        }.getOrDefault(emptyList())
    }

    suspend fun setJerseyRoster(
        teamCode: String,
        season: Int,
        players: List<com.bossxor.lottegiants.domain.EntryPlayer>,
    ) {
        val key = jerseyKey(teamCode, season)
        context.dataStore.edit { prefs ->
            if (players.isEmpty()) {
                prefs.remove(key)
            } else {
                prefs[key] = json.encodeToString(
                    ListSerializer(com.bossxor.lottegiants.domain.EntryPlayer.serializer()),
                    players,
                )
            }
        }
    }

    private fun jerseyKey(teamCode: String, season: Int) =
        stringPreferencesKey("jersey_roster_all_${teamCode.uppercase()}_$season")

    suspend fun lastLiveNotifyKey(): String =
        safeFirst(context.dataStore.data.map { it[KEY_LIVE_NOTIFY] ?: "" }, "")

    suspend fun setLastLiveNotifyKey(key: String) {
        context.dataStore.edit { it[KEY_LIVE_NOTIFY] = key }
    }

    /**
     * 라인업 알림 진행 단계. `"$gameId:flag"`(발표만 확인) → `"$gameId:full"`(타순까지 확인).
     * 스케줄러 워커는 매 실행마다 새 detector를 만들기 때문에 메모리 대신 여기 남겨야 한다.
     */
    suspend fun notifiedLineupFingerprint(): String =
        safeFirst(context.dataStore.data.map { it[KEY_LINEUP_FINGERPRINT].orEmpty() }, "")

    suspend fun setNotifiedLineupFingerprint(value: String) {
        context.dataStore.edit { it[KEY_LINEUP_FINGERPRINT] = value }
    }

    suspend fun notifiedLineupState(): String =
        safeFirst(context.dataStore.data.map { it[KEY_NOTIFIED_LINEUP].orEmpty() }, "")

    suspend fun setNotifiedLineupState(state: String) {
        context.dataStore.edit { it[KEY_NOTIFIED_LINEUP] = state }
    }

    /** 이미 취소 알림을 보낸 경기 ID (중복 알림 방지) */
    suspend fun notifiedCancelGameId(): String =
        safeFirst(context.dataStore.data.map { it[KEY_NOTIFIED_CANCEL].orEmpty() }, "")

    suspend fun setNotifiedCancelGameId(gameId: String) {
        context.dataStore.edit { it[KEY_NOTIFIED_CANCEL] = gameId }
    }

    /** 이미 종료 알림을 보낸 경기 ID (워커 재시작·콜드 스타트 중복 방지) */
    suspend fun notifiedEndGameId(): String =
        safeFirst(context.dataStore.data.map { it[KEY_NOTIFIED_END].orEmpty() }, "")

    suspend fun setNotifiedEndGameId(gameId: String) {
        context.dataStore.edit { it[KEY_NOTIFIED_END] = gameId }
    }

    /** 8회말 알림 중복 방지 키 (`$gameId-8b`) */
    suspend fun notifiedEighthKey(): String =
        safeFirst(context.dataStore.data.map { it[KEY_NOTIFIED_EIGHTH].orEmpty() }, "")

    suspend fun setNotifiedEighthKey(key: String) {
        context.dataStore.edit { it[KEY_NOTIFIED_EIGHTH] = key }
    }

    /** 연장 알림 중복 방지 (gameId) */
    suspend fun notifiedExtraKey(): String =
        safeFirst(context.dataStore.data.map { it[KEY_NOTIFIED_EXTRA].orEmpty() }, "")

    suspend fun setNotifiedExtraKey(key: String) {
        context.dataStore.edit { it[KEY_NOTIFIED_EXTRA] = key }
    }

    /**
     * 사용자가 종료·취소 스코어 알림을 스와이프로 지운 경기.
     * 같은 경기는 다시 올리지 않는다(다시 표시·새 LIVE만 예외).
     */
    suspend fun dismissedFinishedLiveGameId(): String =
        safeFirst(context.dataStore.data.map { it[KEY_DISMISSED_FINISHED_LIVE].orEmpty() }, "")

    suspend fun setDismissedFinishedLiveGameId(gameId: String) {
        context.dataStore.edit { it[KEY_DISMISSED_FINISHED_LIVE] = gameId }
    }

    suspend fun clearDismissedFinishedLiveGameId() {
        context.dataStore.edit { it.remove(KEY_DISMISSED_FINISHED_LIVE) }
    }

    /** 권한 대기 중인 업데이트 APK (절대 경로). 빈 문자열이면 없음. */
    suspend fun pendingUpdateApkPath(): String =
        safeFirst(context.dataStore.data.map { it[KEY_PENDING_UPDATE_APK].orEmpty() }, "")

    suspend fun pendingUpdateVersionCode(): Int =
        safeFirst(
            context.dataStore.data.map { it[KEY_PENDING_UPDATE_CODE]?.toIntOrNull() ?: 0 },
            0,
        )

    suspend fun setPendingUpdate(apkPath: String, versionCode: Int) {
        context.dataStore.edit {
            it[KEY_PENDING_UPDATE_APK] = apkPath
            it[KEY_PENDING_UPDATE_CODE] = versionCode.toString()
        }
    }

    suspend fun clearPendingUpdate() {
        context.dataStore.edit {
            it.remove(KEY_PENDING_UPDATE_APK)
            it.remove(KEY_PENDING_UPDATE_CODE)
        }
    }

    suspend fun preferredLiveGameId(): String =
        runCatching { context.dataStore.data.first()[KEY_PREFERRED_LIVE].orEmpty() }.getOrDefault("")

    suspend fun setPreferredLiveGameId(gameId: String) {
        context.dataStore.edit { prefs ->
            if (gameId.isBlank()) prefs.remove(KEY_PREFERRED_LIVE)
            else prefs[KEY_PREFERRED_LIVE] = gameId
        }
    }

    val alertsMasterEnabledFlow: Flow<Boolean> = context.dataStore.data.map {
        it[KEY_ALERTS_MASTER] ?: true
    }

    suspend fun isAlertsMasterEnabled(): Boolean = safeFirst(alertsMasterEnabledFlow, true)

    suspend fun setAlertsMasterEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_ALERTS_MASTER] = enabled }
    }

    val alertsLiveOnlyFlow: Flow<Boolean> = context.dataStore.data.map {
        it[KEY_ALERTS_LIVE_ONLY] ?: false
    }

    suspend fun alertsLiveOnly(): Boolean = safeFirst(alertsLiveOnlyFlow, false)

    suspend fun setAlertsLiveOnly(enabled: Boolean) {
        context.dataStore.edit { it[KEY_ALERTS_LIVE_ONLY] = enabled }
    }

    val alertVibrateFlow: Flow<Boolean> = context.dataStore.data.map {
        it[KEY_ALERT_VIBRATE] ?: true
    }

    suspend fun alertVibrate(): Boolean = safeFirst(alertVibrateFlow, true)

    suspend fun setAlertVibrate(enabled: Boolean) {
        context.dataStore.edit { it[KEY_ALERT_VIBRATE] = enabled }
    }

    val quietHoursEnabledFlow: Flow<Boolean> = context.dataStore.data.map {
        it[KEY_QUIET_ENABLED] ?: false
    }

    suspend fun quietHoursEnabled(): Boolean = safeFirst(quietHoursEnabledFlow, false)

    suspend fun setQuietHoursEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_QUIET_ENABLED] = enabled }
    }

    val quietStartHourFlow: Flow<Int> = context.dataStore.data.map {
        it[KEY_QUIET_START] ?: 23
    }

    val quietEndHourFlow: Flow<Int> = context.dataStore.data.map {
        it[KEY_QUIET_END] ?: 8
    }

    suspend fun quietStartHour(): Int = safeFirst(quietStartHourFlow, 23)

    suspend fun quietEndHour(): Int = safeFirst(quietEndHourFlow, 8)

    suspend fun setQuietHours(startHour: Int, endHour: Int) {
        context.dataStore.edit {
            it[KEY_QUIET_START] = startHour.coerceIn(0, 23)
            it[KEY_QUIET_END] = endHour.coerceIn(0, 23)
        }
    }

    val widgetOpacityFlow: Flow<Int> = context.dataStore.data.map {
        (it[KEY_WIDGET_OPACITY] ?: 100).coerceIn(20, 100)
    }

    suspend fun widgetOpacity(): Int = safeFirst(widgetOpacityFlow, 100)

    suspend fun setWidgetOpacity(pct: Int) {
        context.dataStore.edit { it[KEY_WIDGET_OPACITY] = pct.coerceIn(20, 100) }
    }

    val widgetShowOppLogoFlow: Flow<Boolean> = context.dataStore.data.map {
        it[KEY_WIDGET_OPP_LOGO] ?: true
    }

    suspend fun widgetShowOppLogo(): Boolean = safeFirst(widgetShowOppLogoFlow, true)

    suspend fun setWidgetShowOppLogo(show: Boolean) {
        context.dataStore.edit { it[KEY_WIDGET_OPP_LOGO] = show }
    }

    suspend fun lastRaceFingerprint(): String =
        safeFirst(context.dataStore.data.map { it[KEY_LAST_RACE].orEmpty() }, "")

    suspend fun setLastRaceFingerprint(value: String) {
        context.dataStore.edit { it[KEY_LAST_RACE] = value }
    }

    suspend fun notifiedGameStartId(): String =
        safeFirst(context.dataStore.data.map { it[KEY_NOTIFIED_GAME_START].orEmpty() }, "")

    suspend fun setNotifiedGameStartId(gameId: String) {
        context.dataStore.edit { it[KEY_NOTIFIED_GAME_START] = gameId }
    }

    /** compact: gameId|seq|ls|os|bases|pitcher|favBatter|status */
    suspend fun liveEventCursor(): String =
        safeFirst(context.dataStore.data.map { it[KEY_LIVE_EVENT_CURSOR].orEmpty() }, "")

    suspend fun setLiveEventCursor(raw: String) {
        context.dataStore.edit { it[KEY_LIVE_EVENT_CURSOR] = raw }
    }

    val chanceAtBatChangeFlow: Flow<Boolean> = context.dataStore.data.map {
        it[KEY_CHANCE_AT_BAT_CHANGE] ?: true
    }

    suspend fun chanceAtBatChange(): Boolean = safeFirst(chanceAtBatChangeFlow, true)

    suspend fun setChanceAtBatChange(enabled: Boolean) {
        context.dataStore.edit { it[KEY_CHANCE_AT_BAT_CHANGE] = enabled }
    }

    val alertHistoryFlow: Flow<List<AlertHistoryItem>> = context.dataStore.data.map { prefs ->
        val raw = prefs[KEY_ALERT_HISTORY].orEmpty()
        if (raw.isBlank()) emptyList()
        else runCatching {
            json.decodeFromString(ListSerializer(AlertHistoryItem.serializer()), raw)
        }.getOrDefault(emptyList())
    }

    suspend fun alertHistory(): List<AlertHistoryItem> =
        safeFirst(alertHistoryFlow, emptyList())

    suspend fun appendAlertHistory(item: AlertHistoryItem) {
        context.dataStore.edit { prefs ->
            val cur = prefs[KEY_ALERT_HISTORY].orEmpty().let { raw ->
                if (raw.isBlank()) emptyList()
                else runCatching {
                    json.decodeFromString(ListSerializer(AlertHistoryItem.serializer()), raw)
                }.getOrDefault(emptyList())
            }
            val index = if (item.eventKey.isBlank()) -1 else cur.indexOfFirst { it.eventKey == item.eventKey }
            val next = if (index >= 0) cur.mapIndexed { i, old ->
                if (i == index) item.copy(millis = old.millis) else old
            } else (listOf(item) + cur).take(30)
            prefs[KEY_ALERT_HISTORY] =
                json.encodeToString(ListSerializer(AlertHistoryItem.serializer()), next)
        }
    }

    suspend fun removeAlertHistory(eventKey: String) {
        context.dataStore.edit { prefs ->
            val cur = runCatching {
                json.decodeFromString(ListSerializer(AlertHistoryItem.serializer()), prefs[KEY_ALERT_HISTORY].orEmpty())
            }.getOrDefault(emptyList())
            prefs[KEY_ALERT_HISTORY] = json.encodeToString(ListSerializer(AlertHistoryItem.serializer()),
                cur.filterNot { it.eventKey == eventKey })
        }
    }

    suspend fun morningBriefDay(): String =
        safeFirst(context.dataStore.data.map { it[KEY_MORNING_BRIEF_DAY].orEmpty() }, "")

    suspend fun setMorningBriefDay(day: String) {
        context.dataStore.edit { it[KEY_MORNING_BRIEF_DAY] = day }
    }

    suspend fun widgetEndedHoldGameId(): String =
        safeFirst(context.dataStore.data.map { it[KEY_WIDGET_ENDED_HOLD_ID].orEmpty() }, "")

    suspend fun widgetEndedHoldAt(): Long =
        safeFirst(
            context.dataStore.data.map {
                it[KEY_WIDGET_ENDED_HOLD_AT]?.toLongOrNull() ?: 0L
            },
            0L,
        )

    suspend fun setWidgetEndedHold(gameId: String, atMillis: Long = System.currentTimeMillis()) {
        context.dataStore.edit {
            it[KEY_WIDGET_ENDED_HOLD_ID] = gameId
            it[KEY_WIDGET_ENDED_HOLD_AT] = atMillis.toString()
        }
    }

    val myTeamCodeFlow: Flow<String> = context.dataStore.data.map {
        normalizeTeamCode(it[KEY_MY_TEAM].orEmpty().ifBlank { LOTTE_TEAM_CODE })
    }

    suspend fun myTeamCode(): String =
        safeFirst(myTeamCodeFlow, LOTTE_TEAM_CODE)

    suspend fun setMyTeamCode(code: String) {
        context.dataStore.edit { it[KEY_MY_TEAM] = normalizeTeamCode(code) }
    }

    /** 팀을 바꿀 때 이전 팀 스냅샷·중복알림 키를 지운다. */
    suspend fun clearTeamTransientKeys() {
        context.dataStore.edit { prefs ->
            TEAM_SWITCH_CLEAR_KEYS.forEach { key ->
                prefs.asMap().keys.firstOrNull { it.name == key }?.let { prefs.remove(it) }
            }
        }
    }

    suspend fun exportUserSettings(): UserSettingsBackup {
        val notifs = NotificationType.entries.associate { it.name to isNotificationEnabled(it) }
        return UserSettingsBackup(
            favorites = favoritePlayers(),
            notifications = notifs,
            liveEnabled = isLiveScoreEnabled(),
            liveMode = liveDisplayMode().name,
            liveLeadMinutes = liveLeadMinutes(),
            theme = safeFirst(themeModeFlow, ThemeMode.SYSTEM.name),
            widgetOpacity = widgetOpacity(),
            widgetShowOppLogo = widgetShowOppLogo(),
            alertsLiveOnly = alertsLiveOnly(),
            alertsMasterEnabled = isAlertsMasterEnabled(),
            alertVibrate = alertVibrate(),
            quietEnabled = quietHoursEnabled(),
            quietStartHour = quietStartHour(),
            quietEndHour = quietEndHour(),
            myTeam = myTeamCode(),
            chanceAtBatChange = chanceAtBatChange(),
        )
    }

    suspend fun importUserSettings(backup: UserSettingsBackup) {
        UserSettingsBackupCodec.validate(backup)
        context.dataStore.edit { prefs ->
            val favs = backup.favorites
            prefs[KEY_FAVORITE_PLAYERS] =
                json.encodeToString(ListSerializer(FavoritePlayer.serializer()), favs)
            prefs[KEY_FAVORITES] = favs.joinToString(",") { it.code }
            backup.notifications.forEach { (name, on) ->
                if (NotificationType.entries.any { it.name == name }) {
                    prefs[booleanPreferencesKey("notif_$name")] = on
                }
            }
            prefs[KEY_LIVE_ENABLED] = backup.liveEnabled
            if (backup.liveMode.isNotBlank()) prefs[KEY_LIVE_MODE] = backup.liveMode
            prefs[KEY_LIVE_LEAD_MINUTES] = clampLiveLeadMinutes(backup.liveLeadMinutes)
            if (backup.theme.isNotBlank()) prefs[KEY_THEME] = backup.theme
            prefs[KEY_WIDGET_OPACITY] = backup.widgetOpacity.coerceIn(20, 100)
            prefs[KEY_WIDGET_OPP_LOGO] = backup.widgetShowOppLogo
            prefs[KEY_ALERTS_LIVE_ONLY] = backup.alertsLiveOnly
            prefs[KEY_ALERTS_MASTER] = backup.alertsMasterEnabled
            prefs[KEY_ALERT_VIBRATE] = backup.alertVibrate
            prefs[KEY_QUIET_ENABLED] = backup.quietEnabled
            prefs[KEY_QUIET_START] = backup.quietStartHour.coerceIn(0, 23)
            prefs[KEY_QUIET_END] = backup.quietEndHour.coerceIn(0, 23)
            if (backup.myTeam.isNotBlank()) {
                val team = normalizeTeamCode(backup.myTeam)
                val previousTeam = normalizeTeamCode(prefs[KEY_MY_TEAM].orEmpty().ifBlank { LOTTE_TEAM_CODE })
                if (team != previousTeam) {
                    TEAM_SWITCH_CLEAR_KEYS.forEach { name ->
                        prefs.asMap().keys.firstOrNull { it.name == name }?.let { prefs.remove(it) }
                    }
                }
                prefs[KEY_MY_TEAM] = team
            }
            prefs[KEY_CHANCE_AT_BAT_CHANGE] = backup.chanceAtBatChange
        }
    }

    fun encodeUserSettings(backup: UserSettingsBackup): String =
        UserSettingsBackupCodec.encode(backup)

    fun decodeUserSettings(raw: String): UserSettingsBackup =
        UserSettingsBackupCodec.decode(raw)

    fun previewUserSettings(raw: String): UserSettingsBackupPreview =
        UserSettingsBackupPreview(decodeUserSettings(raw))

    companion object {
        private val KEY_SNAPSHOT = stringPreferencesKey("live_snapshot")
        private val KEY_THEME = stringPreferencesKey("theme_mode")
        private val KEY_LIVE_ENABLED = booleanPreferencesKey("live_score_display_enabled")
        private val KEY_LIVE_PINNED = booleanPreferencesKey("live_notification_pinned")
        private val KEY_LIVE_MODE = stringPreferencesKey("live_display_mode")
        private val KEY_LIVE_LEAD_MINUTES = intPreferencesKey("live_lead_minutes")
        private val KEY_SCORECARD_MIGRATED = booleanPreferencesKey("scorecard_notif_migrated_140")
        private val KEY_ONBOARDING = booleanPreferencesKey("onboarding_done")
        private val KEY_FAVORITES = stringPreferencesKey("favorite_player_codes")
        private val KEY_FAVORITE_PLAYERS = stringPreferencesKey("favorite_players")
        private val KEY_BANNER_DAY = stringPreferencesKey("perm_banner_dismissed_day")
        private val KEY_NOTIFIED_CANCEL = stringPreferencesKey("notified_cancel_game_id")
        private val KEY_NOTIFIED_END = stringPreferencesKey("notified_end_game_id")
        private val KEY_NOTIFIED_EIGHTH = stringPreferencesKey("notified_eighth_key")
        private val KEY_NOTIFIED_EXTRA = stringPreferencesKey("notified_extra_key")
        private val KEY_DISMISSED_FINISHED_LIVE = stringPreferencesKey("dismissed_finished_live_game_id")
        private val KEY_NOTIFIED_ROSTER = stringSetPreferencesKey("notified_roster_keys")
        private val KEY_NOTIFIED_ROSTER_NONE = stringPreferencesKey("notified_roster_none_day")
        private val KEY_LIVE_NOTIFY = stringPreferencesKey("last_live_notify_key")
        private val KEY_LINEUP_FINGERPRINT = stringPreferencesKey("lineup_fingerprint")
        private val KEY_NOTIFIED_LINEUP = stringPreferencesKey("notified_lineup_state")
        private val KEY_PENDING_UPDATE_APK = stringPreferencesKey("pending_update_apk")
        private val KEY_PENDING_UPDATE_CODE = stringPreferencesKey("pending_update_code")
        private val KEY_PREFERRED_LIVE = stringPreferencesKey("preferred_live_game_id")
        private val KEY_ALERTS_LIVE_ONLY = booleanPreferencesKey("alerts_live_only")
        private val KEY_ALERTS_MASTER = booleanPreferencesKey("alerts_master_enabled")
        private val KEY_ALERT_VIBRATE = booleanPreferencesKey("alert_vibrate_score_lead")
        private val KEY_QUIET_ENABLED = booleanPreferencesKey("quiet_hours_enabled")
        private val KEY_QUIET_START = intPreferencesKey("quiet_start_hour")
        private val KEY_QUIET_END = intPreferencesKey("quiet_end_hour")
        private val KEY_WIDGET_OPACITY = intPreferencesKey("widget_opacity_pct")
        private val KEY_WIDGET_OPP_LOGO = booleanPreferencesKey("widget_show_opp_logo")
        private val KEY_LAST_RACE = stringPreferencesKey("last_race_fingerprint")
        private val KEY_MY_TEAM = stringPreferencesKey("my_team_code")
        private val KEY_NOTIFIED_GAME_START = stringPreferencesKey("notified_game_start_id")
        private val KEY_LIVE_EVENT_CURSOR = stringPreferencesKey("live_event_cursor")
        private val KEY_CHANCE_AT_BAT_CHANGE = booleanPreferencesKey("chance_at_bat_change")
        private val KEY_ALERT_HISTORY = stringPreferencesKey("alert_history")
        private val KEY_MORNING_BRIEF_DAY = stringPreferencesKey("morning_brief_day")
        private val KEY_WIDGET_ENDED_HOLD_ID = stringPreferencesKey("widget_ended_hold_game_id")
        private val KEY_WIDGET_ENDED_HOLD_AT = stringPreferencesKey("widget_ended_hold_at")

        val TEAM_SWITCH_CLEAR_KEYS: List<String> = listOf(
            "live_snapshot",
            "notified_roster_keys",
            "notified_lineup_state",
            "last_live_notify_key",
            "preferred_live_game_id",
            "dismissed_finished_live_game_id",
            "notified_cancel_game_id",
            "notified_end_game_id",
            "notified_eighth_key",
            "notified_extra_key",
            "last_race_fingerprint",
            "notified_game_start_id",
            "live_event_cursor",
            "morning_brief_day",
            "widget_ended_hold_game_id",
            "widget_ended_hold_at",
        )
    }
}

enum class NotificationType(val label: String, val description: String) {
    SCORE("득점", "내 팀이 득점할 때 알림"),
    CONCEDING("실점", "상대가 득점할 때 알림"),
    PITCHER_CHANGE("투수 교체", "양 팀 투수 교체 시 알림"),
    HOMERUN("홈런", "홈런이 나오면 알림 (내 팀은 강조)"),
    SCORING_CHANCE("내 팀 득점권 찬스", "주자 상황·타석이 바뀌면 알림"),
    LEAD_CHANGE("역전/동점", "리드가 바뀌거나 동점이 되는 순간 알림"),
    INNING_CHANGE("이닝 교대", "매 이닝 종료 시 중간 스코어 알림"),
    EIGHTH_INNING("8회말", "내 팀 경기 8회말 시작 알림"),
    EXTRA_INNINGS("연장 시작", "내 팀 경기 연장전 진입 알림"),
    GAME_START("경기 시작", "내 팀 경기 시작 알림"),
    GAME_END("경기 종료", "최종 결과 알림"),
    PREGAME_REMINDER("경기 30분 전", "경기 시작 30분 전 리마인더"),
    LINEUP("선발 라인업", "라인업 발표 시 선발투수와 타순 알림"),
    CANCELED("경기 취소", "우천 취소·순연 알림"),
    ROSTER("엔트리 등말소", "내 팀 선수 등록·말소 공시 알림"),
    FAVORITE_AT_BAT("즐겨찾기 타석", "즐겨찾기 선수가 타석에 설 때"),
    FAVORITE_PITCHING("즐겨찾기 등판", "즐겨찾기 투수가 마운드에 오를 때"),
    FAVORITE_ROSTER("즐겨찾기 등말소", "즐겨찾기 선수 등록·말소 시"),
    RACE_NUMBER("매직·트래직", "매직넘버·트래직넘버가 줄거나 확정·탈락될 때"),
}

fun NotificationType.descriptionFor(teamName: String): String {
    val name = teamName.trim().ifBlank { "내 팀" }
    return if (name == "내 팀") description else description.replace("내 팀", name)
}

/** 알림을 눌렀을 때 열 화면. `openTab`은 하단 탭/오버레이, `detailTab`은 라이브 상세. */
fun NotificationType.destination(): Pair<String, String?> = when (this) {
    NotificationType.ROSTER, NotificationType.FAVORITE_ROSTER -> "entry" to null
    NotificationType.RACE_NUMBER -> "standings" to null
    NotificationType.LINEUP -> "live" to "lineup"
    NotificationType.SCORE,
    NotificationType.HOMERUN,
    NotificationType.CONCEDING,
    NotificationType.LEAD_CHANGE,
    NotificationType.PITCHER_CHANGE,
    NotificationType.FAVORITE_PITCHING,
    NotificationType.FAVORITE_AT_BAT,
    NotificationType.SCORING_CHANCE,
    -> "live" to "relay"
    else -> "live" to null
}
