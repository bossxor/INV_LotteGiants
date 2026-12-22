package com.bossxor.lottegiants.domain

import kotlinx.serialization.Serializable

const val LOTTE_TEAM_CODE = "LT"

private val TEAM_CODE_IN_LOGO_URL =
    Regex("(?:emblem_|initial_|/default/)([A-Za-z]{2})(?:[_./]|$)")

const val IMAGE_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

/** 네이버 CDN은 KBO Referer면 403, KBO/NCP는 공식 사이트 Referer가 안전하다. */
fun imageRefererForHost(host: String): String? {
    val h = host.lowercase()
    return when {
        "pstatic.net" in h || h.endsWith("naver.com") || "naver.net" in h ->
            "https://m.sports.naver.com/"
        "koreabaseball" in h || "naverncp.com" in h ->
            "https://www.koreabaseball.com/"
        else -> null
    }
}

/** 네이버 스포츠 KBO 팀 엠블럼 (투명 PNG, 184px) */
fun teamLogoUrl(teamCode: String): String {
    val code = teamCode.trim().uppercase()
    if (code.isBlank()) return ""
    return "https://sports-phinf.pstatic.net/team/kbo/default/$code.png"
}

/** KBO CDN 시즌 엠블럼. 스코어보드용이라 64px 수준이라 화면에는 쓰지 않는다. */
fun kboTeamEmblemUrl(teamCode: String, season: Int = java.time.LocalDate.now().year): String {
    val code = teamCode.trim().uppercase()
    if (code.isBlank()) return ""
    return "https://6ptotvmi5753.edge.naverncp.com/KBO_IMAGE/emblem/regular/$season/emblem_$code.png"
}

/** KBO API `//` 프로토콜 상대 URL → https */
fun normalizeKboImageUrl(url: String): String = when {
    url.startsWith("//") -> "https:$url"
    url.isNotBlank() -> url
    else -> ""
}

/** 스코어보드 `H/A_INITIAL_LK` 는 26px 이니셜이라 팀 로고가 아니다. */
fun isKboInitialLogoUrl(url: String): Boolean =
    url.contains("/initial_", ignoreCase = true)

fun teamCodeFromLogoUrl(url: String): String =
    TEAM_CODE_IN_LOGO_URL.find(url)?.groupValues?.get(1)?.uppercase().orEmpty()

/**
 * 화면에 쓸 팀 로고.
 * KBO 스코어보드는 이니셜(26px)·워드마크(64px)를 내려주므로, 팀 코드가 있으면
 * 네이버 KBO 미디어 엠블럼을 쓰고, 없을 때만 원본 URL을 남긴다.
 */
fun resolveTeamLogoUrl(
    teamCode: String,
    kboUrl: String = "",
    season: Int = java.time.LocalDate.now().year,
): String {
    val code = teamCode.trim().uppercase()
        .ifBlank { teamCodeFromLogoUrl(kboUrl) }
    if (code.isNotBlank()) return teamLogoUrl(code)
    val fromKbo = normalizeKboImageUrl(kboUrl)
    if (fromKbo.isNotBlank() && !isKboInitialLogoUrl(fromKbo)) return fromKbo
    return kboTeamEmblemUrl(teamCode, season)
}

fun teamLogoCandidates(
    teamCode: String = "",
    kboUrl: String = "",
    season: Int = java.time.LocalDate.now().year,
): List<String> {
    val code = teamCode.trim().uppercase().ifBlank { teamCodeFromLogoUrl(kboUrl) }
    return listOf(
        if (code.isNotBlank()) teamLogoUrl(code) else "",
        if (code.isNotBlank()) kboTeamEmblemUrl(code, season) else "",
        normalizeKboImageUrl(kboUrl).takeIf { it.isNotBlank() && !isKboInitialLogoUrl(it) }.orEmpty(),
        kboUrl.trim(),
    ).filter { it.isNotBlank() }.distinct()
}

val LOTTE_LOGO_URL = teamLogoUrl(LOTTE_TEAM_CODE)

val KBO_ZONE: java.time.ZoneId = java.time.ZoneId.of("Asia/Seoul")

/** 자정~이 시각 전까지는 전날을 경기일(오늘)로 본다. */
val KBO_DAY_ROLLOVER: java.time.LocalTime = java.time.LocalTime.of(5, 0)

fun kboNow(): java.time.ZonedDateTime = java.time.ZonedDateTime.now(KBO_ZONE)

/** 서울 기준 오전 5시가 지나야 날짜가 바뀐다. 위젯·라이브·결과 탭의 '오늘'에 쓴다. */
fun kboToday(now: java.time.ZonedDateTime = kboNow()): java.time.LocalDate {
    val date = now.toLocalDate()
    return if (now.toLocalTime() < KBO_DAY_ROLLOVER) date.minusDays(1) else date
}

/** 현재 KBO 경기일이 시작된 시각(그날 오전 5시). */
fun kboDayStart(now: java.time.ZonedDateTime = kboNow()): java.time.ZonedDateTime =
    kboToday(now).atTime(KBO_DAY_ROLLOVER).atZone(KBO_ZONE)

/** 오전 5시 이전에 받은 스냅샷이면 위젯·라이브가 어제 결과에 묶인다. */
fun snapshotStaleForKboDay(
    updatedAtMillis: Long,
    now: java.time.ZonedDateTime = kboNow(),
): Boolean {
    if (updatedAtMillis <= 0L) return true
    return updatedAtMillis < kboDayStart(now).toInstant().toEpochMilli()
}

/**
 * LIVE는 자정을 넘긴 연장도 유지한다.
 * 종료·취소·예정은 오전 5시 기준 '오늘' 날짜만 현재 경기다.
 */
fun LotteGameInfo.belongsToKboToday(today: String = kboToday().toString()): Boolean {
    if (status == GameStatus.LIVE) return true
    val date = normalizeKboIsoDate(gameDate)
    if (date.isBlank()) return false
    return date == normalizeKboIsoDate(today)
}

fun normalizeKboIsoDate(raw: String): String {
    val d = raw.trim()
    if (d.length == 8 && d.all { it.isDigit() }) {
        return "${d.substring(0, 4)}-${d.substring(4, 6)}-${d.substring(6, 8)}"
    }
    return d.take(10)
}

/** KBO `G_TM`은 `"6:30"`처럼 한 자리 시가 온다. */
fun parseKboStartMillis(date: String, time: String): Long? = runCatching {
    val datePart = date.trim().let { d ->
        if (d.length == 8 && d.all { it.isDigit() }) {
            "${d.substring(0, 4)}-${d.substring(4, 6)}-${d.substring(6, 8)}"
        } else {
            d
        }
    }
    val nums = time.trim().split(':', '\uFF1A').mapNotNull { it.trim().toIntOrNull() }
    if (nums.size < 2) return@runCatching null
    java.time.LocalDate.parse(datePart)
        .atTime(nums[0], nums[1], nums.getOrNull(2) ?: 0)
        .atZone(java.time.ZoneId.of("Asia/Seoul"))
        .toInstant()
        .toEpochMilli()
}.getOrNull()

