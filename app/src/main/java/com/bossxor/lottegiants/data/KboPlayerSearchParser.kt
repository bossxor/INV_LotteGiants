package com.bossxor.lottegiants.data

import com.bossxor.lottegiants.domain.EntryPlayer
import com.bossxor.lottegiants.domain.LOTTE_TEAM_CODE
import com.bossxor.lottegiants.domain.isPitcherPosition
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * KBO 「선수 조회」에서 구단 전체 선수(1군·퓨처스 포함) 등번호 일람을 가져온다.
 * https://www.koreabaseball.com/Player/Search.aspx
 *
 * ASP.NET WebForms POST + 페이지네이션(ucPager).
 */
object KboPlayerSearchParser {

    private const val URL = "https://www.koreabaseball.com/Player/Search.aspx"
    private const val TEAM_FIELD =
        "ctl00\$ctl00\$ctl00\$cphContents\$cphContents\$cphContents\$ddlTeam"
    private const val POS_FIELD =
        "ctl00\$ctl00\$ctl00\$cphContents\$cphContents\$cphContents\$ddlPosition"
    private const val NAME_FIELD =
        "ctl00\$ctl00\$ctl00\$cphContents\$cphContents\$cphContents\$txtSearchPlayerName"
    private const val PAGE_FIELD =
        "ctl00\$ctl00\$ctl00\$cphContents\$cphContents\$cphContents\$hfPage"
    private const val TEAM_EVENT =
        "ctl00\$ctl00\$ctl00\$cphContents\$cphContents\$cphContents\$ddlTeam"
    private const val PAGER_PREFIX =
        "ctl00\$ctl00\$ctl00\$cphContents\$cphContents\$cphContents\$ucPager\$"

    private val cookieStore = mutableMapOf<String, List<okhttp3.Cookie>>()

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .cookieJar(object : okhttp3.CookieJar {
            override fun saveFromResponse(url: okhttp3.HttpUrl, cookies: List<okhttp3.Cookie>) {
                cookieStore[url.host] = cookies
            }

            override fun loadForRequest(url: okhttp3.HttpUrl): List<okhttp3.Cookie> =
                cookieStore[url.host].orEmpty()
        })
        .build()

