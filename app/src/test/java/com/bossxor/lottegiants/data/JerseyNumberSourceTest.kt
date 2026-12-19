package com.bossxor.lottegiants.data

import com.bossxor.lottegiants.domain.EntryPlayer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class JerseyNumberSourceTest {
    private fun row(id: String, number: String, team: String) =
        "<tr><td>$number</td><td><a href='/Profile?playerId=$id'>선수$id</a></td><td>$team</td><td>투수</td></tr>"
    @Test fun officialRowsPreservePrintedDigitsRejectPlaceholdersAndOtherTeams() {
        val html = row("1","00","롯데") + row("2","0","롯데") + row("3","007","롯데") +
            row("4","&nbsp;","롯데") + row("5","미정","롯데") + row("6","15","삼성")
        assertEquals(listOf("00","0","007","",""), KboPlayerSearchParser.parsePlayers(html,"LT").map { it.backNumber })
        assertEquals(listOf("6"), KboPlayerSearchParser.parsePlayers(html,"SS").map { it.playerCode })
    }
    private fun p(name: String, code: String = "") = EntryPlayer(name=name, playerCode=code)
    @Test fun registrationOnlyRowsKeepPrintedNumbersAndNeverLookUpANamesake() = runBlocking {
        // Simulates registration-only data when a same-team namesake exists on the stats feed.
        val roster = listOf(p("동명"), p("동명").copy(backNumber="00"), p("동명","known"))
        val calls = mutableListOf<String>()
        val enriched = fillMissingJerseys(roster, "LT") { id ->
            calls += id
            NaverPlayer(backNo=27, playerId=id, playerName="동명", teamId="LT")
        }
        assertEquals(listOf("known"), calls)
        assertEquals(listOf("", "", "known"), enriched.map { it.playerCode })
        assertEquals(listOf("", "00", "27"), enriched.map { it.backNumber })
    }
    @Test fun currentSeasonProfileMustConfirmIdentityAndClubZeroSentinelIsNotANumber() {
        val roster = p("선수","123")
        val valid = NaverPlayer(backNo=27, playerId="123",teamId="LT",playerName="선수")
        assertEquals("27", confirmedProfileJersey(roster,"LT",valid))
        assertEquals("", confirmedProfileJersey(roster,"LT",valid.copy(teamId="LG")))
        assertEquals("", confirmedProfileJersey(roster,"LT",valid.copy(playerId="124")))
        assertEquals("", confirmedProfileJersey(roster,"LT",valid.copy(playerName="다른선수")))
        assertEquals("", confirmedProfileJersey(roster,"LT",valid.copy(backNo=0)))
        assertEquals("", confirmedProfileJersey(roster,"LT",valid.copy(teamId="")))
    }
    private val game="20260701LGSK0"
    private fun relay(home: String="007", away: String?=null) = TextRelayData(gameId=game,
        homeLineup=LineupDto(pitcher=listOf(LineupPitcherDto(pcode="123",backnum=home))),
        awayLineup=LineupDto(batter=listOf(LineupBatterDto(pcode=if(away==null)"999" else "123",backnum=away ?: "99",batOrder=1))))
    @Test fun explicitGameLineupCanFillMissingNumberWithoutOverwritingKnownOrReusingOldGame() {
        assertEquals("007", detailJersey("",game,"123",relay(),null))
        assertEquals("0", detailJersey("0",game,"123",relay(),null))
        assertEquals("", detailJersey("",null,"123",relay(),null))
        assertEquals("", detailJersey("","another","123",relay(),null))
        assertEquals("", detailJersey("",game,"",relay(),null))
        assertEquals("", detailJersey("",game,"123",relay(away="8"),null))
    }
    @Test fun previewFallbackRequiresConsistentIdNoBattingOrderOrOtherPersonsNumber() {
        val a = PreviewPlayerBlock(playerCode="123",playerInfo=PreviewPlayerInfo(pCode="123",backnum="00"))
        val preview=PreviewData(homeStarter=a)
        assertEquals("00", detailJersey("",game,"123",null,preview))
        assertEquals("", detailJersey("",null,"123",null,preview))
        assertEquals("", detailJersey("",game,"123",null,preview.copy(homeStarter=a.copy(playerInfo=a.playerInfo!!.copy(pCode="444")))))
        val blank=TextRelayData(gameId=game,homeLineup=LineupDto(batter=listOf(LineupBatterDto(pcode="123",batOrder=4))))
        assertEquals("", detailJersey("",game,"123",blank,null))
    }
}