/** 네이버 gameId `YYYYMMDDAAHH0` / `…0{season}` 끝자리가 DH 차전. 0이면 단경기. */
fun doubleHeaderNoFromGameId(gameId: String): Int {
    val id = gameId.trim()
    if (id.length < 13) return 0
    val kboId = if (id.length >= 17 && id.takeLast(4).all { it.isDigit() }) id.dropLast(4) else id
    val n = kboId.lastOrNull()?.digitToIntOrNull() ?: return 0
    return if (n in 1..2) n else 0
}

/** DH 라벨. 단경기(0)는 빈 문자열. */
fun dhSuffix(n: Int): String = if (n > 0) " DH$n" else ""

@Serializable
enum class GameStatus { BEFORE, LIVE, ENDED, CANCELED }

/** 다른 팀 경기 요약 (몇 회, 몇 대 몇) */
@Serializable
data class MiniGame(
    val gameId: String,
    val homeName: String,
    val awayName: String,
    val homeScore: Int,
    val awayScore: Int,
    val status: GameStatus,
    val statusText: String,
    /** 취소·순연 사유 (폭염, 우천 등) */
    val cancelReason: String = "",
    /** 우천중단처럼 취소가 아니라 잠시 멈춘 경기 */
    val isSuspended: Boolean = false,
    /** 재개 예정 시각 (19:50) */
    val resumeTime: String = "",
    val stadium: String = "",
    val startTime: String = "",
    val homeLogoUrl: String = "",
    val awayLogoUrl: String = "",
    val homeStarter: String = "",
    val awayStarter: String = "",
    val broadChannel: String = "",
    val winPitcherName: String = "",
    val losePitcherName: String = "",
    val gameDate: String = "",
    val homeTeamCode: String = "",
    val awayTeamCode: String = "",
    val homeRank: Int = 0,
    val awayRank: Int = 0,
    /** 0=없음, 1·2=더블헤더 차전 */
    val doubleHeaderNo: Int = 0,
    val seasonSeriesNo: Int = 0,
    val lineupAnnounced: Boolean = false,
)

@Serializable
data class LineupSlot(
    val batOrder: Int,
    val name: String,
    val position: String,
    val seasonAvg: Double? = null,
    val todayHits: Int = 0,
    val todayAtBats: Int = 0,
    val todayPa: Int = 0,
    val todayRbi: Int = 0,
    val todayRun: Int = 0,
    val todayAvg: Double? = null,
    val isSubstitute: Boolean = false,
    val playerCode: String = "",
    val backNumber: String = "",
    val hitType: String = "",
    val isPitcher: Boolean = false,
)

@Serializable
data class PitcherLine(
    val name: String,
    val playerCode: String = "",
    val backNumber: String = "",
    val innings: String = "",
    val hits: Int = 0,
    val runs: Int = 0,
    val earnedRuns: Int = 0,
    val strikeouts: Int = 0,
    val walks: Int = 0,
    val pitchCount: Int = 0,
    val battersFaced: Int = 0,
    val homeRunsAllowed: Int = 0,
    val seasonEra: String = "",
    val seqno: Int = 0,
)

@Serializable
data class StadiumWeather(
    val stadium: String,
    val temperatureC: Double,
    val weatherCode: Int,
    val precipProbability: Int? = null,
    val summary: String,
    val updatedAt: String = "",
    val fetchedAtMillis: Long = 0L,
)

@Serializable
data class PlayerDetail(
    val playerCode: String,
    val name: String,
    val backNumber: String = "",
    val hitType: String = "",
    val position: String = "",
    val birth: String = "",
    val education: List<String> = emptyList(),
    val careers: List<PlayerCareer> = emptyList(),
    val profileUrl: String = "",
    val heightCm: String = "",
    val weightKg: String = "",
    val seasonAvg: String = "",
    val seasonGames: Int? = null,
    val seasonHits: Int? = null,
    val seasonAb: Int? = null,
    val seasonHr: Int? = null,
    val seasonRbi: Int? = null,
    val seasonObp: String = "",
    val seasonOps: String = "",
    val seasonSlg: String = "",
    val seasonSb: Int? = null,
    val pitcherEra: String = "",
    val pitcherWins: Int? = null,
    val pitcherLosses: Int? = null,
    val pitcherSo: Int? = null,
    val pitcherInn: String = "",
    val pitcherSaves: Int? = null,
    val pitcherHolds: Int? = null,
    val pitcherWhip: String = "",
    val isPitcher: Boolean = false,
    val todayLine: String = "",
    val photoUrl: String = "",
    /** 네이버 프리뷰 키 타자의 존별 타율 (없으면 빈 목록) */
    val hotCold: List<HotColdZone> = emptyList(),
)

@Serializable
data class FavoritePlayer(
    val code: String,
    val name: String = "",
    val team: String = "",
)

@Serializable
data class PlayerCareer(val period: String = "", val team: String)

fun playerPhotoUrl(playerCode: String): String =
    playerPhotoCandidates(playerCode).firstOrNull().orEmpty()

/** KBO NCP(공식) → 네이버 CDN. 죽은 img.koreabaseball.com·HTML 응답 경로는 빼 둔다. */
fun playerPhotoCandidates(playerCode: String): List<String> {
    val code = playerCode.trim()
    if (code.isBlank()) return emptyList()
    val year = java.time.LocalDate.now().year
    return listOf(
        "https://6ptotvmi5753.edge.naverncp.com/KBO_IMAGE/person/middle/$year/$code.jpg",
        "https://6ptotvmi5753.edge.naverncp.com/KBO_IMAGE/person/middle/${year - 1}/$code.jpg",
        "https://sports-phinf.pstatic.net/player/kbo/default/$code.png",
        "https://sports-phinf.pstatic.net/player/kbo/default/$code.jpg",
    )
}

/**
 * 네이버 중계는 주자를 `"1"`뿐 아니라 선수코드·`Y`로도 준다.
 * `"0"` / 빈 값만 비점유로 본다.
 */
fun runnerOccupied(raw: String?): Boolean {
    val v = raw?.trim().orEmpty()
    if (v.isEmpty()) return false
    return when (v.lowercase()) {
        "0", "00", "false", "n", "no", "off", "-", ".", "null" -> false
        else -> true
    }
}

/** 중계 base가 선수코드일 때만 반환. `"1"`/`Y` 같은 점유 플래그는 빈 문자열. */
fun runnerPlayerCodeFromRelay(relayRaw: String?): String {
    val raw = relayRaw?.trim().orEmpty()
    if (raw.isEmpty() || !runnerOccupied(raw)) return ""
    if (raw.length <= 2 && raw.all { it.isDigit() || it.equals('y', true) || it.equals('t', true) }) {
        return ""
    }
    return raw
}