    private val hiddenRe = Regex("""id="([^"]+)"\s+value="([^"]*)"""")
    private val rowRe = Regex(
        """(?is)<tr>\s*<td[^>]*>\s*([^<]*?)\s*</td>\s*<td[^>]*>\s*<a[^>]+playerId=(\d+)[^>]*>([^<]+)</a>\s*</td>\s*<td[^>]*>\s*([^<]*?)\s*</td>\s*<td[^>]*>\s*([^<]*?)\s*</td>""",
    )
    private val pagerAnchor = Regex("""<a\b([^>]*)>(.*?)</a\s*>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val pagerSlot = Regex("""ucPager\${'$'}btnNo(\d+)\b""")
    private val activeClass = Regex("""\bclass\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE)
    private val inlineTag = Regex("""<[^>]+>""")
    private data class PageLink(val page: Int, val slot: Int?, val active: Boolean)

    private fun pageLinks(html: String) = pagerAnchor.findAll(html).mapNotNull { anchor ->
        val attrs = anchor.groupValues[1]
        val slot = pagerSlot.find(attrs)?.groupValues?.get(1)?.toIntOrNull()
        if (slot == null && !attrs.contains("ucPager_btnNo")) return@mapNotNull null
        val page = inlineTag.replace(anchor.groupValues[2], "").trim().toIntOrNull() ?: return@mapNotNull null
        val active = activeClass.find(attrs)?.groupValues?.get(1)?.split(Regex("""\s+"""))?.contains("on") == true
        PageLink(page, slot, active)
    }

    fun fetchTeamPlayers(teamCode: String, maxPages: Int = 40): List<EntryPlayer> {
        val code = teamCode.ifBlank { LOTTE_TEAM_CODE }.uppercase()
        var html = get(URL)
        val out = linkedMapOf<String, EntryPlayer>() // playerCode → player
        val visitedPages = linkedSetOf<Int>()
        var eventTarget = TEAM_EVENT
        for (pageIdx in 0 until maxPages) {
            val fields = hiddenFields(html)
            html = post(
                eventTarget = eventTarget,
                teamCode = code,
                viewState = fields["__VIEWSTATE"].orEmpty(),
                viewStateGen = fields["__VIEWSTATEGENERATOR"].orEmpty(),
                eventValidation = fields["__EVENTVALIDATION"].orEmpty(),
                hfPage = fields["cphContents_cphContents_cphContents_hfPage"]
                    ?: fields["__hfPage"].orEmpty(),
            )
            val pagePlayers = parsePlayers(html, code)
            if (pagePlayers.isEmpty()) break
            var added = 0
            for (p in pagePlayers) {
                val key = p.playerCode.ifBlank { "${p.name}|${p.backNumber}" }
                if (out.putIfAbsent(key, p) == null) added++
            }
            val current = currentPage(html)
            if (current != null && !visitedPages.add(current)) break
            if (current == null && pageIdx > 0 && added == 0) break
            val nextPage = nextPageNumber(html, visitedPages)
            if (nextPage != null) {
                eventTarget = "${PAGER_PREFIX}btnNo$nextPage"
                continue
            }
            // 보이는 번호를 다 돌았으면 다음 묶음으로(btnNext). 마지막 쪽이면 같은 쪽이 다시 와서 added==0 으로 끝난다.
            if (html.contains("ucPager\$btnNext")) {
                eventTarget = "${PAGER_PREFIX}btnNext"
                continue
            }
            break
        }
        return out.values
            .sortedWith(
                compareBy(
                    { it.backNumber.toIntOrNull() ?: Int.MAX_VALUE },
                    { it.backNumber },
                    { it.name },
                ),
            )
    }

    /**
     * 전체 명단을 기준으로 한다. 등록현황의 이름만 같아서는 다른 동명이인일 수 있다.
     * 번호 보완에는 동일 공식 선수 코드와 이름이 확인된 단일 행만 쓴다.
     */
    fun mergeWithRegister(search: List<EntryPlayer>, register: List<EntryPlayer>): List<EntryPlayer> {
        if (search.isEmpty()) return register
        val registrationByCode = register.filter { it.playerCode.isNotBlank() }.groupBy { it.playerCode }
        return search.map { player ->
            if (player.backNumber.isNotBlank() || player.playerCode.isBlank()) return@map player
            val approved = registrationByCode[player.playerCode]?.singleOrNull()
                ?.takeIf { it.name == player.name }
            val number = printedJersey(approved?.backNumber)
            if (number.isBlank()) player else player.copy(backNumber = number)
        }
    }

    /** btnNo 슬롯은 페이지 묶음마다 재사용된다. 방문 여부는 표시 페이지, POST 대상은 슬롯으로 결정한다. */
    internal fun nextPageNumber(html: String, visited: Set<Int>): Int? {
        val links = pageLinks(html).toList()
        val active = links.singleOrNull { it.active }
        val absolute = hiddenPage(html)
        // 일부 응답은 6~10쪽에도 1~5를 표시한다. 활성 항목을 기준으로 같은 묶음만 보정한다.
        val relativeLabels = links.any { it.slot != null } && links.all { it.slot == null || it.page == it.slot }
        val offset = if (relativeLabels && active != null && absolute != null && absolute > active.page) {
            absolute - active.page
        } else 0
        return links.filter { it.slot != null && !it.active && (it.page + offset) !in visited }
            .minByOrNull { it.page }?.slot
    }

    private fun hiddenPage(html: String): Int? =
        hiddenFields(html)["cphContents_cphContents_cphContents_hfPage"]?.toIntOrNull()

    internal fun currentPage(html: String): Int? = hiddenPage(html) ?: pageLinks(html).firstOrNull { it.active }?.page

    fun parsePlayers(html: String, expectedTeam: String? = null): List<EntryPlayer> =
        rowRe.findAll(html).mapNotNull { m ->
            // A server-side reset may return an all-team page despite our posted filter.
            if (expectedTeam != null && (rosterTeamCode(expectedTeam).isEmpty() ||
                    rosterTeamCode(m.groupValues[4]) != rosterTeamCode(expectedTeam))) return@mapNotNull null
            val back = printedJersey(m.groupValues[1])
            val code = m.groupValues[2].trim()
            val name = m.groupValues[3].trim()
            val position = m.groupValues[5].trim()
            if (name.isBlank()) return@mapNotNull null
            EntryPlayer(
                name = name,
                playerCode = code,
                backNumber = back,
                position = position,
                isPitcher = isPitcherPosition(position) || position.contains("투수"),
            )
        }.toList()

    private fun hiddenFields(html: String): Map<String, String> {
        val map = mutableMapOf<String, String>()
        for (m in hiddenRe.findAll(html)) {
            val id = m.groupValues[1]
            val value = m.groupValues[2]
            when (id) {
                "__VIEWSTATE", "__VIEWSTATEGENERATOR", "__EVENTVALIDATION",
                "cphContents_cphContents_cphContents_hfPage",
                -> map[id] = value
            }
        }
        // also name= form for viewstate
        Regex("""name="(__VIEWSTATE|__VIEWSTATEGENERATOR|__EVENTVALIDATION)"\s+id="[^"]*"\s+value="([^"]*)"""")
            .findAll(html).forEach { map[it.groupValues[1]] = it.groupValues[2] }
        Regex("""name="(__VIEWSTATE|__VIEWSTATEGENERATOR|__EVENTVALIDATION)"\s+value="([^"]*)"""")
            .findAll(html).forEach { map.putIfAbsent(it.groupValues[1], it.groupValues[2]) }
        return map
    }

    private fun get(url: String): String {
        val req = Request.Builder()
            .url(url)
            .header(UA_HEADER, UA)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "ko-KR,ko;q=0.9")
            .get()
            .build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) error("PlayerSearch GET HTTP ${res.code}")
            return res.body?.bytes()?.toString(Charsets.UTF_8).orEmpty()
        }
    }

    private fun post(
        eventTarget: String,
        teamCode: String,
        viewState: String,
        viewStateGen: String,
        eventValidation: String,
        hfPage: String,
    ): String {
        val body = FormBody.Builder()
            .add("__EVENTTARGET", eventTarget)
            .add("__EVENTARGUMENT", "")
            .add("__LASTFOCUS", "")
            .add("__VIEWSTATE", viewState)
            .add("__VIEWSTATEGENERATOR", viewStateGen)
            .add("__EVENTVALIDATION", eventValidation)
            .add(TEAM_FIELD, teamCode)
            .add(POS_FIELD, "")
            .add(NAME_FIELD, "")
            .add(PAGE_FIELD, hfPage)
            .build()
        val req = Request.Builder()
            .url(URL)
            .header(UA_HEADER, UA)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "ko-KR,ko;q=0.9")
            .header("Origin", "https://www.koreabaseball.com")
            .header("Referer", URL)
            .post(body)
            .build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) error("PlayerSearch POST HTTP ${res.code}")
            return res.body?.bytes()?.toString(Charsets.UTF_8).orEmpty()
        }
    }

    private const val UA_HEADER = "User-Agent"
    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
}
