package com.bossxor.lottegiants.data

import org.junit.Assert.assertEquals
import org.junit.Test

class KboRosterPaginationTest {
    private fun page(n: Int, relative: Boolean = false): String = buildString {
        val first = (n - 1) / 5 * 5 + 1
        append("""<input id="cphContents_cphContents_cphContents_hfPage" value="$n" />""")
        append("<table><tr><td>$n</td><td><a href='?playerId=${10000+n}'>선수$n</a></td><td>롯데</td><td>외야수</td></tr></table>")
        for (p in first..minOf(first + 4, 12)) {
            val slot = p - first + 1
            val cls = if (p == n) "on" else "page"
            append("""<a class="$cls" id="a_ucPager_btnNo$slot" href="javascript:__doPostBack('pager${'$'}ucPager${'$'}btnNo$slot','')"><span>${if (relative) slot else p}</span></a>""")
        }
    }

    @Test fun threePagerGroupsDoNotSkipPlayerRows() = assertAllPages(false)
    @Test fun relativeLabelsStillVisitAllThreeGroups() = assertAllPages(true)

    private fun assertAllPages(relative: Boolean) {
        val seen = linkedSetOf<Int>()
        val players = mutableListOf<String>()
        var n = 1
        while (seen.add(n)) {
            val html = page(n, relative)
            players += KboPlayerSearchParser.parsePlayers(html).map { it.playerCode }
            val slot = KboPlayerSearchParser.nextPageNumber(html, seen)
            val groupStart = (n - 1) / 5 * 5 + 1
            n = if (slot != null) groupStart + slot - 1 else groupStart + 5
            if (n > 12) break
        }
        assertEquals((10001..10012).map(Int::toString), players)
    }

    @Test fun activeLinkWithoutHiddenFieldUsesAbsoluteLabel() {
        assertEquals(7, KboPlayerSearchParser.currentPage(page(7).substringAfter("/>")))
    }
}