/**
 * 중계 base 필드(선수코드/`1`/`Y`)에서 타순을 찾는다.
 * 코드로 찾으면 그걸 쓰고, `"1"`처럼 점유만 알리거나 필드가 비면 [kboOrder]를 유지한다.
 *
 * @param battingOrder 타순 → (선수코드, 이름)
 * @param names 선수코드 → 이름
 */
fun runnerOrderFromRelay(
    relayRaw: String?,
    battingOrder: Map<Int, Pair<String, String>>,
    names: Map<String, String>,
    kboOrder: Int,
): Int {
    val raw = relayRaw?.trim().orEmpty()
    if (raw.isEmpty()) return kboOrder.takeIf { it > 0 } ?: 0
    if (!runnerOccupied(raw)) return 0
    // 네이버의 1~9는 주자의 타순이다. Y/T만 점유 플래그다.
    raw.toIntOrNull()?.takeIf { it in 1..9 }?.let { return it }
    if (raw.length <= 2 && raw.all { it.isDigit() || it.equals('y', true) || it.equals('t', true) }) {
        return kboOrder.takeIf { it > 0 } ?: 0
    }
    battingOrder.entries.firstOrNull { it.value.first == raw }?.key?.let { return it }
    val byName = names[raw]?.takeIf { it.isNotBlank() }
    if (byName != null) {
        battingOrder.entries.firstOrNull { it.value.second == byName }?.key?.let { return it }
    }
    return kboOrder.takeIf { it > 0 } ?: 0
}

fun isPitcherPosition(position: String, hinted: Boolean = false): Boolean {
    if (hinted) return true
    val p = position.trim()
    return p.contains("투수") || p.equals("P", true) || p == "1" ||
        p.contains("pitcher", true)
}

@Serializable
data class EntryPlayer(
    val name: String,
    val playerCode: String = "",
    val position: String = "",
    val hitType: String = "",
    val backNumber: String = "",
    val isPitcher: Boolean = false,
)

/** 특정 날짜의 공식 등록/말소 (KBO 공시) */
@Serializable
data class DayEntryChanges(
    val date: String = "",
    val registered: List<EntryPlayer> = emptyList(),
    val removed: List<EntryPlayer> = emptyList(),
) {
    val hasChanges: Boolean get() = registered.isNotEmpty() || removed.isNotEmpty()
}

data class TeamHistorySection(
    val title: String,
    val items: List<String>,
)

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** 실시간 스코어 알림 표시 모드 */
enum class LiveDisplayMode {
    /** 펼치면 루상·선발·승률까지 보이는 스코어카드 */
    FULL,
    /** 로고와 점수만 */
    STATUS_SCORE,
    /** Now Bar·상태바 칩용 Live Update (표준 템플릿, 커스텀 뷰 없음) */
    LOCK_NOW,
}

const val LIVE_LEAD_MINUTES_MIN = 30
const val LIVE_LEAD_MINUTES_MAX = 240
const val LIVE_LEAD_MINUTES_STEP = 30
const val LIVE_LEAD_MINUTES_DEFAULT = 120

val LIVE_LEAD_MINUTE_OPTIONS: List<Int> =
    (LIVE_LEAD_MINUTES_MIN..LIVE_LEAD_MINUTES_MAX step LIVE_LEAD_MINUTES_STEP).toList()

fun clampLiveLeadMinutes(raw: Int): Int {
    val stepped = (raw / LIVE_LEAD_MINUTES_STEP) * LIVE_LEAD_MINUTES_STEP
    return stepped.coerceIn(LIVE_LEAD_MINUTES_MIN, LIVE_LEAD_MINUTES_MAX)
}

fun liveLeadChipLabel(minutes: Int): String {
    val m = clampLiveLeadMinutes(minutes)
    val h = m / 60
    val rem = m % 60
    return when {
        h == 0 -> "${rem}분"
        rem == 0 -> "${h}시간"
        else -> "${h}시간 ${rem}분"
    }
}

fun liveLeadLabel(minutes: Int): String {
    val m = clampLiveLeadMinutes(minutes)
    val h = m / 60
    val rem = m % 60
    return when {
        h == 0 -> "${rem}분 전"
        rem == 0 -> "${h}시간 전"
        else -> "${h}시간 ${rem}분 전"
    }
}

/** 경기 시작 [leadMinutes] 전부터면 true. 시각을 모르면 하루 종일 뜨지 않게 false. */
fun isWithinLiveLeadWindow(
    date: String,
    startTime: String,
    leadMinutes: Int,
    nowMillis: Long = System.currentTimeMillis(),
): Boolean {
    val start = parseKboStartMillis(date, startTime) ?: return false
    val leadMs = clampLiveLeadMinutes(leadMinutes) * 60_000L
    return nowMillis >= start - leadMs
}

fun shouldPostLiveNotification(
    game: LotteGameInfo?,
    leadMinutes: Int,
    nowMillis: Long = System.currentTimeMillis(),
): Boolean {
    if (game == null) return false
    return when (game.status) {
        GameStatus.LIVE -> true
        GameStatus.ENDED, GameStatus.CANCELED -> true
        GameStatus.BEFORE -> isWithinLiveLeadWindow(game.gameDate, game.startTime, leadMinutes, nowMillis)
    }
}

@Serializable
data class LeaderPlayer(
    val rank: Int = 0,
    val name: String,
    val team: String,
    val isLotte: Boolean = false,
    val isPitcher: Boolean = false,
    val avg: String = "",
    val era: String = "",
    val games: Int = 0,
    val hits: Int = 0,
    val hr: Int = 0,
    val rbi: Int = 0,
    val ops: String = "",
    val obp: String = "",
    val slg: String = "",
    val sb: Int = 0,
    val wins: Int = 0,
    val losses: Int = 0,
    val saves: Int = 0,
    val holds: Int = 0,
    val so: Int = 0,
    val whip: String = "",
    val ip: String = "",
    val playerCode: String = "",
    /** 규정타석/이닝 충족 (타이틀 레이스용) */
    val qualified: Boolean = false,
)

/** 크보팬식 타이틀 순위 한 줄 */
data class TitleRankEntry(
    val rank: Int,
    val player: LeaderPlayer,
    val valueLabel: String,
)

fun teamNameToCode(team: String): String = when {
    team.contains("롯데") || team.equals("LT", true) -> "LT"
    team.contains("삼성") || team.equals("SS", true) -> "SS"
    team.contains("KIA") || team.contains("기아") || team.equals("HT", true) -> "HT"
    team.contains("두산") || team.equals("OB", true) -> "OB"
    team.contains("LG") || team.equals("LG", true) -> "LG"
    team.contains("SSG") || team.equals("SK", true) -> "SK"
    team.contains("한화") || team.equals("HH", true) -> "HH"
    team.contains("키움") || team.equals("WO", true) || team.equals("넥센", true) -> "WO"
    team.contains("NC") || team.equals("NC", true) -> "NC"
    team.contains("KT") || team.equals("KT", true) -> "KT"
    else -> ""
}

fun teamCodeToName(code: String): String = when (code.trim().uppercase()) {
    "LT" -> "롯데"
    "SS" -> "삼성"
    "HT" -> "KIA"
    "OB" -> "두산"
    "LG" -> "LG"
    "SK" -> "SSG"
    "HH" -> "한화"
    "WO" -> "키움"
    "NC" -> "NC"
    "KT" -> "KT"
    else -> ""
}

/** 결과 필터·Keubo 팀카드/등말소용 10개 구단 */
data class KboTeamRef(
    val code: String,
    val shortName: String,
    val keuboSlug: String,
    val keuboId: Int,
)

val KBO_TEAMS: List<KboTeamRef> = listOf(
    KboTeamRef("LT", "롯데", "lotte", 7),
    KboTeamRef("SS", "삼성", "samsung", 8),
    KboTeamRef("HT", "KIA", "kia", 6),
    KboTeamRef("LG", "LG", "lg", 1),
    KboTeamRef("KT", "KT", "kt", 3),
    KboTeamRef("OB", "두산", "doosan", 2),
    KboTeamRef("HH", "한화", "hanwha", 9),
    KboTeamRef("NC", "NC", "nc", 5),
    KboTeamRef("SK", "SSG", "ssg", 4),
    KboTeamRef("WO", "키움", "kiwoom", 10),
)

fun teamKeuboSlug(code: String): String =
    KBO_TEAMS.firstOrNull { it.code.equals(code, true) }?.keuboSlug ?: "lotte"

fun teamKeuboId(code: String): Int =
    KBO_TEAMS.firstOrNull { it.code.equals(code, true) }?.keuboId ?: 7

fun MiniGame.involvesTeam(code: String): Boolean {
    val c = code.trim()
    if (c.isBlank()) return true
    val name = teamCodeToName(c)
    return homeTeamCode.equals(c, true) || awayTeamCode.equals(c, true) ||
        (name.isNotBlank() && (homeName.contains(name) || awayName.contains(name)))
}

fun MiniGame.isTeamHome(code: String): Boolean? {
    if (!involvesTeam(code)) return null
    val name = teamCodeToName(code)
    return homeTeamCode.equals(code, true) || (name.isNotBlank() && homeName.contains(name))
}

fun MiniGame.teamWon(code: String): Boolean? {
    if (status != GameStatus.ENDED || isCanceledGame() || !involvesTeam(code)) return null
    if (homeScore == awayScore) return null
    val home = isTeamHome(code) == true
    val teamScore = if (home) homeScore else awayScore
    val oppScore = if (home) awayScore else homeScore
    return teamScore > oppScore
}

fun teamFullName(code: String): String = when (code.trim().uppercase()) {
    "LT" -> "롯데 자이언츠"
    "SS" -> "삼성 라이온즈"
    "HT" -> "KIA 타이거즈"
    "LG" -> "LG 트윈스"
    "OB" -> "두산 베어스"
    "KT" -> "KT 위즈"
    "HH" -> "한화 이글스"
    "NC" -> "NC 다이노스"
    "SK" -> "SSG 랜더스"
    "WO" -> "키움 히어로즈"
    else -> teamCodeToName(code)
}

fun teamHomeLabel(code: String): String = when (code.trim().uppercase()) {
    "LT" -> "부산 · 사직야구장"
    "SS" -> "대구 · 라이온즈파크"
    "HT" -> "광주 · 챔피언스필드"
    "LG" -> "서울 · 잠실야구장"
    "OB" -> "서울 · 잠실야구장"
    "KT" -> "수원 · KT위즈파크"
    "HH" -> "대전 · 한화생명이글스파크"
    "NC" -> "창원 · NC파크"
    "SK" -> "인천 · 랜더스필드"
    "WO" -> "서울 · 고척스카이돔"
    else -> ""
}

fun normalizeTeamCode(code: String): String {
    val c = code.trim().uppercase()
    return if (KBO_TEAMS.any { it.code == c }) c else LOTTE_TEAM_CODE
}

/** KBO 시리즈 ID: 3 준플레이오프 · 4 와일드카드 · 5 플레이오프 · 7 한국시리즈. */
val POSTSEASON_SR_IDS = setOf(3, 4, 5, 7)

/**
 * 네이버 포스트시즌 gameId는 연도 자리를 시리즈 ID 네 자리로 쓴다(`33331020HTLG02026` = 2026 준PO).
 * 정규시즌은 KBO G_ID 뒤에 시즌을 붙인 그대로.
 */
fun naverGameIdFor(kboGameId: String, seasonId: Int, srId: Int): String =
    if (srId in POSTSEASON_SR_IDS && kboGameId.length > 4) {
        "${srId.toString().repeat(4)}${kboGameId.drop(4)}$seasonId"
    } else {
        "$kboGameId$seasonId"
    }

/** 네이버 gameId에서 경기 날짜 `yyyyMMdd`. 포스트시즌 접두(3333 등)는 끝의 시즌 연도로 바꾼다. */
fun naverGameIdYmd(gameId: String): String {
    val id = gameId.trim()
    val prefix = id.take(4)
    val ps = id.length >= 17 && prefix.toSet().size == 1 && prefix.first().digitToIntOrNull() in POSTSEASON_SR_IDS
    return if (ps) id.takeLast(4) + id.substring(4, 8) else id.take(8)
}

/** KBO GAME_SC_NM / 네이버 specialMatchInfo. 정규시즌은 false. */
fun isPostseasonGameLabel(vararg labels: String?): Boolean {
    val t = labels.joinToString("") { it.orEmpty() }.replace(" ", "")
    if (t.isBlank() || t.contains("정규")) return false
    // KBO 일정 API는 `WC1`·`준PO2`·`PO3`·`KS4`처럼 줄여서 준다.
    if (Regex("^(WC|준PO|PO|KS)\\d*$", RegexOption.IGNORE_CASE).containsMatchIn(t)) return true
    return t.contains("와일드카드") ||
        t.contains("준플레이오프") ||
        t.contains("플레이오프") ||
        t.contains("한국시리즈") ||
        t.contains("포스트시즌")
}

/** 히어로 워터마크. 런처 구장 배지와 같은 영문 */
fun stadiumWatermark(code: String): String = when (normalizeTeamCode(code)) {
    "LT" -> "SAJIK"
    "OB", "LG" -> "JAMSIL"
    "SS" -> "DAEGU"
    "HT" -> "GWANGJU"
    "KT" -> "SUWON"
    "HH" -> "DAEJEON"
    "NC" -> "CHANGWON"
    "SK" -> "INCHEON"
    "WO" -> "GOCHEOK"
    else -> "SAJIK"
}

fun teamHomeStadiumName(code: String): String = when (normalizeTeamCode(code)) {
    "LT" -> "사직"
    "SS" -> "대구"
    "HT" -> "광주"
    "LG", "OB" -> "잠실"
    "KT" -> "수원"
    "HH" -> "대전"
    "NC" -> "창원"
    "SK" -> "인천"
    "WO" -> "고척"
    else -> "사직"
}

fun LeaderPlayer.matchesTeam(code: String): Boolean {
    val c = code.trim().uppercase()
    if (c.isBlank()) return false
    if (isLotte && c == LOTTE_TEAM_CODE) return true
    return teamNameToCode(team).equals(c, true)
}

@Serializable
data class RankPoint(val date: String, val rank: Int)

@Serializable
data class WeeklyPoint(val week: String, val value: Double)

@Serializable
data class LotteTeamCard(
    val currentRank: Int = 0,
    val gamesBehind: Double = 0.0,
    val streak: String = "",
    val recentForm: List<String> = emptyList(),
    val rankHistory: List<RankPoint> = emptyList(),
    val weeklyBatting: List<WeeklyPoint> = emptyList(),
    val weeklyPitching: List<WeeklyPoint> = emptyList(),
    val weeklyBattingRank: Int? = null,
    val weeklyPitchingRank: Int? = null,
)

fun LotteTeamCard.hasSeasonTrend(): Boolean =
    currentRank > 0 || rankHistory.isNotEmpty() || streak.isNotBlank() ||
        weeklyBatting.isNotEmpty() || weeklyPitching.isNotEmpty() ||
        weeklyBattingRank != null || weeklyPitchingRank != null

@Serializable
data class RosterMove(
    val playerCode: String = "",
    val playerName: String = "",
    val moveType: String = "",
    val moveDate: String = "",
    val isRegister: Boolean = true,
)

/** 롯데 경기 전체 상태 (앱 화면 + 위젯 + 알림 공용) */
@Serializable
data class LotteGameInfo(
    val gameId: String,
    val gameDate: String,
    val startTime: String,
    val stadium: String,
    val isHome: Boolean,
    val opponentCode: String,
    val opponentName: String,
    val opponentLogoUrl: String = "",
    val lotteLogoUrl: String = "",
    val lotteRank: Int = 0,
    val opponentRank: Int = 0,
    val doubleHeaderNo: Int = 0,
    val seasonSeriesNo: Int = 0,
    val lineupAnnounced: Boolean = false,
    val runnerOn1Order: Int = 0,
    val runnerOn2Order: Int = 0,
    val runnerOn3Order: Int = 0,
    /** 중계 base 필드 선수코드 (점유 플래그만이면 빈 문자열) */
    val runnerOn1Code: String = "",
    val runnerOn2Code: String = "",
    val runnerOn3Code: String = "",
    val runnerOn1Name: String = "",
    val runnerOn2Name: String = "",
    val runnerOn3Name: String = "",
    val crowdCount: String = "",
    val gameDuration: String = "",
    /** 포스트시즌·특수경기 라벨 (GAME_SC_NM). 네이버 경로는 포스트시즌이면 "포스트시즌". */
    val gameScLabel: String = "",
    val lotteScore: Int = 0,
    val opponentScore: Int = 0,
    val status: GameStatus = GameStatus.BEFORE,
    val statusText: String = "",
    /** 취소·순연 사유 (API statusInfo, 예: 폭염) */
    val cancelReason: String = "",
    val isSuspended: Boolean = false,
    val resumeTime: String = "",
    val broadChannel: String = "",
    // 실시간 (relay)
    val inning: Int = 0,
    val isTopInning: Boolean = true,
    val strike: Int = 0,
    val ball: Int = 0,
    val out: Int = 0,
    val onBase1: Boolean = false,
    val onBase2: Boolean = false,
    val onBase3: Boolean = false,
    val currentPitcherName: String = "",
    val currentPitcherCode: String = "",
    val currentBatterName: String = "",
    val currentBatterCode: String = "",
    val currentBatterOrder: Int = 0,
    val nextBatterName: String = "",
    val isLotteBatting: Boolean = false,
    // 라인업
    val lotteStartingPitcher: String = "",
    val opponentStartingPitcher: String = "",
    val lotteLineup: List<LineupSlot> = emptyList(),
    val opponentLineup: List<LineupSlot> = emptyList(),
    val lotteBenchBatters: List<LineupSlot> = emptyList(),
    val opponentBenchBatters: List<LineupSlot> = emptyList(),
    val lottePitchers: List<PitcherLine> = emptyList(),
    val opponentPitchers: List<PitcherLine> = emptyList(),
    // 스코어보드
    val lotteInningScores: List<String> = emptyList(),
    val opponentInningScores: List<String> = emptyList(),
    val lotteHits: Int = 0,
    val opponentHits: Int = 0,
    val lotteErrors: Int = 0,
    val opponentErrors: Int = 0,
    val lotteBb: Int = 0,
    val opponentBb: Int = 0,
    // 최근 문자중계 (이벤트 감지/표시용)
    val recentTexts: List<RelayText> = emptyList(),
    val winPitcherName: String = "",
    val losePitcherName: String = "",
    val savePitcherName: String = "",
    val holdPitcherName: String = "",
    // 경기요약 확장 (프리뷰·요약)
    val preview: GamePreview? = null,
    val currentPitcherPitchCount: Int = 0,
    val keyPlays: List<KeyPlay> = emptyList(),
    val provisionalMvpName: String = "",
    val provisionalMvpLine: String = "",
    /** 당일 투구 위치 (네이버 ptsOptions) */
    val pitchLocations: List<PitchLocation> = emptyList(),
    /** 라인업·중계·기록 보강 실패 시 사용자에게 보여줄 메시지 */
    val detailError: String = "",
    /**
     * 이 화면에서 기준이 되는 팀. 위젯·알림의 오늘 경기는 항상 롯데.
     * 다른 팀 경기를 볼 때만 홈팀 코드가 들어간다.
     */
    val focusTeamCode: String = LOTTE_TEAM_CODE,
    val focusTeamName: String = "롯데",
)

fun LotteGameInfo.focusName(): String =
    focusTeamName.ifBlank { teamCodeToName(focusTeamCode) }.ifBlank { "롯데" }

fun LotteGameInfo.isFocusLotte(): Boolean =
    focusTeamCode.isBlank() || focusTeamCode.equals(LOTTE_TEAM_CODE, ignoreCase = true)

fun LotteGameInfo.toRaceMiniGame(): MiniGame {
    val name = focusName()
    val code = focusTeamCode.ifBlank { LOTTE_TEAM_CODE }
    return MiniGame(
        gameId = gameId,
        homeName = if (isHome) name else opponentName,
        awayName = if (isHome) opponentName else name,
        homeScore = if (isHome) lotteScore else opponentScore,
        awayScore = if (isHome) opponentScore else lotteScore,
        status = status,
        statusText = statusText,
        cancelReason = cancelReason,
        isSuspended = isSuspended,
        resumeTime = resumeTime,
        gameDate = gameDate,
        homeTeamCode = if (isHome) code else opponentCode,
        awayTeamCode = if (isHome) opponentCode else code,
        doubleHeaderNo = doubleHeaderNo,
    )
}

/** 루타식 프리뷰 묶음 */
@Serializable
data class GamePreview(
    val gameDate: String = "",
    val startTime: String = "",
    val stadium: String = "",
    val broadChannel: String = "",
    val lotteStarter: PreviewPitcher = PreviewPitcher(),
    val opponentStarter: PreviewPitcher = PreviewPitcher(),
    val lotteKeyBatter: PreviewBatter = PreviewBatter(),
    val opponentKeyBatter: PreviewBatter = PreviewBatter(),
    val lotteStanding: PreviewTeamLine = PreviewTeamLine(),
    val opponentStanding: PreviewTeamLine = PreviewTeamLine(),
    val seasonMatchup: MatchupRecord = MatchupRecord(),
    val recentMatchups: List<MiniGame> = emptyList(),
    val weather: StadiumWeather? = null,
    val lotteRecentForm: List<RecentFormGame> = emptyList(),
    val opponentRecentForm: List<RecentFormGame> = emptyList(),
    /** 네이버 프리뷰 핫/콜드 존이 있으면 true */
    val hotColdAvailable: Boolean = false,
    val pitchAnalysisAvailable: Boolean = false,
    val winProbAvailable: Boolean = false,
)

@Serializable
data class PreviewPitcher(
    val name: String = "",
    val playerCode: String = "",
    val era: String = "",
    val wins: Int = 0,
    val losses: Int = 0,
    val strikeouts: Int = 0,
    val innings: String = "",
    val whip: String = "",
    val games: Int = 0,
)

@Serializable
data class PreviewBatter(
    val name: String = "",
    val playerCode: String = "",
    val avg: String = "",
    val hits: Int = 0,
    val hr: Int = 0,
    val rbi: Int = 0,
    val games: Int = 0,
    val ops: String = "",
    /** 최근 5경기 (네이버가 키 플레이어를 뽑는 기준) */
    val recentAvg: String = "",
    val recentHits: Int = 0,
    val recentRbi: Int = 0,
    /** 이번 시즌 해당 상대팀 상대 성적 */
    val vsOpponentAvg: String = "",
    val vsOpponentHits: Int = 0,
    val vsOpponentHr: Int = 0,
    val hotCold: List<HotColdZone> = emptyList(),
)

@Serializable
data class PreviewTeamLine(
    val teamCode: String = "",
    val teamName: String = "",
    val rank: Int = 0,
    val win: Int = 0,
    val draw: Int = 0,
    val lose: Int = 0,
    val wra: Double = 0.0,
)

@Serializable
data class RecentFormGame(
    val gameId: String = "",
    val date: String = "",
    val opponentName: String = "",
    val isHome: Boolean = true,
    val teamScore: Int = 0,
    val oppScore: Int = 0,
    /** 승 / 패 / 무 */
    val result: String = "",
)

@Serializable
data class HotColdZone(
    val zone: Int = 0,
    val avg: String = "",
    val heat: Int = 3,
    /** 해당 존 삼진 비율(%) */
    val kRate: Double = 0.0,
)

@Serializable
data class MatchupRecord(
    val wins: Int = 0,
    val draws: Int = 0,
    val losses: Int = 0,
    val label: String = "",
)

@Serializable
data class KeyPlay(
    val inning: Int = 0,
    val isTop: Boolean? = null,
    val text: String = "",
    val isScoring: Boolean = false,
)

@Serializable
data class WinProbPoint(
    val seq: Int = 0,
    val label: String = "",
    /** 포커스(롯데) 승리 확률 0~1 */
    val homeProb: Double = 0.5,
)

/** API 승률이 없을 때 점수·이닝으로 대략 추정 (요약·알림 폴백) */
fun estimateLotteWinProb(game: LotteGameInfo): Double {
    when (game.status) {
        GameStatus.ENDED -> return when {
            game.lotteScore > game.opponentScore -> 0.97
            game.lotteScore < game.opponentScore -> 0.03
            else -> 0.5
        }
        GameStatus.CANCELED, GameStatus.BEFORE -> return 0.5
        GameStatus.LIVE -> Unit
    }
    val lead = (game.lotteScore - game.opponentScore).toDouble()
    val inn = game.inning.coerceIn(1, 12).toDouble()
    val half = if (game.isTopInning) 0.0 else 0.5
    val progress = (((inn - 1) + half) / 9.0).coerceIn(0.0, 1.35)
    val leverage = 0.4 + progress * 1.1
    val raw = 1.0 / (1.0 + kotlin.math.exp(-lead * leverage))
    return raw.coerceIn(0.03, 0.97)
}

/** 알림·승률 바용 팀 강조색 */
fun teamAccentColor(teamCode: String): Int = when (teamCode.trim().uppercase()) {
    "LT" -> 0xFFD00F31.toInt()
    "LG" -> 0xFFC30452.toInt()
    "OB" -> 0xFF131230.toInt()
    "HT" -> 0xFFEA0029.toInt()
    "SK" -> 0xFFCE0E2D.toInt()
    "NC" -> 0xFF315288.toInt()
    "KT" -> 0xFF333333.toInt()
    "WO" -> 0xFF570514.toInt()
    "HH" -> 0xFFFF6600.toInt()
    "SS" -> 0xFF0054A6.toInt()
    else -> 0xFF9AA0A6.toInt()
}

@Serializable
data class HotColdCell(
    val row: Int = 0,
    val col: Int = 0,
    /** -1 cold ~ +1 hot */
    val value: Float = 0f,
)

@Serializable
data class PitchLocation(
    val x: Float = 0f,
    val y: Float = 0f,
    val speed: Int = 0,
    val pitchType: String = "",
    val result: String = "",
    val inning: Int = 0,
    val topSz: Float = 3.5f,
    val bottomSz: Float = 1.5f,
)

@Serializable
data class RelayText(
    val seqno: Int,
    val text: String,
    val type: Int,
    val inning: Int,
    /** true=초, false=말, null=미상 */
    val isTopInning: Boolean? = null,
    /** 해당 문구 시점의 아웃 (없으면 미상) */
    val out: Int? = null,
    val ball: Int? = null,
    val strike: Int? = null,
    /** 네이버 타석 제목. 예: `8번타자 전준우` */
    val batterTitle: String = "",
    val batterCode: String = "",
    val homeScore: Int? = null,
    val awayScore: Int? = null,
    val base1Code: String? = null,
    val base2Code: String? = null,
    val base3Code: String? = null,
)

/** 위젯/앱이 공유하는 전체 스냅샷 */
@Serializable
data class LiveSnapshot(
    val updatedAtMillis: Long = 0L,
    val lotteGame: LotteGameInfo? = null,
    val nextLotteGame: LotteGameInfo? = null,
    val lastLotteGame: LotteGameInfo? = null,
    val recentLotteGames: List<LotteGameInfo> = emptyList(),
    /** 포스트시즌 기간: 팀과 무관한 앞으로의 포스트시즌 경기 전부(공개된 일정). */
    val postseasonUpcoming: List<LotteGameInfo> = emptyList(),
    val otherGames: List<MiniGame> = emptyList(),
    val yesterdayGames: List<MiniGame> = emptyList(),
    /** 오늘 롯데 경기 (DH 1·2차전 전환용) */
    val todayLotteGames: List<MiniGame> = emptyList(),
    val highlightText: String = "",
    val highlightUntilMillis: Long = 0L,
    val mediaHighlightText: String = "",
    val mediaHighlightUrl: String = "",
    val weather: StadiumWeather? = null,
    /** 루타 API 연결 여부 (고급 차트용) */
    val rutaConnected: Boolean = false,
    val winProbSeries: List<WinProbPoint> = emptyList(),
    val hotColdZone: List<HotColdCell> = emptyList(),
    val pitchLocations: List<PitchLocation> = emptyList(),
    val lotteSeasonRank: Int = 0,
    val lotteRemainingGames: Int = 0,
    val widgetRaceLine: String = "",
    /** 이 스냅샷을 만든 내 팀. 위젯·알림은 CompositionLocal을 못 쓴다. */
    val myTeamCode: String = LOTTE_TEAM_CODE,
)

@Serializable
data class TeamStanding(
    val teamId: String,
    val teamName: String,
    val ranking: Int,
    val wra: Double,
    val gameCount: Int,
    val win: Int,
    val draw: Int,
    val lose: Int,
    val gameBehind: Double,
    val streak: String = "",
    val lastFive: String = "",
)

/** 순위표용. `3연승`·`W3` → `3승`, `1연패`·`L1` → `1패`. */
fun formatStandingStreak(raw: String): String {
    val s = raw.trim()
    if (s.isBlank() || s == "-") return "-"
    Regex("""(\d+)\s*(연)?(승|패)""").find(s)?.let { m ->
        return "${m.groupValues[1]}${m.groupValues[3]}"
    }
    Regex("""([WL])\s*(\d+)""", RegexOption.IGNORE_CASE).matchEntire(s)?.let { m ->
        val n = m.groupValues[2]
        return if (m.groupValues[1].equals("W", ignoreCase = true)) "${n}승" else "${n}패"
    }
    return s
}

/** KBO CANCEL_SC_ID → 짧은 사유 */
fun kboCancelReasonById(id: Int): String? = when (id) {
    1 -> "우천"
    2 -> "한파"
    3 -> "폭염"
    4 -> "안개"
    5 -> "강설"
    6 -> "그라운드사정"
    7 -> "태풍"
    8 -> "미세먼지"
    9 -> "폭염"
    10 -> "황사"
    99 -> "기타"
    else -> null
}

/** KBO/네이버 취소 문자열 → 짧은 사유 (없으면 null) */
fun resolveCancelReason(raw: String?, cancelId: Int = 0): String? {
    val name = raw?.trim().orEmpty()
    if (name.isNotBlank() && name != "정상경기") {
        normalizeCancelReason(name).takeIf { it.isNotBlank() }?.let { return it }
        val stripped = name
            .replace("경기", "")
            .replace("취소", "")
            .replace("순연", "")
            .trim()
        if (stripped.isNotBlank()) return stripped.take(12)
        if (!name.equals("경기취소", ignoreCase = true) && !name.equals("취소", ignoreCase = true)) {
            return name.take(12)
        }
    }
    return kboCancelReasonById(cancelId)
}

/** API statusInfo → 짧은 취소 사유 (폭염, 우천…). 일반 '경기취소'만 있으면 빈 문자열 */
fun normalizeCancelReason(raw: String?): String {
    val s = raw?.trim().orEmpty()
    if (s.isBlank()) return ""
    // 알려진 구체 사유 우선
    val known = listOf(
        "폭염" to "폭염",
        "우천" to "우천",
        "강우" to "우천",
        "비" to "우천",
        "안개" to "안개",
        "강설" to "강설",
        "적설" to "강설",
        "눈" to "강설",
        "태풍" to "태풍",
        "미세먼지" to "미세먼지",
        "황사" to "황사",
        "순연" to "순연",
        "기타" to "기타",
        "구장" to "구장 사정",
        "그라운드" to "그라운드사정",
        "조명" to "조명",
        "정전" to "정전",
        "한파" to "한파",
        "폭풍" to "폭풍",
        "천둥" to "천둥번개",
        "낙뢰" to "천둥번개",
        "바람" to "강풍",
        "강풍" to "강풍",
        "지진" to "지진",
        "안전" to "안전 사유",
        "코로나" to "코로나",
    )
    for ((key, label) in known) {
        if (s.contains(key)) return label
    }
    // "경기취소" / "취소" / "CANCEL" 등 일반 표기만 있는 경우
    val generic = s
        .replace(Regex("""(?i)cancel(ed|lation)?"""), "")
        .replace("경기", "")
        .replace("취소", "")
        .replace("순연", "")
        .replace(Regex("""[\s·\-_/():（）\[\]]+"""), "")
        .trim()
    if (generic.isBlank()) return "" // UI에서 '경기 취소'만
    // 남은 문자열을 짧고 읽기 좋게
    return generic.take(12)
}

/** 표시용: "취소" 또는 "취소(폭염)" */
fun cancelDisplayLabel(reason: String?): String {
    val r = reason?.trim().orEmpty()
    return if (r.isBlank()) "취소" else "취소($r)"
}

/** 우천중단·서스펜디드처럼 취소가 아니라 재개를 기다리는 상태 */
fun isDelayText(raw: String?): Boolean {
    val t = raw.orEmpty()
    if (t.isBlank()) return false
    if ((t.contains("취소") || t.contains("순연") || t.contains("노게임")) && !t.contains("중단")) {
        return false
    }
    return t.contains("중단") ||
        t.contains("서스펜") ||
        t.contains("suspend", ignoreCase = true) ||
        (t.contains("재개") && (t.contains("예정") || t.contains("우천") || t.contains("강우")))
}

fun parseResumeClock(raw: String?): String {
    val t = raw.orEmpty()
    if (t.isBlank()) return ""
    val nearResume = Regex(
        """(?:재개|예정)[^\d]{0,8}(\d{1,2})\s*[:시]\s*(\d{2})|(\d{1,2})\s*[:시]\s*(\d{2})\s*(?:분)?[^\n]{0,8}(?:재개|예정)""",
    ).find(t)
    val h: String
    val m: String
    if (nearResume != null) {
        h = nearResume.groupValues[1].ifBlank { nearResume.groupValues[3] }
        m = nearResume.groupValues[2].ifBlank { nearResume.groupValues[4] }
    } else {
        return ""
    }
    val hour = h.toIntOrNull()?.coerceIn(0, 23) ?: return ""
    val min = m.toIntOrNull()?.coerceIn(0, 59) ?: return ""
    return "%d:%02d".format(hour, min)
}

fun suspendReasonLabel(raw: String?): String {
    val t = raw.orEmpty()
    return when {
        t.contains("우천") || t.contains("강우") || t.contains("우비") -> "우천중단"
        t.contains("조명") -> "조명중단"
        t.contains("정전") -> "정전중단"
        t.contains("그라운드") || t.contains("구장") -> "그라운드 중단"
        t.contains("기타") -> "기타중단"
        t.contains("서스펜") || t.contains("suspend", ignoreCase = true) -> "경기중단"
        // 수비 교대 등 사유 미분류 중단은 우천으로 오인하지 않고 통일 라벨 사용
        t.contains("중단") -> "경기중단"
        else -> "경기중단"
    }
}

/** 예: 우천중단 (19:50 예정) */
fun suspendDisplayLabel(reasonRaw: String?, resumeTime: String = ""): String {
    val reason = suspendReasonLabel(reasonRaw)
    val clock = resumeTime.trim().ifBlank { parseResumeClock(reasonRaw) }
    return if (clock.isNotBlank()) "$reason ($clock 예정)" else reason
}

val MiniGame.suspendLabel: String
    get() = suspendDisplayLabel(
        listOf(statusText, cancelReason).filter { it.isNotBlank() }.joinToString(" "),
        resumeTime,
    )

val LotteGameInfo.suspendLabel: String
    get() = suspendDisplayLabel(
        listOf(statusText, cancelReason).filter { it.isNotBlank() }.joinToString(" "),
        resumeTime,
    )

fun LotteGameInfo.withSuspendFilled(extraText: String = ""): LotteGameInfo {
    // Historical relay lines can mention a delay long after the game ended.
    // Only a current delay label may correct a source that reports a suspended game as cancelled.
    if (status == GameStatus.ENDED ||
        (status == GameStatus.CANCELED && !isDelayText(statusText) && !isDelayText(cancelReason))) {
        return if (isSuspended || resumeTime.isNotBlank()) copy(isSuspended = false, resumeTime = "") else this
    }
    val blob = listOf(statusText, cancelReason, extraText).filter { it.isNotBlank() }.joinToString(" ")
    val delay = isSuspended || isDelayText(blob)
    if (!delay) return this
    val clock = resumeTime.ifBlank { parseResumeClock(blob) }
    return copy(
        isSuspended = true,
        resumeTime = clock,
        status = if (status == GameStatus.CANCELED) GameStatus.LIVE else status,
        statusText = if (status == GameStatus.CANCELED || isDelayText(statusText) || statusText.isBlank()) {
            suspendDisplayLabel(blob, clock)
        } else {
            statusText
        },
    )
}

val LotteGameInfo.cancelLabel: String
    get() = cancelDisplayLabel(cancelReason.ifBlank { null })

/** 취소 사유만 (폭염, 우천… 알 수 없으면 빈 문자열) */
val MiniGame.cancelReasonText: String
    get() {
        if (cancelReason.isNotBlank()) return cancelReason
        Regex("""(?:경기\s*)?취소\s*\(([^)]+)\)""").find(statusText)?.groupValues?.get(1)?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.let { return it }
        return resolveCancelReason(statusText).orEmpty()
    }

/** 결과·일정 목록용 취소 표시 ("취소(폭염)") */
val MiniGame.cancelLabel: String
    get() {
        if (!isCanceledGame()) return statusText
        return cancelDisplayLabel(cancelReasonText.ifBlank { null })
    }

/** 캘린더 셀처럼 폭이 좁은 곳용: 사유만, 사유를 모르면 "취소" */
val MiniGame.cancelShortLabel: String
    get() = cancelReasonText.ifBlank { "취소" }

/** KBO·네이버 취소 경기 판별 (status 누락·폴백 데이터 보강) */
fun isCanceledGameStatus(
    status: GameStatus,
    cancelReason: String,
    statusText: String,
    isSuspended: Boolean = false,
): Boolean {
    if (isSuspended) return false
    if (isDelayText(statusText) || isDelayText(cancelReason)) return false
    if (status == GameStatus.CANCELED) return true
    if (cancelReason.isNotBlank()) return true
    val text = statusText.trim()
    if (text.isBlank()) return false
    return text.contains("취소") ||
        text.contains("순연") ||
        text.contains("폭염") ||
        text.contains("취소됨", ignoreCase = true)
}

fun MiniGame.isCanceledGame(): Boolean =
    isCanceledGameStatus(status, cancelReason, statusText, isSuspended)

fun LotteGameInfo.isCanceledGame(): Boolean =
    isCanceledGameStatus(status, cancelReason, statusText, isSuspended)

/** 취소로 판별됐는데 status만 BEFORE/ENDED인 경우 CANCELED로 정규화 */
fun LotteGameInfo.normalizedIfCanceled(): LotteGameInfo {
    if (!isCanceledGame()) return this
    if (status == GameStatus.CANCELED) return this
    val reason = cancelReason.ifBlank {
        Regex("""(?:경기\s*)?취소\s*\(([^)]+)\)""").find(statusText)?.groupValues?.get(1)?.trim().orEmpty()
    }.ifBlank { resolveCancelReason(statusText).orEmpty() }
    return copy(
        status = GameStatus.CANCELED,
        cancelReason = reason,
        statusText = cancelDisplayLabel(reason.ifBlank { null }),
    )
}

val LotteGameInfo.inningLabel: String
    get() = when {
        isSuspended -> suspendLabel
        status == GameStatus.BEFORE -> startTime
        status == GameStatus.CANCELED -> cancelLabel
        status == GameStatus.ENDED -> "종료"
        inning <= 0 -> statusText
        else -> "${inning}회${if (isTopInning) "초" else "말"}"
    }

/** 포스트시즌 경기는 응원팀과 무관하게 양 팀을 똑같이 다룬다(알림 문구·찬스·종료). */
val LotteGameInfo.isPostseason: Boolean get() = isPostseasonGameLabel(gameScLabel)

/** 중립 표기용 팀 이름: 원정 / 홈. (focus 쪽이 홈이면 상대가 원정) */
val LotteGameInfo.awayTeamLabel: String get() = if (isHome) opponentName else focusName()
val LotteGameInfo.homeTeamLabel: String get() = if (isHome) focusName() else opponentName

/** 중립 점수 문자열 `원정:홈`. */
val LotteGameInfo.neutralScore: String get() = if (isHome) "$opponentScore:$lotteScore" else "$lotteScore:$opponentScore"
